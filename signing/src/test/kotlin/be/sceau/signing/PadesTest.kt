package be.sceau.signing

import be.sceau.core.PageSize
import be.sceau.core.Placement
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.Date
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Signature PAdES et vérification hors ligne, avec la clé de démonstration (même code que l'appli et le serveur). */
class PadesTest {
    private val letter = PageSize(612f, 792f)
    private val blank: ByteArray = PDDocument().use { d -> d.addPage(PDPage()); ByteArrayOutputStream().also { d.save(it) }.toByteArray() }
    private val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(50, 20, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
    private val at = Date.from(Instant.parse("2026-10-07T12:05:30Z"))
    private val key = DemoKey(validFrom = Instant.parse("2026-10-06T00:00:00Z"))

    private fun sign(
        pdf: ByteArray,
        rect: be.sceau.core.StampRect = Placement.defaultFor(0, letter),
        timestamp: eu.europa.esig.dss.spi.x509.tsp.TSPSource? = null,
    ) = key.open().use { t ->
        val entry = SigningCertificates.chooseSigningEntry(t.keys)
        PadesSigner.sign(PadesSigner.Request(pdf, t, entry, "Démo Sceau", "Pour accord", png, rect, letter, at, timestamp))
    }

    @Test
    fun `une signature fraîche est intacte, datée et porte la mention`() {
        val check = PadesVerifier.verify(sign(blank)).single()
        assertTrue(check.intact)
        assertEquals("Démo Sceau", check.signerName)
        assertEquals("Pour accord", check.reason)
        assertEquals(at, check.signingTime)
    }

    @Test
    fun `un octet modifié après la signature rend la signature invalide`() {
        val signed = sign(blank)
        // On falsifie la mention (« Pour accord » -> « Pour accorD ») : elle est dans la partie couverte par la
        // signature. Altérer un octet au hasard tomberait souvent dans /Contents (la valeur de signature et son
        // remplissage), seule zone exclue de l'empreinte par construction, et ne prouverait rien.
        val text = String(signed, Charsets.ISO_8859_1)
        val at = text.indexOf("Pour accord")
        assertTrue(at > 0)
        val tampered = signed.copyOf().also { it[at + "Pour accor".length] = 'D'.code.toByte() }
        val check = PadesVerifier.verify(tampered).single()
        assertEquals("Pour accorD", check.reason, "le document falsifié reste lisible")
        assertFalse(check.intact, "un document modifié ne doit jamais être déclaré intact")
    }

    @Test
    fun `un PDF complété après sa signature est signalé, même si la signature reste intacte`() {
        val signed = sign(blank)
        assertFalse(PadesVerifier.modifiedAfterLastSignature(PadesVerifier.verify(signed)))
        // Une révision ajoutée après coup : ici un simple commentaire PDF, mais ce pourrait être une page modifiée.
        val completed = signed + "\n% ajout après la signature\n".encodeToByteArray()
        val checks = PadesVerifier.verify(completed)
        assertTrue(checks.single().intact, "la plage signée, elle, n'a pas bougé")
        assertTrue(PadesVerifier.modifiedAfterLastSignature(checks))
    }

    @Test
    fun `des blancs ajoutés en fin de fichier par un transfert ne passent pas pour une modification`() {
        val checks = PadesVerifier.verify(sign(blank) + "\r\n\n".encodeToByteArray())
        assertFalse(PadesVerifier.modifiedAfterLastSignature(checks))
    }

    @Test
    fun `avec une autorité d'horodatage reconnue, la date certifiée est celle de l'autorité, pas celle de l'ordinateur`() {
        val certified = Date.from(Instant.parse("2026-10-07T12:05:42Z"))
        val check = PadesVerifier.verify(sign(blank, timestamp = TestTsa.source(certified)), timestampAnchors = listOf(TestTsa.ca)).single()
        assertTrue(check.intact)
        assertEquals(certified, check.timestampTime)
        assertEquals(TestTsa.NAME, check.timestampAuthority)
        assertTrue(check.timestampCertified)
    }

    @Test
    fun `un horodatage fabriqué au nom de BOSA n'est jamais dit certifié`() {
        val forged = TestTsa.forger(Date.from(Instant.parse("2020-01-01T00:00:00Z")), "QTSP: FPS Policy and Support - BOSA")
        val check = PadesVerifier.verify(sign(blank, timestamp = forged)).single() // ancres par défaut : la vraie CA de BOSA
        assertEquals("QTSP: FPS Policy and Support - BOSA", check.timestampAuthority, "le nom prétendu est lu…")
        assertFalse(check.timestampCertified, "…mais jamais présenté comme certifié")
    }

    @Test
    fun `sans autorité d'horodatage, aucune date certifiée n'est prétendue`() {
        val check = PadesVerifier.verify(sign(blank)).single()
        assertEquals(null, check.timestampTime)
        assertEquals(null, check.timestampAuthority)
    }

    @Test
    fun `un document sans signature n'en rapporte aucune`() {
        assertEquals(emptyList(), PadesVerifier.verify(blank))
    }

    @Test
    fun `un cachet qui recouvre une signature existante est refusé avant la signature`() {
        val signed = sign(blank)
        assertFalse(PadesSigner.checkPlacement(signed, Placement.defaultFor(0, letter), letter))
        val ailleurs = Placement.fromPreviewClick(0, 306f, 100f, 612f, 792f, letter)
        assertTrue(PadesSigner.checkPlacement(signed, ailleurs, letter))
    }
}
