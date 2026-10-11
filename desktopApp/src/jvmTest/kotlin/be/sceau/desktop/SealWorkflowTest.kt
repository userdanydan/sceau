package be.sceau.desktop

import be.sceau.stamp.PdfFiles
import be.sceau.stamp.TestPdfs
import be.sceau.stamp.decodeQr
import be.sceau.core.Mention
import be.sceau.core.ReservationType
import be.sceau.core.Placement
import be.sceau.core.PageSize
import be.sceau.core.SignatureIntent
import be.sceau.core.StampRect
import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import be.sceau.signing.DemoKey
import be.sceau.signing.PadesVerifier
import org.apache.pdfbox.Loader
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Signature de bout en bout avec la vraie pile DSS/PDFBox et la clé de démonstration (la carte eID n'est remplacée
 * qu'au niveau de la source de clé : tout le reste est le chemin de code de production).
 */
class SealWorkflowTest {
    private val dir: File = Files.createTempDirectory("sceau").toFile()
    private val registry = SealRegistry(File(dir, "seals.json"))
    private val fixedNow = Instant.parse("2026-10-07T12:05:30Z")
    private val workflow = SealWorkflow(registry, clock = { fixedNow }, zone = ZoneId.of("Europe/Brussels"))
    // Certificat valide dès la veille de l'horloge figée : le test ne dépend pas de la date réelle.
    private fun demoKey() = DemoKey(validFrom = fixedNow.minusSeconds(86_400))
    private val key = demoKey()
    private val a4 = PageSize(595.27563f, 841.8898f)

    private fun input(pdf: ByteArray, intent: SignatureIntent, rect: StampRect = Placement.defaultFor(1, a4)) = SealWorkflow.Input(
        documentName = "contrat.pdf", pdf = pdf, intent = intent, rect = rect,
        drawing = null, verificationBase = "https://sceau.example.be", tr = Tr("fr"),
    )

    @Test
    fun `un document signé se vérifie intact, nomme le signataire et porte la mention`() {
        val out = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key)
        val check = PadesVerifier.verify(out.signedPdf).single()
        assertTrue(check.intact)
        assertEquals("Démo Sceau", check.signerName)
        assertEquals("Pour accord", check.reason)
    }

    @Test
    fun `la date du tampon et la date signée sont le même instant`() {
        val out = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key)
        assertEquals(fixedNow, PadesVerifier.verify(out.signedPdf).single().signingTime!!.toInstant())
        assertEquals("2026-10-07T12:05:30Z", out.record.signedAt)
        assertEquals("7 oct. 2026 14:05", workflow.formatDate(fixedNow, Tr("fr")))
    }

    @Test
    fun `les réserves sont signées à la fois dans la raison et dans la page d'annexe`() {
        val intent = SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = "Paiement à 60 jours", reservationType = ReservationType.CLAUSE_REFUSAL)
        val out = workflow.sign(input(TestPdfs.contract(2), intent), key)
        val check = PadesVerifier.verify(out.signedPdf).single()
        assertTrue(check.intact)
        assertEquals("Pour accord sous réserve : Refus de clause (contre-offre) : Paiement à 60 jours", check.reason)
        Loader.loadPDF(out.signedPdf).use { assertEquals(3, it.numberOfPages) }
    }

    @Test
    fun `le QR du tampon mène à la page de ce sceau, avec sa clé d'accès tirée au hasard`() {
        val out = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.READ_AND_APPROVED)), key)
        assertTrue(be.sceau.core.AccessKey.isValid(out.accessKey))
        assertEquals("HTTPS://SCEAU.EXAMPLE.BE/V/${out.record.sealId}-${out.accessKey}", decodeQr(out.stamp))
        assertEquals(listOf(out.record), registry.all())
        val other = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.READ_AND_APPROVED)), key)
        assertNotEquals(out.accessKey, other.accessKey, "jamais la même clé, même pour le même document")
        assertFalse(out.accessKey in File(dir, "seals.json").readText(), "la clé d'accès n'est pas gardée au registre")
    }

    @Test
    fun `le QR se lit sur la page signée elle-même, à l'endroit choisi, avec un dessin`() {
        val shield = java.awt.image.BufferedImage(300, 300, java.awt.image.BufferedImage.TYPE_INT_ARGB).also {
            it.createGraphics().apply { color = java.awt.Color(0xB0, 0x1E, 0x2B); fillOval(20, 20, 260, 260); dispose() }
        }
        val out = workflow.sign(input(TestPdfs.contract(2), SignatureIntent(Mention.AGREED)).copy(drawing = shield), key)
        // Rendre la page signée comme une impression/un scan à 200 dpi et chercher le QR seulement dans le coin bas-droit,
        // où Placement.defaultFor met le tampon : prouve que DSS l'y a placé et qu'il se lit depuis la page.
        val page = be.sceau.stamp.PdfFiles.renderPage(out.signedPdf, 1, dpi = 200f)
        val corner = page.getSubimage(page.width / 2, page.height * 3 / 4, page.width / 2, page.height / 4)
        assertEquals(out.record.verificationUrl + "-" + out.accessKey, decodeQr(corner))
    }

    @Test
    fun `re-signer le même document donne un nouveau sceau`() {
        val pdf = TestPdfs.contract()
        val first = workflow.sign(input(pdf, SignatureIntent(Mention.AGREED)), key).record.sealId
        val later = SealWorkflow(registry, clock = { fixedNow.plusSeconds(60) }, zone = ZoneId.of("Europe/Brussels"))
        val second = later.sign(input(pdf, SignatureIntent(Mention.AGREED)), key).record.sealId
        kotlin.test.assertNotEquals(first, second)
    }

    @Test
    fun `ce qui peut être publié est ce que le cachet montre, et la démo est marquée`() {
        val intent = SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = "Article 5 refusé", reservationType = ReservationType.CLAUSE_REFUSAL)
        val out = workflow.sign(input(TestPdfs.contract(), intent), key)
        val expected = be.sceau.core.PublishedSeal(
            out.record.sealId, "Démo Sceau", "Pour accord sous réserve", ReservationType.CLAUSE_REFUSAL, "2026-10-07T12:05:30Z", demo = true,
            documentSha256 = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(out.signedPdf)),
        )
        assertEquals(expected, out.publishable, "l'empreinte publiée est celle du PDF signé remis au destinataire")
        assertTrue(out.record.demo)
    }

    @Test
    fun `contresigner garde la première signature intacte, mais elle ne couvre que la version antérieure`() {
        val first = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key).signedPdf
        val beside = Placement.defaultFor(1, a4).let { it.copy(yPt = it.yPt + it.heightPt + 10f) }
        val second = workflow.sign(input(first, SignatureIntent(Mention.RECEIVED), beside), demoKey()).signedPdf
        val checks = PadesVerifier.verify(second)
        assertEquals(2, checks.size)
        assertTrue(checks.all { it.intact })
        // La seconde couvre tout le fichier : pas d'alerte de document complété, mais la première est dite antérieure.
        assertEquals(1, checks.count { !it.coversWholeDocument })
        assertFalse(PadesVerifier.modifiedAfterLastSignature(checks))
    }

    @Test
    fun `un tampon qui couvre une signature existante est refusé avant de solliciter la carte`() {
        val first = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key).signedPdf
        val e = assertFailsWith<SealWorkflow.Refused> { workflow.sign(input(first, SignatureIntent(Mention.RECEIVED)), key) }
        assertEquals(K.PROBLEM_STAMP_OVERLAPS, e.messageKey)
    }

    @Test
    fun `des réserves ne peuvent pas être annexées à un PDF déjà signé`() {
        val signed = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key).signedPdf
        val e = assertFailsWith<SealWorkflow.Refused> {
            workflow.sign(input(signed, SignatureIntent(Mention.RECEIVED, reservations = "Colis abîmé", reservationType = ReservationType.RIGHTS)), key)
        }
        assertEquals(K.PROBLEM_ANNEX_ON_SIGNED_PDF, e.messageKey)
    }

    @Test
    fun `une déclaration invalide est refusée avant de toucher la carte`() {
        val e = assertFailsWith<SealWorkflow.Refused> {
            workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED_WITH_RESERVATIONS)), key)
        }
        assertEquals(K.PROBLEM_RESERVATIONS_REQUIRED, e.messageKey)
    }

    @Test
    fun `le cachet agrandi garde sa taille dans le PDF signé et son QR se lit sur la page`() {
        val rect = Placement.defaultFor(1, a4, scale = 1.5f)
        val out = workflow.sign(input(TestPdfs.contract(2), SignatureIntent(Mention.AGREED), rect), key)
        Loader.loadPDF(out.signedPdf).use { doc ->
            val field = doc.getPage(1).annotations.single { it.subtype == "Widget" }.rectangle
            assertEquals(300f, field.width, 0.5f)
            assertEquals(120f, field.height, 0.5f)
        }
        assertEquals(1250, out.stamp.width) // 300 pt à 300 dpi : rendu à la taille réelle, pas étiré
        val page = be.sceau.stamp.PdfFiles.renderPage(out.signedPdf, 1, dpi = 200f)
        assertEquals(out.record.verificationUrl + "-" + out.accessKey, decodeQr(page.getSubimage(page.width / 3, page.height * 2 / 3, page.width * 2 / 3, page.height / 3)))
    }

    @Test
    fun `au plus petit, le cachet imprimé reste lisible à 300 dpi`() {
        val rect = Placement.defaultFor(1, a4, scale = be.sceau.core.StampScale.MIN)
        val out = workflow.sign(input(TestPdfs.contract(2), SignatureIntent(Mention.AGREED), rect), key)
        val page = be.sceau.stamp.PdfFiles.renderPage(out.signedPdf, 1, dpi = 300f)
        assertEquals(out.record.verificationUrl + "-" + out.accessKey, decodeQr(page.getSubimage(page.width / 2, page.height * 3 / 4, page.width / 2, page.height / 4)))
    }

    @Test
    fun `le cachet signé avec la clé de démonstration porte la ligne rouge DÉMONSTRATION`() {
        val out = workflow.sign(input(TestPdfs.contract(), SignatureIntent(Mention.AGREED)), key)
        assertTrue(out.record.demo)
        val img = out.stamp
        val red = (0 until img.height).any { y -> (0 until img.width).any { x -> val c = img.getRGB(x, y); ((c shr 16) and 255) > 150 && ((c shr 8) and 255) < 70 && (c and 255) < 70 } }
        assertTrue(red, "la ligne d'alerte est dessinée sur l'image signée")
    }
}

