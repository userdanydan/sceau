package be.sceau.desktop.seal

import be.sceau.core.ArmorialQr
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import kotlin.math.max

/**
 * Construit l'image du QR armorial : ZXing calcule la matrice du QR, [ArmorialQr] (core) y fond le dessin.
 *
 * Le niveau de correction d'erreur H (30 % du code peut être perdu) est indispensable : le dessin « abîme »
 * délibérément chaque module hors de son centre, et les scans réels ajoutent flou, reflets et défauts d'impression.
 */
object ArmorialQrImage {

    /** L'URL exigerait une version de QR au-delà de [ArmorialQr.MAX_VERSION] : base d'URL trop longue. */
    class UrlTooLongException(val version: Int) :
        IllegalArgumentException("QR version $version exceeds ${ArmorialQr.MAX_VERSION}: verification URL too long")

    /** Modules du QR, `[y][x] == true` pour un module sombre. */
    fun modules(url: String): List<BooleanArray> {
        val qr = Encoder.encode(url, ErrorCorrectionLevel.H)
        if (qr.version.versionNumber > ArmorialQr.MAX_VERSION) throw UrlTooLongException(qr.version.versionNumber)
        val m = qr.matrix
        return List(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } }
    }

    /**
     * @param drawing le dessin d'armoirie du signataire, ou null pour un QR noir et blanc classique.
     * @return un pixel d'image par sous-pixel ; ne l'agrandir qu'en interpolation « plus proche voisin ».
     */
    fun render(url: String, drawing: BufferedImage?): BufferedImage {
        val modules = modules(url)
        val side = (modules.size + 2 * ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB
        val pixels = if (drawing == null) {
            plain(modules, side)
        } else {
            val picture = coverSquare(drawing, side)
            ArmorialQr.compose(modules) { sx, sy -> picture.getRGB(sx, sy) }
        }
        return BufferedImage(side, side, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, side, side, pixels, 0, side) }
    }

    private fun plain(modules: List<BooleanArray>, side: Int): IntArray = IntArray(side * side) { i ->
        val mx = (i % side) / ArmorialQr.SUB - ArmorialQr.QUIET_ZONE
        val my = (i / side) / ArmorialQr.SUB - ArmorialQr.QUIET_ZONE
        val dark = mx in modules.indices && my in modules.indices && modules[my][mx]
        if (dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }

    /**
     * Met le dessin à l'échelle pour couvrir tout le carré et rogne le débord (comme CSS `object-fit: cover`), pour
     * qu'un dessin en paysage ou en portrait ne soit pas déformé. La transparence est gardée : core la traite comme
     * du papier.
     */
    internal fun coverSquare(src: BufferedImage, side: Int): BufferedImage {
        val scale = max(side.toDouble() / src.width, side.toDouble() / src.height)
        val w = (src.width * scale).toInt().coerceAtLeast(side)
        val h = (src.height * scale).toInt().coerceAtLeast(side)
        val out = BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
        g.drawImage(src, (side - w) / 2, (side - h) / 2, w, h, null)
        g.dispose()
        return out
    }
}
