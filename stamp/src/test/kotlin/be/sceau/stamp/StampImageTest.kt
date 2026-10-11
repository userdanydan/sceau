package be.sceau.stamp

import be.sceau.stamp.decodeQr
import kotlin.test.Test
import kotlin.test.assertEquals

/** Le tampon complet reste lisible par un lecteur de QR (voir [StampImage]). */
class StampImageTest {
    @Test
    fun `le QR se lit sur le tampon entier, textes compris`() {
        val url = "HTTPS://SCEAU.EXAMPLE.BE/V/E4X10T4QZXSV"
        val stamp = StampImage.render(
            ArmorialQrImage.render(url, null),
            listOf("Signé électroniquement par", "Jean-Baptiste de la Fontaine-Vandenbroucke", "Pour accord", "Le 7 oct. 2026 14:05", "Sceau E4X10T4QZXSV"),
        )
        assertEquals(url, decodeQr(stamp))
        assertEquals(833, stamp.width) // 200 pt à 300 dpi
    }

    private fun hasAlertRed(img: java.awt.image.BufferedImage) =
        (0 until img.height).any { y -> (0 until img.width).any { x -> val c = img.getRGB(x, y); ((c shr 16) and 255) > 150 && ((c shr 8) and 255) < 70 && (c and 255) < 70 } }

    @Test
    fun `la ligne DÉMONSTRATION est en rouge d'alerte sur un cachet de démo, jamais sur un vrai`() {
        val qr = ArmorialQrImage.render("HTTPS://SCEAU.EXAMPLE.BE/V/E4X10T4QZXSV", null)
        val lines = listOf("Signé électroniquement par", "Jean Dupont", "Pour accord", "Le 7 oct. 2026", "Sceau E4X10T4QZXSV", "DÉMONSTRATION")
        assertEquals(true, hasAlertRed(StampImage.render(qr, lines, alertLastLine = true)))
        assertEquals(false, hasAlertRed(StampImage.render(qr, lines, alertLastLine = false)))
    }
}
