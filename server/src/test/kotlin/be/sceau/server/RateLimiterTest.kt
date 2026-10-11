package be.sceau.server

import be.sceau.server.web.ClientKey
import be.sceau.server.web.FixedWindowLimiter
import be.sceau.server.web.RateLimitRule
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La règle de limitation de débit, isolée de Spring, avec une horloge figée (aucun `sleep`). */
class RateLimiterTest {
    private val clock = MutableClock(Instant.parse("2026-10-07T12:00:00Z"))
    private fun limiter(limit: Int = 3, maxKeys: Int = 10_000) = FixedWindowLimiter(limit, Duration.ofMinutes(1), clock, maxKeys)

    @Test
    fun `les n premières requêtes d'une fenêtre passent et la suivante est refusée`() {
        val l = limiter(3)
        repeat(3) { assertTrue(l.tryAcquire("a").allowed) }
        assertFalse(l.tryAcquire("a").allowed)
    }

    @Test
    fun `le refus dit combien de secondes attendre jusqu'à la fin de la fenêtre, au moins une`() {
        val l = limiter(1)
        l.tryAcquire("a")
        clock.now = clock.now.plusSeconds(45)
        assertEquals(15, l.tryAcquire("a").retryAfterSeconds)
        clock.now = clock.now.plusMillis(14_500)
        assertEquals(1, l.tryAcquire("a").retryAfterSeconds)
    }

    @Test
    fun `la fenêtre suivante repart de zéro`() {
        val l = limiter(2)
        repeat(2) { l.tryAcquire("a") }
        assertFalse(l.tryAcquire("a").allowed)
        clock.now = clock.now.plusSeconds(60)
        assertTrue(l.tryAcquire("a").allowed)
        assertTrue(l.tryAcquire("a").allowed)
        assertFalse(l.tryAcquire("a").allowed)
    }

    @Test
    fun `deux adresses distinctes ont des compteurs indépendants`() {
        val l = limiter(1)
        assertTrue(l.tryAcquire("a").allowed)
        assertFalse(l.tryAcquire("a").allowed)
        assertTrue(l.tryAcquire("b").allowed)
    }

    @Test
    fun `les adresses dont la fenêtre est finie sont purgées de la mémoire`() {
        val l = limiter()
        l.tryAcquire("a"); l.tryAcquire("b")
        clock.now = clock.now.plusSeconds(30)
        assertEquals(0, l.purge(), "fenêtre encore en cours : on garde")
        clock.now = clock.now.plusSeconds(30)
        assertEquals(2, l.purge())
        assertEquals(0, l.size())
    }

    @Test
    fun `la table est balayée d'elle-même à la première requête après une fenêtre, sans purge explicite`() {
        val l = limiter()
        repeat(50) { l.tryAcquire("ip$it") }
        clock.now = clock.now.plusSeconds(61)
        l.tryAcquire("nouvelle")
        assertEquals(1, l.size())
    }

    @Test
    fun `la table est bornée, une nouvelle adresse est refusée quand elle est pleine, une connue continue d'être comptée`() {
        val l = limiter(limit = 2, maxKeys = 3)
        listOf("a", "b", "c").forEach { assertTrue(l.tryAcquire(it).allowed) }
        val refused = l.tryAcquire("d")
        assertFalse(refused.allowed)
        assertEquals(60, refused.retryAfterSeconds)
        assertEquals(3, l.size())
        assertTrue(l.tryAcquire("a").allowed)
        assertFalse(l.tryAcquire("a").allowed)
        clock.now = clock.now.plusSeconds(60)
        assertTrue(l.tryAcquire("d").allowed, "une place s'est libérée à l'expiration des fenêtres")
    }

    @Test
    fun `chaque route a sa catégorie et la santé n'est jamais limitée`() {
        assertEquals(RateLimitRule.VERIFY, RateLimitRule.of("POST", "/verifier"))
        assertNull(RateLimitRule.of("GET", "/verifier"))
        assertEquals(RateLimitRule.API, RateLimitRule.of("DELETE", "/api/seals/X"))
        assertEquals(RateLimitRule.PUBLISH, RateLimitRule.of("POST", "/api/seals"))
        assertEquals(RateLimitRule.LOOKUP, RateLimitRule.of("GET", "/V/E4X10T4QZXSV"))
        assertEquals(RateLimitRule.LOOKUP, RateLimitRule.of("GET", "/v/e4x10t4qzxsv"))
        assertEquals(RateLimitRule.LOOKUP, RateLimitRule.of("GET", "/V"))
        assertNull(RateLimitRule.of("GET", "/actuator/health"))
        assertNull(RateLimitRule.of("GET", "/"))
        assertNull(RateLimitRule.of("GET", "/confidentialite"))
        assertNull(RateLimitRule.of("GET", "/style.css"))
    }

    @Test
    fun `une autre écriture du même chemin est comptée comme lui (encodage, paramètres de chemin, points, barres doublées)`() {
        listOf("/%76erifier", "/verifier;x", "/VERIFIER", "//verifier", "/./verifier", "/x/../verifier", "/verifier/", "/verifier?a=1")
            .forEach { assertEquals(RateLimitRule.VERIFY, RateLimitRule.of("POST", it), it) }
        listOf("/api;x/seals", "/%61pi/seals", "//api//seals").forEach { assertEquals(RateLimitRule.PUBLISH, RateLimitRule.of("POST", it), it) }
        listOf("/api;x/seals/X", "/%61pi/seals/X").forEach { assertEquals(RateLimitRule.API, RateLimitRule.of("DELETE", it), it) }
        listOf("/%56/E4X10T4QZXSV", "/V;a=b/E4X10T4QZXSV").forEach { assertEquals(RateLimitRule.LOOKUP, RateLimitRule.of("GET", it), it) }
    }

    @Test
    fun `un chemin mal encodé ne fait pas échouer le filtre`() {
        assertEquals("/%zz", RateLimitRule.canonicalPath("/%zz"))
        assertEquals("/", RateLimitRule.canonicalPath("/../.."))
        assertEquals("/a+b", RateLimitRule.canonicalPath("/a+b"))
    }

    @Test
    fun `les limites choisies sont celles de la politique annoncée`() {
        val m = java.time.Duration.ofMinutes(1)
        assertEquals(
            listOf(10 to m, 20 to java.time.Duration.ofHours(1), 30 to m, 60 to m),
            RateLimitRule.entries.map { it.limit to it.window },
        )
    }

    @Test
    fun `en IPv6 toutes les adresses d'un même préfixe 64 partagent un compteur, en IPv4 l'adresse elle-même`() {
        assertEquals("203.0.113.7", ClientKey.of("203.0.113.7"))
        assertEquals(ClientKey.of("2001:db8:1:2::1"), ClientKey.of("2001:db8:1:2:aaaa:bbbb:cccc:dddd"))
        assertFalse(ClientKey.of("2001:db8:1:2::1") == ClientKey.of("2001:db8:1:3::1"))
        assertEquals("203.0.113.7", ClientKey.of("::ffff:203.0.113.7"))
    }
}
