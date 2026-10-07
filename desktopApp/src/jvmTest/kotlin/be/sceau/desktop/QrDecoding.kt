package be.sceau.desktop

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.client.j2se.BufferedImageLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.ConvolveOp
import java.awt.image.Kernel

// Outils de test partagés : lecture de QR et simulation de prise de vue, pour juger la lisibilité réelle du QR armorial.

/** Lit un QR comme le ferait une appli de téléphone basée sur ZXing. */
fun decodeQr(image: BufferedImage): String? = runCatching {
    MultiFormatReader().decode(
        BinaryBitmap(HybridBinarizer(BufferedImageLuminanceSource(image))),
        mapOf(DecodeHintType.TRY_HARDER to true),
    ).text
}.getOrNull()

/** Simulation grossière d'un appareil photo : rééchantillonne à [side] px et floute avec un filtre moyenneur 3x3. */
fun cameraLike(image: BufferedImage, side: Int): BufferedImage {
    val small = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
    small.createGraphics().apply {
        setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        drawImage(image, 0, 0, side, side, null)
        dispose()
    }
    return ConvolveOp(Kernel(3, 3, FloatArray(9) { 1f / 9 }), ConvolveOp.EDGE_NO_OP, null).filter(small, null)
}
