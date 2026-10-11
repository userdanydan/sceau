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

    @Test
    fun `les durées proposées sont toutes acceptées par le serveur`() {
        assertTrue(Retention.CHOICES.all(Retention::isValid))
        assertTrue(Retention.DEFAULT_MONTHS in Retention.CHOICES)
    }

    @Test
    fun `un sceau publié avant la création en ligne se relit comme un sceau de l'appli`() {
        val old = """{"sealId":"E4X10T4QZXSV","signerName":"Jean Dupont","mentionText":"Pour accord","signedAt":"2026-10-07T12:00:00Z","demo":false}"""
        val seal = kotlinx.serialization.json.Json.decodeFromString(PublishedSeal.serializer(), old)
        assertTrue(seal.origin == SealOrigin.APP && seal.documentSha256 == null)
    }
}
