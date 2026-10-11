package be.sceau.signing

import be.sceau.core.PageSize
import be.sceau.core.Placement
import be.sceau.core.StampRect
import eu.europa.esig.dss.enumerations.DigestAlgorithm
import eu.europa.esig.dss.enumerations.ImageScaling
import eu.europa.esig.dss.enumerations.MimeTypeEnum
import eu.europa.esig.dss.enumerations.SignatureLevel
import eu.europa.esig.dss.model.InMemoryDocument
import eu.europa.esig.dss.pades.PAdESSignatureParameters
import eu.europa.esig.dss.pades.SignatureFieldParameters
import eu.europa.esig.dss.pades.SignatureImageParameters
import eu.europa.esig.dss.pades.signature.PAdESService
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier
import eu.europa.esig.dss.token.DSSPrivateKeyEntry
import eu.europa.esig.dss.token.SignatureTokenConnection
import eu.europa.esig.dss.validation.SignedDocumentValidator
import java.util.Date

/**
 * Signature PAdES du PDF (ETSI EN 319 142), le format qui donne en pratique son effet juridique à la signature
 * eID : Adobe Reader, le validateur EU DSS et les administrations belges savent tous le vérifier.
 *
 * Niveau B-B (de base) : signature + certificat de signature. Limite connue : l'heure de signature est l'horloge
 * de l'ordinateur, pas un horodatage de confiance ; le niveau B-T (avec une autorité d'horodatage) est l'étape
 * suivante pour une preuve à long terme.
 *
 * Appelé par `SealWorkflow` (appli bureau) ; la vérification ([PadesVerifier]) sert aussi au serveur.
 */
object PadesSigner {
    /** SHA-256 : accepté par tous les validateurs, pour les clés RSA (anciennes cartes eID) comme ECDSA (cartes récentes). */
    private val DIGEST = DigestAlgorithm.SHA256

    /** Tout ce qu'il faut pour une signature : le PDF préparé (annexe comprise), la clé, le tampon et sa place. */
    data class Request(
        val pdf: ByteArray,
        val token: SignatureTokenConnection,
        val key: DSSPrivateKeyEntry,
        val signerName: String,
        val reason: String,
        val stampPng: ByteArray,
        val rect: StampRect,
        val page: PageSize,
        /** Même instant que celui imprimé sur le tampon : la date visible et la date signée ne diffèrent jamais. */
        val signingDate: Date,
    )

    /** Signe et renvoie le PDF signé. Effet de bord : une opération de signature sur le jeton (la carte demande le PIN). */
    fun sign(r: Request): ByteArray {
        val params = PAdESSignatureParameters().apply {
            signatureLevel = SignatureLevel.PAdES_BASELINE_B
            digestAlgorithm = DIGEST
            signingCertificate = r.key.certificate
            certificateChain = r.key.certificateChain.toList()
            bLevel().signingDate = r.signingDate
            reason = r.reason
            signerName = r.signerName
            appName = "Sceau"
            imageParameters = SignatureImageParameters().apply {
                image = InMemoryDocument(r.stampPng, "stamp.png", MimeTypeEnum.PNG)
                imageScaling = ImageScaling.ZOOM_AND_CENTER
                fieldParameters = SignatureFieldParameters().apply {
                    page = r.rect.pageIndex + 1 // DSS compte les pages à partir de 1
                    originX = r.rect.xPt
                    originY = Placement.topOffsetPt(r.rect, r.page)
                    width = r.rect.widthPt
                    height = r.rect.heightPt
                }
            }
        }
        val service = PAdESService(CommonCertificateVerifier())
        val document = InMemoryDocument(r.pdf, "document.pdf", MimeTypeEnum.PDF)
        val toBeSigned = service.getDataToSign(document, params)
        // La seule étape qui touche la carte : l'empreinte est signée dans la puce, la clé n'en sort jamais.
        val signature = r.token.sign(toBeSigned, DIGEST, r.key)
        return service.signDocument(document, params, signature).openStream().use { it.readBytes() }
    }

    /**
     * Prépare le champ de signature sans toucher la carte, pour qu'un tampon mal placé soit signalé *avant* que le
     * PIN soit demandé. DSS refuse un champ qui chevauche un champ existant (par exemple le tampon du premier
     * signataire lors d'une contre-signature) : des tampons qui se recouvrent rendraient la page illisible.
     */
    fun checkPlacement(pdf: ByteArray, rect: StampRect, page: PageSize): Boolean = runCatching {
        PAdESService(CommonCertificateVerifier()).addNewSignatureField(
            InMemoryDocument(pdf, "document.pdf", MimeTypeEnum.PDF),
            SignatureFieldParameters().apply {
                this.page = rect.pageIndex + 1
                originX = rect.xPt
                originY = Placement.topOffsetPt(rect, page)
                width = rect.widthPt
                height = rect.heightPt
            },
        )
    }.isSuccess
}

