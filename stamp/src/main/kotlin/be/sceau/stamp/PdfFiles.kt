package be.sceau.stamp

import be.sceau.core.PageSize
import be.sceau.core.SignatureIntent
import be.sceau.core.TextLayout
import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/**
 * Opérations PDF faites avant la signature, avec PDFBox (le moteur PDF qu'utilise DSS lui-même).
 *
 * Le document remis à la signature doit être définitif : tout ajout après la signature (pages, texte) serait une
 * modification qui casse ou affaiblit la signature. C'est pourquoi l'annexe des réserves est ajoutée ici, *avant*
 * le calcul de l'empreinte et de l'identifiant du sceau.
 *
 * Module partagé : l'appli bureau s'en sert avant de signer, le site pour fabriquer l'annexe d'un sceau créé en ligne.
 */
object PdfFiles {
    /**
     * Résolution de l'aperçu à l'écran : 110 dpi (un peu plus que les 72-96 dpi d'un écran) rend le texte d'une page
     * lisible une fois réduite dans le panneau de droite, sans le coût de rendu (temps, mémoire) d'une résolution
     * d'impression.
     */
    const val PREVIEW_DPI = 110f

    /** Taille de chaque page selon sa crop box : la zone que les lecteurs PDF affichent et impriment. */
    fun pageSizes(pdf: ByteArray): List<PageSize> = Loader.loadPDF(pdf).use { doc ->
        doc.pages.map { PageSize(it.cropBox.width, it.cropBox.height) }
    }

    /** Vrai si le PDF porte déjà des signatures (par exemple, on contresigne un document signé par quelqu'un d'autre). */
    fun isSigned(pdf: ByteArray): Boolean = Loader.loadPDF(pdf).use { it.signatureDictionaries.isNotEmpty() }

    fun renderPage(pdf: ByteArray, pageIndex: Int, dpi: Float = PREVIEW_DPI): BufferedImage =
        Loader.loadPDF(pdf).use { PDFRenderer(it).renderImageWithDPI(pageIndex, dpi) }

    fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    /**
     * Ajoute les réserves en pages d'annexe A4, ou renvoie [pdf] intact quand il n'y en a pas (réécrire un PDF pour
     * rien changerait ses octets et son empreinte).
     *
     * À ne pas utiliser sur un PDF déjà signé : une réécriture complète invaliderait les signatures existantes
     * (`SealWorkflow` de l'appli bureau refuse ce cas avant d'appeler cette fonction).
     */
    fun withAnnex(pdf: ByteArray, tr: Tr, signerName: String, intent: SignatureIntent): ByteArray {
        if (intent.reservationType == null) return pdf
        Loader.loadPDF(pdf).use { doc ->
            addAnnexPages(doc, tr, signerName, intent)
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    /**
     * Les mêmes pages d'annexe, seules, dans un PDF à part, ou null sans réserve. Sert au site : il ne reçoit jamais
     * le document, donc c'est le navigateur qui ajoute ces pages à la fin du PDF de la personne avant d'y poser le
     * cachet (voir `creer.js` côté serveur). L'annexe est ainsi identique à celle de l'appli bureau.
     */
    fun annexPdf(tr: Tr, signerName: String, intent: SignatureIntent): ByteArray? {
        if (intent.reservationType == null) return null
        PDDocument().use { doc ->
            addAnnexPages(doc, tr, signerName, intent)
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    private fun addAnnexPages(doc: PDDocument, tr: Tr, signerName: String, intent: SignatureIntent) {
        val type = intent.reservationType ?: return
        val text = intent.reservations.trim().ifEmpty { tr(K.RESERVATION_RIGHTS_FORMULA) }
        val body = TextLayout.wrap(sanitize(text), TEXT_WIDTH) { width(it, REGULAR, BODY_SIZE) }
        // Le type et son effet juridique sont écrits en toutes lettres dans l'annexe : l'autre partie doit voir non
        // seulement la réserve mais ce qu'elle produit (par exemple qu'une contre-offre attend sa contresignature).
        val introText = listOf(
            tr(K.ANNEX_INTRO, signerName, intent.mentionText(tr)),
            tr(K.ANNEX_TYPE, tr(type.labelKey)),
            tr(K.ANNEX_EFFECT, tr(type.effectKey)),
        ).joinToString("\n")
        val intro = TextLayout.wrap(sanitize(introText), TEXT_WIDTH) { width(it, REGULAR, INTRO_SIZE) }
        // Première page : titre + introduction + ligne vide, puis le corps ; pages suivantes : un titre « suite ».
        val firstPageBodyLines = LINES_PER_PAGE - intro.size - 2
        val first = body.take(firstPageBodyLines)
        val rest = TextLayout.paginate(body.drop(firstPageBodyLines), LINES_PER_PAGE - 1)
            .filter { it.isNotEmpty() }
        addPage(doc, sanitize(tr(K.ANNEX_TITLE)), intro, first)
        rest.forEach { addPage(doc, sanitize(tr(K.ANNEX_CONTINUED)), emptyList(), it) }
    }

    // A4 portrait, marges de 2 cm (56 pt) : l'annexe s'imprime comme le reste d'un document belge courant.
    // Tailles de police en points ; LEADING = interligne, en points.
    private val PAGE = PDRectangle.A4
    private const val MARGIN = 56f
    private val TEXT_WIDTH = PAGE.width - 2 * MARGIN
    private const val TITLE_SIZE = 14f
    private const val INTRO_SIZE = 10f
    private const val BODY_SIZE = 11f
    private const val LEADING = 15f
    private val LINES_PER_PAGE = ((PAGE.height - 2 * MARGIN - 2 * LEADING) / LEADING).toInt()
    private val REGULAR: PDFont = PDType1Font(Standard14Fonts.FontName.HELVETICA)
    private val BOLD: PDFont = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)

    private fun addPage(doc: PDDocument, title: String, intro: List<String>, body: List<String>) {
        val page = PDPage(PAGE)
        doc.addPage(page)
        PDPageContentStream(doc, page).use { cs ->
            var y = PAGE.height - MARGIN
            fun line(text: String, font: PDFont, size: Float) {
                cs.beginText(); cs.setFont(font, size); cs.newLineAtOffset(MARGIN, y); cs.showText(text); cs.endText()
                y -= LEADING
            }
            line(title, BOLD, TITLE_SIZE)
            y -= LEADING
            intro.forEach { line(it, REGULAR, INTRO_SIZE) }
            if (intro.isNotEmpty()) y -= LEADING
            body.forEach { line(it, REGULAR, BODY_SIZE) }
        }
    }

    private fun width(text: String, font: PDFont, size: Float) = font.getStringWidth(text) / 1000f * size

    /**
     * La police standard Helvetica ne connaît que le jeu WinAnsi (toutes les lettres françaises, néerlandaises et
     * allemandes, €, œ…). Les autres caractères (emoji, grec…) sont remplacés par « ? » dans l'annexe plutôt que de
     * faire échouer la signature. Limite connue : le texte Unicode complet reste dans la raison de la signature,
     * qui n'est pas concernée.
     */
    internal fun sanitize(text: String): String = buildString {
        for (ch in text) {
            val s = ch.toString()
            append(
                when {
                    // Les sauts de ligne ne sont pas des glyphes : gardés tels quels, ce sont les paragraphes du signataire (TextLayout.wrap).
                    ch == '\n' || ch == '\r' -> s
                    ch == '\t' -> "    " // tabulation = 4 espaces : WinAnsi n'a pas de glyphe pour elle
                    runCatching { REGULAR.encode(s) }.isSuccess -> s
                    else -> "?"
                },
            )
        }
    }
}
