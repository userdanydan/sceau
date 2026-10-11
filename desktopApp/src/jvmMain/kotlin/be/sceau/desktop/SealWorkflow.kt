package be.sceau.desktop

import be.sceau.core.AccessKey
import be.sceau.core.PageSize
import be.sceau.core.Placement
import be.sceau.core.SealId
import be.sceau.core.PublishedSeal
import be.sceau.core.SealRecord
import be.sceau.core.SignatureIntent
import be.sceau.core.StampRect
import be.sceau.core.StampText
import be.sceau.core.VerificationUrl
import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import be.sceau.stamp.PdfFiles
import be.sceau.stamp.ArmorialQrImage
import be.sceau.stamp.StampImage
import be.sceau.signing.DemoKey
import be.sceau.signing.PadesSigner
import be.sceau.signing.SigningCertificates
import be.sceau.signing.SigningKeySource
import kotlinx.serialization.json.Json
import eu.europa.esig.dss.spi.x509.tsp.TSPSource
import java.awt.image.BufferedImage
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.HexFormat
import java.util.Locale

/**
 * Le déroulé de signature, dans le seul ordre qui garde tout cohérent :
 *
 *  1. vérifier la déclaration (mention / réserves) et que le document peut la recevoir ;
 *  2. lire le nom du signataire dans le certificat de *signature* de la carte ;
 *  3. ajouter l'annexe des réserves, pour qu'elle soit couverte par la signature ;
 *  4. calculer l'empreinte du document préparé -> identifiant du sceau -> URL de vérification ;
 *  5. dessiner le tampon (QR armorial de cette URL + textes) avec l'instant de signature ;
 *  6. signer (PAdES, c'est ici que la carte demande le PIN) ;
 *  7. inscrire le sceau dans le registre local.
 *
 * Les vérifications 1 précèdent toute ouverture de la carte : un refus ne coûte jamais un essai de PIN.
 * Appelé par [SealController] (interface) et [SelfTest].
 */
class SealWorkflow(
    val registry: SealRegistry,
    private val clock: () -> Instant = Instant::now,
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** Clé d'accès de chaque nouveau sceau (core AccessKey) : aléatoire en production, fixe en test. */
    private val accessKeys: () -> String = ::newAccessKey,
) {
    /** Ce que le signataire a choisi dans l'interface ; [drawing] nul = QR armorial sans dessin. */
    data class Input(
        val documentName: String,
        val pdf: ByteArray,
        val intent: SignatureIntent,
        val rect: StampRect,
        val drawing: BufferedImage?,
        val verificationBase: String,
        val tr: Tr,
    )

    /**
     * Le PDF signé, son entrée de registre, l'image du tampon (aperçu), ce qui pourra être publié, et la clé d'accès
     * du sceau, à envoyer avec la publication (le serveur chiffre la page avec elle, puis l'oublie).
     */
    data class Output(val signedPdf: ByteArray, val record: SealRecord, val stamp: BufferedImage, val publishable: PublishedSeal, val accessKey: String)

    /** Un refus avec une clé de message, montré à l'utilisateur ; rien n'a été signé. */
    class Refused(val messageKey: String) : Exception(messageKey)

    /**
     * Signe [input] avec [keySource]. [timestamp] : autorité d'horodatage (niveau B-T) ; null = date de
     * l'ordinateur (B-B), pour la clé de démonstration et les tests.
     */
    fun sign(input: Input, keySource: SigningKeySource, timestamp: TSPSource? = null): Output {
        input.intent.problems().firstOrNull()?.let { throw Refused(it.messageKey) }
        if (!VerificationUrl.isValidBase(input.verificationBase)) throw Refused(K.PROBLEM_INVALID_BASE_URL)
        // Ajouter des pages d'annexe réécrit le PDF et casserait les signatures qu'il contient déjà.
        if (input.intent.hasReservations && PdfFiles.isSigned(input.pdf)) throw Refused(K.PROBLEM_ANNEX_ON_SIGNED_PDF)

        val originalPage = PdfFiles.pageSizes(input.pdf).getOrNull(input.rect.pageIndex) ?: throw Refused(K.PROBLEM_STAMP_OVERLAPS)
        if (!PadesSigner.checkPlacement(input.pdf, input.rect, originalPage)) throw Refused(K.PROBLEM_STAMP_OVERLAPS)

        keySource.open().use { token ->
            val key = SigningCertificates.chooseSigningEntry(token.keys)
            val signerName = SigningCertificates.displayName(key.certificate.certificate)

            val prepared = PdfFiles.withAnnex(input.pdf, input.tr, signerName, input.intent)
            val digest = PdfFiles.sha256(prepared)
            // Tronqué à la seconde : l'heure de signature PDF a une résolution d'une seconde ; sans cela la date du
            // registre différerait de celle relue dans la signature.
            val signedAt = clock().truncatedTo(ChronoUnit.SECONDS)
            // L'identifiant dérive du document ET de l'instant de signature : re-signer le même PDF donne un
            // nouveau sceau (deux signatures distinctes ne doivent jamais partager une page de vérification).
            val sealId = SealId.fromDigest(PdfFiles.sha256(digest + signedAt.toString().encodeToByteArray()))
            // Clé d'accès tirée au hasard pour CE sceau : dans le QR et sur le cachet, jamais déduite du document.
            val accessKey = accessKeys()
            val url = VerificationUrl.of(input.verificationBase, sealId, accessKey)
            // Clé de démonstration : le cachet l'affiche lui-même, car le destinataire du PDF ne voit jamais l'écran du signataire.
            val demo = keySource is DemoKey
            val lines = StampText.lines(
                input.tr, signerName, input.intent, formatDate(signedAt, input.tr), sealId,
                verificationAddress = VerificationUrl.displayAddress(input.verificationBase), demo = demo, accessKey = accessKey,
            )
            val stamp = StampImage.render(ArmorialQrImage.render(url, input.drawing), lines, Placement.scaleOf(input.rect), demo)

            val page = PdfFiles.pageSizes(prepared)[input.rect.pageIndex]
            val signed = PadesSigner.sign(
                PadesSigner.Request(
                    pdf = prepared, token = token, key = key, signerName = signerName,
                    reason = input.intent.reasonText(input.tr), stampPng = StampImage.png(stamp),
                    rect = input.rect, page = page, signingDate = Date.from(signedAt), timestamp = timestamp,
                ),
            )
            val record = SealRecord(
                sealId = sealId,
                preparedDocumentSha256 = HexFormat.of().formatHex(digest),
                mention = input.intent.mention,
                reservationType = input.intent.reservationType,
                signedAt = signedAt.toString(),
                // Sans la clé d'accès (minimisation) : rien ne relit ce champ, et le registre n'a pas à garder de quoi
                // ouvrir la page ; la clé n'existe que dans le PDF signé (QR et cachet).
                verificationUrl = VerificationUrl.of(input.verificationBase, sealId, accessKey).substringBeforeLast('-'),
                demo = demo,
            )
            registry.add(record)
            // Ce qui peut être publié : exactement ce que le cachet montre déjà (core PublishedSeal).
            // L'empreinte du PDF signé lui-même : le destinataire pourra vérifier sur le site que le fichier reçu est
            // bien celui qui a été scellé (et pas un autre document sur lequel on aurait recopié le QR).
            val publishable = PublishedSeal(
                sealId, signerName, input.intent.mentionText(input.tr), input.intent.reservationType, signedAt.toString(), record.demo,
                documentSha256 = HexFormat.of().formatHex(PdfFiles.sha256(signed)),
            )
            return Output(signed, record, stamp, publishable, accessKey)
        }
    }

    /** Date telle qu'écrite sur le tampon, dans la langue de signature, conventions belges (CLDR via java.time). */
    fun formatDate(instant: Instant, tr: Tr): String =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(Locale.of(tr.language, "BE"))
            .withZone(zone)
            .format(instant)
}

