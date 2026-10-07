package be.sceau.desktop.seal

import be.sceau.core.ArmorialQr
import be.sceau.desktop.cameraLike
import be.sceau.desktop.decodeQr
import java.awt.Color
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Lisibilité du QR armorial réel, décodé par ZXing (voir [ArmorialQrImage]). */
class ArmorialQrImageTest {
    private val url = "HTTPS://SCEAU.EXAMPLE.BE/V/E4X10T4QZXSV"

    /** Dessins choisis pour être difficiles pour un QR : sombre, chargé, coloré, transparent. */
    private val drawings: Map<String, BufferedImage> = mapOf(
        "dark navy" to solid(Color(0x10, 0x20, 0x50)),
        "light beige" to solid(Color(0xF0, 0xE6, 0xD0)),
        "red to blue gradient" to BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB).also {
            it.createGraphics().apply { paint = GradientPaint(0f, 0f, Color.RED, 400f, 300f, Color.BLUE); fillRect(0, 0, 400, 300); dispose() }
        },
        "seeded colour noise" to BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB).also { img ->
            val rnd = Random(42)
            for (y in 0 until 256) for (x in 0 until 256) img.setRGB(x, y, rnd.nextInt(0xFFFFFF))
        },
        "transparent with a dark disc" to BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB).also {
            it.createGraphics().apply { color = Color(0x40, 0x10, 0x10); fillOval(30, 30, 240, 240); dispose() }
        },
    )

    @Test
    fun `le QR armorial reste lisible quel que soit le dessin`() {
        drawings.forEach { (name, drawing) ->
            assertEquals(url, decodeQr(ArmorialQrImage.render(url, drawing)), "dessin : $name")
        }
    }

    @Test
    fun `le QR armorial résiste à une capture floue façon appareil photo`() {
        // Le QR imprimé fait 2,6 cm de large, soit ~0,7 mm par module. Un téléphone à 15-30 cm capte environ
        // 7 à 13 px par module ; 6 px + flou est le bas pessimiste de cette fourchette.
        drawings.forEach { (name, drawing) ->
            val qr = ArmorialQrImage.render(url, drawing)
            for (pxPerModule in listOf(6, 8, 12)) {
                val photo = cameraLike(qr, (qr.width / ArmorialQr.SUB) * pxPerModule)
                assertEquals(url, decodeQr(photo), "dessin : $name à $pxPerModule px/module")
            }
        }
    }

    @Test
    fun `une URL de vérification en majuscules tient dans une petite version de QR`() {
        // mode alphanumérique : 39 caractères au niveau H tiennent en version 4 (33 x 33 modules)
        assertTrue(ArmorialQrImage.modules(url).size <= 33)
    }

    @Test
    fun `une URL de vérification trop longue pour un QR artistique est refusée`() {
        assertFailsWith<ArmorialQrImage.UrlTooLongException> {
            ArmorialQrImage.modules("HTTPS://" + "A".repeat(120) + ".BE/V/E4X10T4QZXSV")
        }
    }

    @Test
    fun `sans dessin le tampon reçoit un QR classique`() {
        assertEquals(url, decodeQr(ArmorialQrImage.render(url, null)))
    }

    private fun solid(c: Color) = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB).also {
        it.createGraphics().apply { color = c; fillRect(0, 0, 200, 200); dispose() }
    }
}
