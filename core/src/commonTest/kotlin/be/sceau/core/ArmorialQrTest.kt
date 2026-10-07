package be.sceau.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Règles de la demi-teinte du QR armorial (voir l'en-tête de [ArmorialQr]). */
class ArmorialQrTest {
    private fun matrix(version: Int, dark: (Int, Int) -> Boolean): List<BooleanArray> {
        val size = 17 + 4 * version
        return List(size) { y -> BooleanArray(size) { x -> dark(x, y) } }
    }

    @Test
    fun `les repères de position, les lignes de synchronisation et le motif d'alignement sont des modules fonctionnels`() {
        val v = 3 // 29 x 29, centre d'alignement en 22
        assertTrue(ArmorialQr.isFunctionModule(v, 0, 0))
        assertTrue(ArmorialQr.isFunctionModule(v, 28, 8), "repère haut-droit + informations de format")
        assertTrue(ArmorialQr.isFunctionModule(v, 8, 21), "informations de format en bas à gauche")
        assertTrue(ArmorialQr.isFunctionModule(v, 15, 6), "ligne de synchronisation")
        assertTrue(ArmorialQr.isFunctionModule(v, 20, 24), "motif d'alignement")
        assertFalse(ArmorialQr.isFunctionModule(v, 15, 15), "zone de données")
        assertFalse(ArmorialQr.isFunctionModule(1, 15, 15), "la version 1 n'a pas de motif d'alignement")
    }

    @Test
    fun `chaque ton garde l'écart de contraste dont les décodeurs ont besoin, quelle que soit la couleur du dessin`() {
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val c = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            assertTrue(ArmorialQr.luminance(ArmorialQr.toTone(c, dark = true)) <= ArmorialQr.DARK_MAX + 1e-9, "sombre $r,$g,$b")
            assertTrue(ArmorialQr.luminance(ArmorialQr.toTone(c, dark = false)) >= ArmorialQr.LIGHT_MIN - 1e-9, "clair $r,$g,$b")
        }
    }

    @Test
    fun `les parties transparentes du dessin comptent comme du papier blanc`() {
        assertEquals(0xFFFFFFFF.toInt(), ArmorialQr.toTone(0x00000000, dark = false))
    }

    @Test
    fun `le cœur de chaque module de données suit le QR, le reste suit le dessin`() {
        val m = matrix(2) { x, y -> (x + y) % 2 == 0 }
        val black = 0xFF000000.toInt()
        val out = ArmorialQr.compose(m) { _, _ -> black } // un dessin entièrement noir
        val side = (25 + 2 * ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB
        assertEquals(side * side, out.size)

        fun px(mx: Int, my: Int, dx: Int, dy: Int): Int {
            val sx = (mx + ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB + dx
            val sy = (my + ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB + dy
            return out[sy * side + sx]
        }
        // (11, 12) est un module de données clair : son centre doit être clair bien que le dessin soit noir…
        assertFalse(m[12][11])
        assertTrue(ArmorialQr.luminance(px(11, 12, 2, 2)) >= ArmorialQr.LIGHT_MIN)
        // …tandis que son sous-pixel de coin montre le dessin (noir).
        assertTrue(ArmorialQr.luminance(px(11, 12, 0, 0)) <= ArmorialQr.DARK_MAX)
        // La zone de silence reste blanche.
        assertEquals(0xFFFFFFFF.toInt(), out[0])
    }

    @Test
    fun `chaque module montre sa propre couleur sur au moins 60 pour cent de sa surface, même sur un dessin sombre`() {
        val m = matrix(3) { x, y -> (x * 7 + y * 3) % 5 == 0 }
        val navy = 0xFF102050.toInt()
        val out = ArmorialQr.compose(m) { _, _ -> navy }
        val side = (m.size + 2 * ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB
        for (my in m.indices) for (mx in m.indices) {
            var agree = 0
            for (dy in 0 until ArmorialQr.SUB) for (dx in 0 until ArmorialQr.SUB) {
                val sx = (mx + ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB + dx
                val sy = (my + ArmorialQr.QUIET_ZONE) * ArmorialQr.SUB + dy
                if ((ArmorialQr.luminance(out[sy * side + sx]) < 0.5) == m[my][mx]) agree++
            }
            assertTrue(agree >= 15, "module ($mx,$my): $agree/25")
        }
    }
}
