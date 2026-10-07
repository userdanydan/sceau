package be.sceau.core

import kotlin.test.assertFalse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Conversion clic d'aperçu → rectangle PDF, et le piège des origines haut/bas (voir [Placement]). */
class PlacementTest {
    private val a4 = PageSize(595f, 842f)

    @Test
    fun `un clic près du haut de l'aperçu met le tampon près du haut de la page PDF`() {
        // Aperçu à demi-échelle ; clic au centre, vers le haut. En PDF, y croît vers le haut.
        val r = Placement.fromPreviewClick(0, 297.5f / 2, 100f / 2, 595f / 2, 842f / 2, a4)
        assertEquals(297.5f - 100f, r.xPt)
        assertEquals(842f - 100f - 40f, r.yPt) // centre à 100 pt du haut, demi-hauteur 40
    }

    @Test
    fun `le tampon reste entièrement dans la page`() {
        val corner = Placement.fromPreviewClick(2, 0f, 842f, 595f, 842f, a4)
        assertEquals(StampRect(2, 0f, 0f, 200f, 80f), corner)
        val other = Placement.fromPreviewClick(0, 595f, 0f, 595f, 842f, a4)
        assertEquals(595f - 200f, other.xPt)
        assertEquals(842f - 80f, other.yPt)
    }

    @Test
    fun `le rectangle d'aperçu est l'inverse de la conversion du clic`() {
        val r = Placement.fromPreviewClick(0, 300f, 400f, 595f, 842f, a4)
        val back = Placement.toPreview(r, a4, 595f, 842f)
        listOf(200f, 360f, 200f, 80f).zip(back).forEach { (expected, actual) -> assertEquals(expected, actual, 0.01f) }
    }

    @Test
    fun `par défaut le tampon se place en bas à droite avec des marges d'un demi-pouce`() {
        assertEquals(StampRect(1, 595f - 200f - 36f, 36f, 200f, 80f), Placement.defaultFor(1, a4))
    }

    @Test
    fun `DSS reçoit la distance depuis le haut de la page, pas la coordonnée y du PDF`() {
        val bottomRight = Placement.defaultFor(0, a4)
        assertEquals(842f - 36f - 80f, Placement.topOffsetPt(bottomRight, a4))
    }
}

class StampScaleTest {
    private val a4 = PageSize(595f, 842f)
    private val a6 = PageSize(298f, 420f)

    @Test
    fun `l'échelle reste entre 75 et 200 pour cent`() {
        assertEquals(StampScale.MIN, StampScale.clamp(0.3f, a4))
        assertEquals(StampScale.MAX, StampScale.clamp(5f, a4))
        assertEquals(1.3f, StampScale.clamp(1.3f, a4))
    }

    @Test
    fun `une petite page plafonne l'échelle pour que le cachet y tienne en entier`() {
        assertEquals(298f / 200f, StampScale.maxFor(a6))
        val r = Placement.defaultFor(0, a6, scale = 2f)
        assertTrue(r.xPt >= 0f && r.xPt + r.widthPt <= a6.widthPt + 0.01f)
    }

    @Test
    fun `au curseur, le cachet grandit autour de son centre et reste dans la page`() {
        val r = Placement.fromPreviewClick(0, 297.5f, 421f, 595f, 842f, a4)
        val big = Placement.resized(r, a4, 1.5f)
        assertEquals(300f, big.widthPt)
        assertEquals(120f, big.heightPt)
        assertEquals(r.xPt + r.widthPt / 2, big.xPt + big.widthPt / 2, 0.01f)
        assertEquals(r.yPt + r.heightPt / 2, big.yPt + big.heightPt / 2, 0.01f)
        // Au bord de la page, l'agrandissement est ramené à l'intérieur.
        val corner = Placement.resized(Placement.defaultFor(0, a4), a4, 2f)
        assertTrue(corner.xPt + corner.widthPt <= a4.widthPt + 0.01f && corner.yPt >= 0f)
    }

    @Test
    fun `en tirant le coin, le coin opposé reste fixe et les proportions sont gardées`() {
        val r = Placement.fromPreviewClick(0, 200f, 300f, 595f, 842f, a4)
        val topBefore = Placement.topOffsetPt(r, a4)
        // Coin tiré à 300 x 120 pt du coin haut-gauche (aperçu à l'échelle 1:1)
        val big = Placement.resizedByCorner(r, a4, 595f, 842f, r.xPt + 300f, topBefore + 120f)
        assertEquals(r.xPt, big.xPt)
        assertEquals(topBefore, Placement.topOffsetPt(big, a4), 0.01f)
        assertEquals(1.5f, Placement.scaleOf(big), 0.001f)
        assertEquals(2.5f, big.widthPt / big.heightPt, 0.001f)
    }

    @Test
    fun `tirer le coin au-delà des limites s'arrête aux bornes`() {
        val r = Placement.fromPreviewClick(0, 200f, 300f, 595f, 842f, a4)
        val tiny = Placement.resizedByCorner(r, a4, 595f, 842f, r.xPt + 10f, Placement.topOffsetPt(r, a4) + 4f)
        assertEquals(StampScale.MIN, Placement.scaleOf(tiny), 0.001f)
    }

    @Test
    fun `une flèche déplace le tampon d'un pas fin, Maj d'un grand pas`() {
        assertEquals(5f, Placement.keyStepPt(large = false))
        assertEquals(36f, Placement.keyStepPt(large = true))
    }

    @Test
    fun `déplacer le tampon vers la droite et le haut suit l'espace PDF et reste dans la page`() {
        val start = StampRect(0, 100f, 100f, 200f, 80f)
        assertEquals(StampRect(0, 105f, 105f, 200f, 80f), Placement.moved(start, a4, 5f, 5f))
        assertEquals(StampRect(0, 0f, 0f, 200f, 80f), Placement.moved(start, a4, -500f, -500f))
        assertEquals(StampRect(0, 595f - 200f, 842f - 80f, 200f, 80f), Placement.moved(start, a4, 900f, 900f))
    }

    @Test
    fun `les quatre positions prédéfinies sont les coins de la page, à une marge du bord`() {
        fun at(p: StampPosition) = Placement.atPosition(1, a4, 1f, p)
        assertEquals(StampRect(1, 595f - 200f - 36f, 36f, 200f, 80f), at(StampPosition.BOTTOM_RIGHT))
        assertEquals(StampRect(1, 36f, 36f, 200f, 80f), at(StampPosition.BOTTOM_LEFT))
        assertEquals(StampRect(1, 595f - 200f - 36f, 842f - 80f - 36f, 200f, 80f), at(StampPosition.TOP_RIGHT))
        assertEquals(StampRect(1, 36f, 842f - 80f - 36f, 200f, 80f), at(StampPosition.TOP_LEFT))
    }

    @Test
    fun `la zone annoncée est celle du centre du tampon, par tiers de page`() {
        assertEquals(PageZone.BOTTOM_RIGHT, Placement.zoneOf(Placement.defaultFor(0, a4), a4))
        assertEquals(PageZone.TOP_LEFT, Placement.zoneOf(Placement.atPosition(0, a4, 1f, StampPosition.TOP_LEFT), a4))
        assertEquals(PageZone.CENTER, Placement.zoneOf(StampRect(0, 197.5f, 381f, 200f, 80f), a4))
        assertEquals(PageZone.TOP, Placement.zoneOf(StampRect(0, 197.5f, 700f, 200f, 80f), a4))
    }
}