/** Une clé d'accès neuve, tirée d'un générateur cryptographique (forme : core AccessKey). */
fun newAccessKey(): String = AccessKey.fromRandom(ByteArray(AccessKey.RANDOM_BYTES).also(java.security.SecureRandom()::nextBytes))

/**
 * Registre local des sceaux émis (JSON), minimal par conception (voir [SealRecord]).
 *
 * - Un fichier corrompu n'est pas bloquant : mis de côté (.corrupt) et une nouvelle liste commence.
 * - Effacement à la volée : un registre écrit par une version antérieure (avec nom de fichier, nom du signataire,
 *   texte des réserves) est réécrit sous forme minimale dès sa première lecture, les champs superflus disparaissent.
 */
class SealRegistry(private val file: File, private val now: () -> Instant = Instant::now) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    /**
     * Les sceaux du registre. Effacement à la volée à chaque lecture : un registre d'ancien format est réécrit sous
     * forme minimale, et une publication arrivée à échéance perd son code de retrait (le serveur a effacé la page, le
     * code ne protège plus rien et n'a pas à rester sur le disque ni dans les sauvegardes du poste).
     */
    fun all(): List<SealRecord> {
        if (!file.exists()) return emptyList()
        val text = file.readText()
        val records = runCatching { json.decodeFromString<List<SealRecord>>(text) }.getOrElse {
            file.renameTo(File(file.path + ".corrupt"))
            return emptyList()
        }
        val current = records.map { if (expired(it)) it.copy(published = false, withdrawalCode = null, publishedUntil = null) else it }
        if (current != records || LEGACY_FIELDS.any { "\"$it\"" in text }) write(current)
        return current
    }

    private fun expired(r: SealRecord): Boolean =
        r.publishedUntil?.let { until -> runCatching { !Instant.parse(until).isAfter(now()) }.getOrDefault(false) } ?: false

    fun add(record: SealRecord) = write(all() + record)

    /** Publié avec [withdrawalCode] jusqu'à [until], ou retiré (code effacé : il ne sert plus). */
    fun markPublished(sealId: String, published: Boolean, withdrawalCode: String? = null, until: Instant? = null) =
        write(all().map {
            if (it.sealId != sealId) it
            else it.copy(published = published, withdrawalCode = withdrawalCode.takeIf { published }, publishedUntil = until?.toString().takeIf { published })
        })

    fun find(sealId: String): SealRecord? = all().firstOrNull { it.sealId == sealId }

    /** Retire un sceau du registre (droit à l'effacement côté signataire). */
    fun remove(sealId: String) = write(all().filterNot { it.sealId == sealId })

    /** Le fichier contient les codes de retrait : lisible par son seul propriétaire ([AppDirs.ownerOnly]). */
    private fun write(records: List<SealRecord>) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(records))
        AppDirs.ownerOnly(file)
    }

    companion object {
        /** Champs des anciennes versions, à ne plus conserver. */
        private val LEGACY_FIELDS = listOf("documentName", "signerName", "mentionText", "reservations")

        /** Le registre de l'utilisateur, dans le dossier de données de son système ([AppDirs.dataDir]). */
        fun defaultFile() = File(AppDirs.dataDir(), "seals.json")

        fun default() = SealRegistry(defaultFile())
    }
}
