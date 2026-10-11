package be.sceau.core

import kotlin.test.assertNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Identifiant du sceau dérivé de l'empreinte du document (voir [SealId]). */
class SealIdTest {
    @Test
    fun `l'identifiant du sceau est les 60 premiers bits de l'empreinte en base 32 de Crockford`() {
        // Valeurs de référence calculées indépendamment (Python) avec le même découpage des bits.
        assertEquals("041061050R3G", SealId.fromDigest(ByteArray(32) { (it + 1).toByte() }))
        assertEquals("000000000000", SealId.fromDigest(ByteArray(32)))
        assertEquals("ZZZZZZZZZZZZ", SealId.fromDigest(ByteArray(32) { 0xFF.toByte() }))
    }

    @Test
    fun `un identifiant ne contient jamais de lettres qu'un lecteur confondrait avec des chiffres`() {
        val ids = (0 until 200).map { n -> SealId.fromDigest(ByteArray(32) { (it * 31 + n * 7).toByte() }) }
        assertTrue(ids.all { id -> id.length == SealId.LENGTH && id.none { it in "ILOU" } })
    }

    @Test
    fun `une empreinte de moins de 60 bits est refusée`() {
        assertFailsWith<IllegalArgumentException> { SealId.fromDigest(ByteArray(7)) }
    }
}

/** URL du QR : majuscules (mode alphanumérique) et HTTPS hors réseau local (voir [VerificationUrl]). */
class VerificationUrlTest {
    @Test
    fun `l'URL de vérification est en majuscules pour que le QR utilise le mode alphanumérique dense`() {
        val url = VerificationUrl.of("https://sceau.example.be/", "E4X10T4QZXSV", "abcdefghjkmnpqrs")
        assertEquals("HTTPS://SCEAU.EXAMPLE.BE/V/E4X10T4QZXSV-ABCDEFGHJKMNPQRS", url)
        assertTrue(VerificationUrl.isQrAlphanumeric(url))
    }

    @Test
    fun `seules les URL de base https faites de caractères alphanumériques QR sont acceptées`() {
        assertTrue(VerificationUrl.isValidBase("https://sceau.example.be"))
        assertFalse(VerificationUrl.isValidBase("http://sceau.example.be"), "http simple sur un hôte public")
        assertFalse(VerificationUrl.isValidBase("https://sceau.example.be/?a=1"), "? force le mode octet")
        assertFalse(VerificationUrl.isValidBase("https://mon_site.be"), "_ force le mode octet")
        assertFalse(VerificationUrl.isValidBase("https://"))
    }

    @Test
    fun `le http simple n'est accepté que pour la machine locale et le réseau privé`() {
        listOf("http://localhost:8080", "http://127.0.0.1:8080", "http://192.168.1.20:8080", "http://10.0.0.5", "http://172.20.1.1", "http://macbook.local:8080")
            .forEach { assertTrue(VerificationUrl.isValidBase(it), it) }
        listOf("http://172.32.0.1", "http://8.8.8.8", "http://192.169.1.1", "http://.local", "http://300.1.1.1")
            .forEach { assertFalse(VerificationUrl.isValidBase(it), it) }
    }

    @Test
    fun `un identifiant saisi à la main est ramené à sa forme canonique`() {
        assertEquals("E4X10T4QZXSV", SealId.normalize("e4x1-0t4q zxsv"))
        assertEquals("E4X10T4QZXSV", SealId.normalize("E4XIOT4QZXSV")) // I lu 1, O lu 0 (Crockford)
    }

    @Test
    fun `un identifiant de mauvaise longueur ou avec des caractères étrangers est refusé`() {
        assertNull(SealId.normalize("E4X10T4QZXS"))
        assertNull(SealId.normalize("E4X10T4QZXSVV"))
        assertNull(SealId.normalize("../etc/passwd"))
        assertNull(SealId.normalize("E4X10T4QZXS\u00dc")) // U n'existe pas dans l'alphabet
    }

    @Test
    fun `la base locale est reconnue pour avertir que le QR ne servira qu'au signataire`() {
        listOf("http://localhost:8080", "http://192.168.1.20:8080/x", "http://macbook.local", "  http://127.0.0.1  ")
            .forEach { assertTrue(VerificationUrl.isLocalBase(it), it) }
        listOf("https://sceau.example.be", "https://sceau.example.be:8443/v", "http://8.8.8.8", "", "localhost")
            .forEach { assertFalse(VerificationUrl.isLocalBase(it), it) }
    }

    @Test
    fun `l'adresse du site imprimée sous le QR est sans schéma, en minuscules, et absente si trop longue`() {
        assertEquals("localhost:8080", VerificationUrl.displayAddress("http://localhost:8080/"))
        assertEquals("sceau-dan.duckdns.org", VerificationUrl.displayAddress("HTTPS://SCEAU-DAN.DUCKDNS.ORG"))
        assertNull(VerificationUrl.displayAddress("https://un-site-de-verification-au-nom-vraiment-tres-long.example.be"))
    }
}

/** La clé d'accès (80 bits) et la référence complète, telles que saisies par un humain depuis le cachet. */
class AccessKeyTest {
    @Test
    fun `une clé tirée de 10 octets a 16 caractères sûrs, imprimés en quatre groupes`() {
        val k = AccessKey.fromRandom(ByteArray(10) { (it * 37).toByte() })
        assertTrue(AccessKey.isValid(k))
        assertEquals(16, k.length)
        assertEquals("ABCD EFGH JKMN PQRS", AccessKey.grouped("ABCDEFGHJKMNPQRS"))
    }

    @Test
    fun `la référence saisie tolère espaces, tirets, minuscules et les confusions O-0 et I-L-1`() {
        assertEquals("E4X10T4QZXSV" to "ABCDEFGHJKMNPQRS", SealRef.parse("e4x1-0t4q zxsv abcd efgh jkmn pqrs"))
        assertEquals("E4X10T4QZXSV" to "ABCDEFGHJKMNPQRS", SealRef.parse("E4XlOT4QZXSV-ABCDEFGHJKMNPQRS"))
        assertEquals("E4X10T4QZXSV-ABCDEFGHJKMNPQRS", SealRef.format("E4X10T4QZXSV", "ABCDEFGHJKMNPQRS"))
    }

    @Test
    fun `l'identifiant seul, une clé tronquée ou un caractère hors alphabet ne font pas une référence`() {
        assertNull(SealRef.parse("E4X10T4QZXSV"))
        assertNull(SealRef.parse("E4X10T4QZXSV-ABCDEFGHJKMNPQR"))
        assertNull(SealRef.parse("E4X10T4QZXSV-ABCDEFGHJKMNPQRU"))
        assertNull(SealRef.parse("../../etc/passwd/xxxxxxxxxxxxx"))
    }
}
