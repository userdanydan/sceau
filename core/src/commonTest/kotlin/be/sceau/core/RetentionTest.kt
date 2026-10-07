package be.sceau.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Durée de vie d'un sceau publié (RGPD, limitation de la conservation ; voir [Retention]). */
class RetentionTest {
    @Test
    fun `un sceau publié vit entre un mois et dix ans`() {
        assertTrue(Retention.isValid(1))
        assertTrue(Retention.isValid(Retention.MAX_MONTHS))
        assertFalse(Retention.isValid(0), "une page qui n'existerait jamais")
        assertFalse(Retention.isValid(121), "au-delà du délai de prescription contractuelle")
    }
}