/** Ce que l'appli et le site rapportent après la vérification d'un PDF signé, une entrée par signature. */
data class SignatureCheck(
    /** Les octets signés n'ont pas changé depuis la signature (l'empreinte et la valeur de signature se vérifient toutes deux). */
    val intact: Boolean,
    val signerName: String,
    val signingTime: Date?,
    val reason: String?,
    /** Indication globale de DSS (TOTAL_PASSED, INDETERMINATE, TOTAL_FAILED), affichée telle quelle à titre technique. */
    val indication: String,
    /**
     * La signature couvre-t-elle le fichier jusqu'à son dernier octet ? Une signature PDF ne protège que la plage
     * d'octets qu'elle désigne (`/ByteRange`) : tout ce qui est ajouté après (révision « incrémentale » : page
     * modifiée, annotation, texte) laisse [intact] vrai. Seule la dernière signature d'un document peut couvrir la fin
     * du fichier ; voir [PadesVerifier.modifiedAfterLastSignature].
     */
    val coversWholeDocument: Boolean = true,
) {
    /**
     * Le certificat est-il vérifié jusqu'à une autorité reconnue ? Un seul endroit décide : l'appli et le site
     * affichent ce booléen, jamais le code brut de DSS pour juger. Sans chaîne de confiance (vérification hors ligne),
     * DSS ne peut pas conclure TOTAL_PASSED : une signature eID apparaît INDETERMINATE et reste « non vérifiée ».
     */
    val trusted: Boolean get() = indication == TOTAL_PASSED

    private companion object {
        const val TOTAL_PASSED = "TOTAL_PASSED"
    }
}

/**
 * Vérification des signatures PAdES, partagée par l'appli bureau et le serveur de vérification.
 *
 * Hors ligne et intégrité seule : aucun accès réseau, le certificat n'est pas rattaché à une autorité reconnue.
 *
 * ## Anti-SSRF (OWASP A10)
 * Les adresses d'émetteur (AIA), d'OCSP et de CRL sont écrites *dans les certificats du PDF déposé*, donc choisies par
 * l'attaquant : le vérificateur n'en suit aucune ([offlineVerifier]). Les PDF PAdES embarquent leur chaîne : rien n'est
 * perdu. Dans l'appli, ce serait en outre un appel réseau implicite révélant l'adresse IP (RGPD).
 */
object PadesVerifier {
    /**
     * Vérificateur sans aucun accès réseau. Par défaut, DSS télécharge les certificats émetteurs aux adresses AIA
     * inscrites *dans les certificats du PDF*. Sur le serveur, ce PDF vient de n'importe qui : un certificat forgé
     * ferait appeler au serveur l'adresse de son choix, y compris interne (SSRF, OWASP A10). Dans l'appli, ce serait
     * un appel réseau implicite qui révèle l'adresse IP (RGPD). Les PDF PAdES embarquent leur chaîne : rien n'est perdu.
     */
    fun offlineVerifier(): CommonCertificateVerifier = CommonCertificateVerifier().apply { aiaSource = null }

    /** Vérifie les signatures du PDF : intégrité, nom inscrit dans le certificat, date, mention. Aucun accès réseau. */
    fun verify(pdf: ByteArray): List<SignatureCheck> {
        val validator = SignedDocumentValidator.fromDocument(InMemoryDocument(pdf, "document.pdf", MimeTypeEnum.PDF))
        validator.setCertificateVerifier(offlineVerifier())
        val reports = validator.validateDocument()
        val end = significantLength(pdf)
        return reports.diagnosticData.signatures.map { sig ->
            val cert = sig.signingCertificate
            val revision = sig.pdfRevision
            SignatureCheck(
                // Une plage signée incohérente (trou, chevauchement) ne prouve rien, même si l'empreinte concorde.
                intact = sig.isSignatureIntact && sig.isSignatureValid && revision?.isSignatureByteRangeValid != false,
                signerName = be.sceau.core.SignerName.display(cert?.givenName, cert?.surname, cert?.commonName),
                signingTime = sig.claimedSigningTime,
                reason = sig.pdfRevision?.reason,
                indication = reports.simpleReport.getIndication(sig.id).name,
                coversWholeDocument = revision?.signatureByteRange?.let { coveredEnd(it) >= end } ?: false,
            )
        }
    }

    /**
     * Vrai si le document a été complété après sa dernière signature : aucune signature ne couvre la fin du fichier.
     * C'est l'attaque classique contre les PDF signés (« incremental saving attack ») : chaque signature reste
     * « intacte », mais ce qu'on lit à l'écran n'est plus ce qui a été signé. Faux pour un document sans signature.
     */
    fun modifiedAfterLastSignature(checks: List<SignatureCheck>): Boolean = checks.isNotEmpty() && checks.none { it.coversWholeDocument }

    /** Fin de la plage signée `[début1, longueur1, début2, longueur2]` : début2 + longueur2. */
    private fun coveredEnd(byteRange: List<java.math.BigInteger>): Long =
        if (byteRange.size == 4) byteRange[2].toLong() + byteRange[3].toLong() else -1

    /**
     * Longueur du fichier sans les blancs finaux : un saut de ligne ajouté par un transfert (courriel, copie) ne
     * change rien à ce qu'on voit, et ne doit pas faire croire à une modification.
     */
    internal fun significantLength(pdf: ByteArray): Long {
        var n = pdf.size
        while (n > 0 && pdf[n - 1].toInt().toChar() in " \r\n\t\u000C\u0000") n--
        return n.toLong()
    }
}
