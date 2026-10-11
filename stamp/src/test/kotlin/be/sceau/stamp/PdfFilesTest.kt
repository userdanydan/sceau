package be.sceau.stamp

import be.sceau.core.Mention
import be.sceau.core.ReservationType
import be.sceau.core.SignatureIntent
import be.sceau.core.i18n.Tr
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Annexe des réserves ajoutée avant la signature (voir [PdfFiles.withAnnex]). */
class PdfFilesTest {
    private val fr = Tr("fr")
    private val pdf = TestPdfs.contract(2)

    @Test
    fun `sans réserves le document reste inchangé octet pour octet`() {
        assertContentEquals(pdf, PdfFiles.withAnnex(pdf, fr, "Jean Dupont", SignatureIntent(Mention.AGREED)))
    }

    @Test
    fun `les réserves sont ajoutées en page d'annexe qui nomme le signataire et la mention`() {
        val intent = SignatureIntent(
            Mention.AGREED_WITH_RESERVATIONS,
            reservations = "Obtention du crédit.\n\nAvant le 1er mars.",
            reservationType = ReservationType.SUSPENSIVE_CONDITION,
        )
        val out = PdfFiles.withAnnex(pdf, fr, "Jean Dupont", intent)
        Loader.loadPDF(out).use { doc ->
            assertEquals(3, doc.numberOfPages)
            val annex = PDFTextStripper().apply { startPage = 3; endPage = 3 }.getText(doc)
            assertTrue("Annexe : réserves du signataire" in annex)
            assertTrue("Jean Dupont" in annex && "Pour accord sous réserve" in annex)
            assertTrue("Avant le 1er mars." in annex)
            // L'autre partie doit voir ce que produit la réserve, pas seulement son texte.
            assertTrue("Type de réserve : Condition suspensive" in annex)
            assertTrue("ne produit ses effets que si" in annex.replace("\n", " "))
        }
    }

    @Test
    fun `une réserve de droits sans texte annexe la formule consacrée`() {
        val out = PdfFiles.withAnnex(pdf, fr, "Jean Dupont", SignatureIntent(Mention.RECEIVED, reservationType = ReservationType.RIGHTS))
        Loader.loadPDF(out).use { doc ->
            val annex = PDFTextStripper().apply { startPage = 3; endPage = 3 }.getText(doc)
            assertTrue("sous réserve de tous droits" in annex)
        }
    }

    @Test
    fun `de longues réserves continuent sur d'autres pages d'annexe`() {
        val long = (1..200).joinToString("\n") { "Réserve numéro $it : conditions particulières." }
        val out = PdfFiles.withAnnex(pdf, fr, "Jean Dupont", SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = long, reservationType = ReservationType.CLAUSE_REFUSAL))
        Loader.loadPDF(out).use { doc ->
            assertTrue(doc.numberOfPages >= 2 + 4, "pages=${doc.numberOfPages}")
            assertTrue("Réserve numéro 200" in PDFTextStripper().getText(doc))
        }
    }

    @Test
    fun `les caractères que la police PDF ne sait pas imprimer deviennent des points d'interrogation au lieu d'échouer`() {
        assertEquals("Prix 10 € ? œuvre", PdfFiles.sanitize("Prix 10 € 😀 œuvre").replace("??", "?"))
    }

    @Test
    fun `l'annexe seule du site a les mêmes pages que celle ajoutée par l'appli`() {
        val intent = SignatureIntent(Mention.RECEIVED, reservationType = ReservationType.RIGHTS)
        val annex = PdfFiles.annexPdf(fr, "Jean Dupont", intent)!!
        Loader.loadPDF(annex).use { doc ->
            assertEquals(1, doc.numberOfPages)
            val text = PDFTextStripper().getText(doc)
            assertTrue("Annexe : réserves du signataire" in text && "Jean Dupont" in text)
        }
        Loader.loadPDF(PdfFiles.withAnnex(pdf, fr, "Jean Dupont", intent)).use { doc ->
            assertEquals(PDFTextStripper().getText(Loader.loadPDF(annex)), PDFTextStripper().apply { startPage = 3 }.getText(doc))
        }
    }

    @Test
    fun `sans réserve le site n'ajoute aucune annexe`() {
        assertEquals(null, PdfFiles.annexPdf(fr, "Jean Dupont", SignatureIntent(Mention.AGREED)))
    }
}
