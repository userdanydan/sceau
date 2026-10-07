package be.sceau.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Coupure et pagination de l'annexe des réserves (voir [TextLayout]). */
class TextLayoutTest {
    /** Une unité par caractère : rend les coupures attendues lisibles. */
    private val chars: (String) -> Float = { it.length.toFloat() }

    @Test
    fun `les mots sont répartis gloutonnement dans la largeur de ligne`() {
        assertEquals(listOf("aaa bbb", "ccc"), TextLayout.wrap("aaa bbb ccc", 7f, chars))
    }

    @Test
    fun `les sauts de ligne et lignes vides du signataire sont gardés`() {
        assertEquals(listOf("un", "", "deux"), TextLayout.wrap("un\r\n\ndeux", 10f, chars))
    }

    @Test
    fun `un mot plus large que la ligne est coupé au lieu de déborder`() {
        assertEquals(listOf("BE6853", "900754", "7034 x"), TextLayout.wrap("BE6853900754 7034 x", 6f, chars))
    }

    @Test
    fun `les lignes sont réparties en pages, un texte vide donne quand même une page`() {
        assertEquals(listOf(listOf(1, 2), listOf(3)), TextLayout.paginate(listOf(1, 2, 3), 2))
        assertEquals(listOf(emptyList<Int>()), TextLayout.paginate(emptyList<Int>(), 2))
    }
}