/** Registre local minimal (voir [SealRegistry]). */
class SealRegistryTest {
    @Test
    fun `un registre ancien format est réécrit sans nom de fichier, nom ni réserves dès sa lecture`() {
        val file = File(Files.createTempDirectory("sceau").toFile(), "seals.json").apply {
            writeText("""[{"sealId":"W0EDQ469A18K","documentName":"CV_Personne.pdf","preparedDocumentSha256":"ab","signerName":"Démo Sceau",
              "mention":"AGREED","mentionText":"Pour accord","reservations":"","signedAt":"2026-10-07T11:59:35Z","verificationUrl":"HTTPS://X/V/W0EDQ469A18K"}]""")
        }
        assertEquals("W0EDQ469A18K", SealRegistry(file).all().single().sealId)
        val text = file.readText()
        assertTrue("CV_Personne" !in text && "Démo Sceau" !in text && "mentionText" !in text, text)
    }

    @Test
    fun `un registre corrompu est mis de côté au lieu de bloquer les signatures`() {
        val dir = Files.createTempDirectory("sceau").toFile()
        val file = File(dir, "seals.json").apply { writeText("{not json") }
        assertEquals(emptyList(), SealRegistry(file).all())
        assertTrue(File(dir, "seals.json.corrupt").exists())
    }

    @Test
    fun `à l'échéance de la publication, le registre efface de lui-même le code de retrait`() {
        val file = File(Files.createTempDirectory("sceau").toFile(), "seals.json")
        var now = Instant.parse("2026-10-11T10:00:00Z")
        val registry = SealRegistry(file) { now }
        registry.add(be.sceau.core.SealRecord("E4X10T4QZXSV", "00", be.sceau.core.Mention.AGREED, null, "2026-10-11T10:00:00Z", "https://x/V/E4X10T4QZXSV"))
        registry.markPublished("E4X10T4QZXSV", true, "0123456789ABCDEFGHJKMNPQRS", Instant.parse("2026-11-11T10:00:00Z"))
        assertEquals("0123456789ABCDEFGHJKMNPQRS", registry.find("E4X10T4QZXSV")?.withdrawalCode, "encore utile avant l'échéance")
        now = Instant.parse("2026-11-11T10:00:00Z")
        val record = registry.find("E4X10T4QZXSV")!!
        assertEquals(null, record.withdrawalCode)
        assertEquals(false, record.published)
        assertFalse("0123456789ABCDEFGHJKMNPQRS" in file.readText(), "effacé du fichier lui-même, pas seulement masqué")
    }
}
