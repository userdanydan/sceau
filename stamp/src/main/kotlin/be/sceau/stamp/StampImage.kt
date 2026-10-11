package be.sceau.stamp

import be.sceau.core.Placement
import be.sceau.core.StampScale
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * Dessine le tampon visible : QR armorial à gauche (toute la hauteur), lignes de texte à droite.
 *
 * Rendu à [DPI] **à sa taille réelle** (échelle choisie comprise) pour que le tampon s'imprime net : un tampon agrandi
 * n'est pas une petite image étirée, dont les modules du QR seraient flous à l'impression. Toutes les dimensions
 * (marges, texte, trait) suivent l'échelle : le tampon est identique à toutes les tailles, en plus grand ou plus petit.
 * DSS place ensuite le PNG dans le champ de signature. Le texte est mis en page ici, pas par DSS, pour que l'aperçu
 * approuvé par l'utilisateur soit exactement l'image signée.
 */
object StampImage {
    /** Résolution d'impression : 300 dpi est le minimum usuel pour un texte et des modules de QR nets sur papier. */
    const val DPI = 300
    private const val PX_PER_PT = DPI / 72f // 1 point PDF = 1/72 de pouce
    private const val PADDING = 12

    /** Tailles de texte en pixels à 300 dpi : 30 px = 7,2 pt, 18 px = 4,3 pt (encore lisible, comme des petits caractères). */
    private const val MAX_TEXT_PX = 30f
    private const val MIN_TEXT_PX = 18f

    /** Interligne, en multiple de la taille du texte : 1,25 est l'interligne typographique courant. */
    private const val LINE_SPACING = 1.25f

    private val INK = Color(0x1C, 0x23, 0x30)
    private val MUTED = Color(0x5B, 0x64, 0x75)

    /** Rouge d'alerte de la ligne « DÉMONSTRATION » : #B42318 sur blanc = 6,57:1 (WCAG AA), comme l'erreur du site. */
    private val ALERT = Color(0xB4, 0x23, 0x18)

    /**
     * [alertLastLine] : la dernière ligne est un avertissement (« DÉMONSTRATION » ou « Identité non vérifiée », voir
     * `StampText`) et est dessinée en gras rouge, pour qu'on ne puisse pas la manquer.
     */
    fun render(qr: BufferedImage, lines: List<String>, scale: Float = StampScale.DEFAULT, alertLastLine: Boolean = false): BufferedImage {
        val w = (Placement.STAMP_WIDTH_PT * scale * PX_PER_PT).toInt()
        val h = (Placement.STAMP_HEIGHT_PT * scale * PX_PER_PT).toInt()
        val pad = (PADDING * scale).toInt()
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, w, h)

        // QR : plus proche voisin seulement ; une interpolation flouterait les bords des modules et gênerait la lecture.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        val qrSide = h - 2 * pad
        g.drawImage(qr, pad, pad, qrSide, qrSide, null)

        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = MUTED
        g.stroke = BasicStroke(2f * scale)
        val arc = (16 * scale).toInt()
        g.drawRoundRect(1, 1, w - 3, h - 3, arc, arc)

        val textLeft = pad * 2 + qrSide
        val textWidth = w - textLeft - pad
        // Une seule taille pour toutes les lignes : la plus grande à laquelle la ligne la plus large tient et toutes
        // les lignes tiennent en hauteur.
        var size = MAX_TEXT_PX * scale
        while (size > MIN_TEXT_PX * scale && !fits(g, lines, size, textWidth, h - 2 * pad)) size -= 1f
        val lineHeight = size * LINE_SPACING
        var y = (h - lineHeight * lines.size) / 2 + size
        lines.forEachIndexed { i, line ->
            // Lignes 1 et 2 (nom du signataire, mention) en gras : c'est ce que le lecteur cherche.
            val alert = alertLastLine && i == lines.lastIndex
            val bold = i == 1 || i == 2 || alert
            g.font = Font(Font.SANS_SERIF, if (bold) Font.BOLD else Font.PLAIN, size.toInt())
            g.color = if (alert) ALERT else if (bold) INK else MUTED
            g.drawString(ellipsize(g, line, textWidth), textLeft.toFloat(), y)
            y += lineHeight
        }
        g.dispose()
        return img
    }

    /** Encodage PNG (sans perte) : DSS l'incruste tel quel dans le champ de signature. */
    fun png(image: BufferedImage): ByteArray = ByteArrayOutputStream().also { ImageIO.write(image, "png", it) }.toByteArray()

    private fun fits(g: java.awt.Graphics2D, lines: List<String>, size: Float, width: Int, height: Int): Boolean {
        val bold = g.getFontMetrics(Font(Font.SANS_SERIF, Font.BOLD, size.toInt()))
        return lines.all { bold.stringWidth(it) <= width } && size * LINE_SPACING * lines.size <= height
    }

    /** Dernier recours pour un nom très long à la taille minimale : coupé avec « … » plutôt que de déborder du cadre. */
    private fun ellipsize(g: java.awt.Graphics2D, text: String, width: Int): String {
        val fm = g.fontMetrics
        if (fm.stringWidth(text) <= width) return text
        var t = text
        while (t.isNotEmpty() && fm.stringWidth("$t…") > width) t = t.dropLast(1)
        return "$t…"
    }
}
