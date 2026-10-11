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
import eu.europa.esig.dss.spi.x509.tsp.TSPSource
import eu.europa.esig.dss.token.DSSPrivateKeyEntry
import eu.europa.esig.dss.token.SignatureTokenConnection
import eu.europa.esig.dss.validation.SignedDocumentValidator
import java.util.Date

/**
 * Signature PAdES du PDF (ETSI EN 319 142), le format qui donne en pratique son effet juridique à la signature
 * eID : Adobe Reader, le validateur EU DSS et les administrations belges savent tous le vérifier.
 *
 * Deux niveaux, selon [Request.timestamp] :
 *  - **B-T** (avec horodatage) : après la signature, une autorité d'horodatage (pour l'appli : le service qualifié
 *    de l'État belge, voir `QualifiedTimestamp` dans desktopApp) signe à son tour l'empreinte de la signature avec
 *    sa propre date et heure. La date de signature ne dépend plus de l'horloge de l'ordinateur et ne peut plus être
 *    contestée : la signature existait au plus tard à cet instant. Ce qui part chez l'autorité : une empreinte, rien
 *    d'autre (ni le document, ni le nom).
 *  - **B-B** (sans horodatage) : signature + certificat seulement, la date est celle de l'ordinateur. Réservé à la
 *    clé de démonstration et aux tests, qui n'ont pas à solliciter un service public.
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
        /** Autorité d'horodatage : présente = niveau B-T ; absente = B-B (voir l'en-tête). */
        val timestamp: TSPSource? = null,
    )

    /** Signe et renvoie le PDF signé. Effet de bord : une opération de signature sur le jeton (la carte demande le PIN). */
    fun sign(r: Request): ByteArray {
        val params = PAdESSignatureParameters().apply {
            signatureLevel = if (r.timestamp != null) SignatureLevel.PAdES_BASELINE_T else SignatureLevel.PAdES_BASELINE_B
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
        val service = PAdESService(CommonCertificateVerifier()).apply { r.timestamp?.let { setTspSource(it) } }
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
    /**
     * Horodatage de la signature (niveau B-T), s'il y en a un et que son empreinte correspond : l'instant certifié
     * par l'autorité, et le nom de celle-ci tel qu'inscrit dans son certificat. Comme pour le signataire, ce nom
     * n'est pas rattaché ici à une liste de confiance (vérification hors ligne).
     */
    val timestampTime: Date? = null,
    val timestampAuthority: String? = null,
    /**
     * L'horodatage est-il signé par une autorité épinglée ([TimestampTrust]) ? Seul ce booléen autorise à dire la date
     * « certifiée » ; sinon elle n'est que « déclarée » par celui qui a fabriqué le jeton (voir core `TimestampDisplay`).
     */
    val timestampCertified: Boolean = false,
    /**
     * Longueur du fichier tel qu'il était quand cette signature a été posée (fin de sa plage signée), ou null si la
     * plage est illisible. Les octets `[0, signedLength)` sont exactement le PDF de cette version : c'est ce qui permet
     * de reconnaître un document scellé même après une contre-signature, qui ajoute à la fin sans rien réécrire.
     */
    val signedLength: Long? = null,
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

    /**
     * Vérifie les signatures du PDF : intégrité, nom inscrit dans le certificat, date, mention, horodatage. Aucun accès
     * réseau. [timestampAnchors] : autorités d'horodatage reconnues (BOSA ; une autorité de test dans les tests).
     */
    fun verify(pdf: ByteArray, timestampAnchors: List<java.security.cert.X509Certificate> = TimestampTrust.BOSA): List<SignatureCheck> {
        val validator = SignedDocumentValidator.fromDocument(InMemoryDocument(pdf, "document.pdf", MimeTypeEnum.PDF))
        validator.setCertificateVerifier(offlineVerifier())
        // Garder les octets des jetons d'horodatage dans le rapport : sans eux, TimestampTrust n'aurait rien à vérifier
        // (et refuserait aussi un vrai horodatage de BOSA).
        validator.setTokenExtractionStrategy(eu.europa.esig.dss.enumerations.TokenExtractionStrategy.EXTRACT_TIMESTAMPS_ONLY)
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
                signedLength = revision?.signatureByteRange?.let { coveredEnd(it) }?.takeIf { it in 1..pdf.size.toLong() },
                timestampTime = signatureTimestamp(sig)?.productionTime,
                // L'organisation (« QTSP: FPS Policy and Support - BOSA ») parle plus au lecteur que le nom de l'unité
                // technique qui a signé l'horodatage (« Timestamp Unit 202302 »).
                timestampAuthority = signatureTimestamp(sig)?.signingCertificate?.let { it.organizationName ?: it.commonName },
                timestampCertified = signatureTimestamp(sig)?.binaries?.let { TimestampTrust.isCertified(it, timestampAnchors) } ?: false,
            )
        }
    }

    /**
     * Vrai si le document a été complété après sa dernière signature : aucune signature ne couvre la fin du fichier.
     * C'est l'attaque classique contre les PDF signés (« incremental saving attack ») : chaque signature reste
     * « intacte », mais ce qu'on lit à l'écran n'est plus ce qui a été signé. Faux pour un document sans signature.
     */
    fun modifiedAfterLastSignature(checks: List<SignatureCheck>): Boolean = checks.isNotEmpty() && checks.none { it.coversWholeDocument }

    /** Premier horodatage de la signature dont l'empreinte correspond (un horodatage altéré n'est pas montré). */
    private fun signatureTimestamp(sig: eu.europa.esig.dss.diagnostic.SignatureWrapper) =
        sig.timestampList.firstOrNull { it.type.isContentTimestamp.not() && it.isMessageImprintDataFound && it.isMessageImprintDataIntact }

    /** Un document réel a rarement plus de quelques signatures ; au-delà, ce sont des versions fabriquées pour coûter cher. */
    private const val MAX_COMPARED_VERSIONS = 8

    /** Blancs finaux tolérés dans la comparaison (sauts de ligne ajoutés par un courriel ou un transfert). */
    private const val MAX_TRAILING_BLANKS = 16L

    /** Résultat de la comparaison d'un PDF déposé avec l'empreinte publiée d'un sceau ([compareDocument]). */
    enum class DocumentComparison {
        /** Le fichier est exactement le document scellé (à des blancs finaux près, ajoutés par un transfert). */
        EXACT,

        /**
         * Le document scellé est intact au début du fichier, mais quelque chose a été ajouté après lui : une
         * contre-signature, ou une modification (éventuellement suivie d'une signature qui la couvre). Il ne faut pas
         * dire « c'est le document scellé » : seul son début l'est, le reste est à examiner.
         */
        SEALED_THEN_EXTENDED,

        /** Ni le fichier ni aucune de ses versions signées n'est le document scellé. */
        DIFFERENT,
    }

    /**
     * Compare le PDF déposé à l'empreinte SHA-256 (hexadécimal) publiée avec un sceau : d'abord le fichier entier, puis
     * chacune des versions signées qu'il contient ([checks], `signedLength`) ; une version scellée suivie d'ajouts donne
     * [DocumentComparison.SEALED_THEN_EXTENDED], jamais [DocumentComparison.EXACT].
     */
    fun compareDocument(pdf: ByteArray, checks: List<SignatureCheck>, expectedSha256: String): DocumentComparison {
        val expected = runCatching { java.util.HexFormat.of().parseHex(expectedSha256) }.getOrNull() ?: return DocumentComparison.DIFFERENT
        fun prefixMatches(n: Long) = java.security.MessageDigest.isEqual(
            java.security.MessageDigest.getInstance("SHA-256").apply { update(pdf, 0, n.toInt()) }.digest(), expected,
        )
        // Le fichier entier, ou ce même fichier auquel un transfert aurait ajouté quelques blancs en fin : on essaie
        // chaque longueur entre « sans blancs finaux » et « entier », le document scellé finissant lui-même souvent
        // par un saut de ligne. Au plus MAX_TRAILING_BLANKS longueurs : au-delà, ce n'est plus un accident de transfert.
        val whole = (pdf.size.toLong() downTo maxOf(significantLength(pdf), pdf.size.toLong() - MAX_TRAILING_BLANKS))
        if (whole.any(::prefixMatches)) return DocumentComparison.EXACT
        // Seules les versions dont la signature est intacte comptent (une fausse signature ne désigne pas une « version
        // scellée »), et au plus MAX_COMPARED_VERSIONS d'entre elles : chaque comparaison hache jusqu'à 20 Mo.
        val earlier = checks.filter { it.intact }.mapNotNull { it.signedLength }.distinct()
            .filter { it < significantLength(pdf) }.sortedDescending().take(MAX_COMPARED_VERSIONS)
        return if (earlier.any(::prefixMatches)) DocumentComparison.SEALED_THEN_EXTENDED else DocumentComparison.DIFFERENT
    }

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
