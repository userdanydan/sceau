package be.sceau.server

import be.sceau.core.PublishedSeal
import be.sceau.server.vault.Hkdf
import be.sceau.server.vault.SealVault
import java.util.HexFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Chiffrement au repos des sceaux publiés (voir l'en-tête de [SealVault]). */
class SealVaultTest {
    private val master = ByteArray(32) { it.toByte() }
    private val vault = SealVault(master)
    private val key = "ABCDEFGHJKMNPQRS"
    private val seal = PublishedSeal("E4X10T4QZXSV", "Jean Dupont", "Pour accord", null, "2026-10-07T12:05:30Z", demo = false)
    private fun hex(s: String) = HexFormat.of().parseHex(s)

    @Test
    fun `HKDF suit le RFC 5869 (vecteur de test 1)`() {
        val okm = Hkdf.derive(ByteArray(22) { 0x0b }, hex("000102030405060708090a0b0c"), hex("f0f1f2f3f4f5f6f7f8f9"), 42)
        assertEquals("3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865", HexFormat.of().formatHex(okm))
    }

    @Test
    fun `un sceau chiffré se relit avec son identifiant, en minuscules aussi`() {
        val sealed = vault.seal(seal, key)
        assertEquals(seal, vault.open("E4X10T4QZXSV", key, sealed))
        assertEquals(seal, vault.open("e4x10t4qzxsv", key, sealed.copy(lookup = vault.lookup("e4x10t4qzxsv"))))
    }

    @Test
    fun `ni le nom ni l'identifiant n'apparaissent dans ce qui est stocké`() {
        val sealed = vault.seal(seal, key)
        val stored = sealed.lookup + String(sealed.ciphertext, Charsets.ISO_8859_1)
        assertFalse("Jean" in stored || "E4X10T4QZXSV" in stored)
    }

    @Test
    fun `sans le bon identifiant ou avec une donnée altérée, rien ne se déchiffre`() {
        val sealed = vault.seal(seal, key)
        assertNull(vault.open("AAAAAAAAAAAA", key, sealed))
        val tampered = sealed.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertNull(vault.open("E4X10T4QZXSV", key, sealed.copy(ciphertext = tampered)))
        assertNull(vault.open("E4X10T4QZXSV", key, sealed.copy(lookup = vault.lookup("AAAAAAAAAAAA"))), "ligne déplacée")
    }

    @Test
    fun `l'empreinte du code de retrait ne vaut que pour son sceau et son code`() {
        val lookup = vault.lookup(seal.sealId)
        val code = "0123456789ABCDEFGHJKMNPQRS"
        val stored = vault.withdrawalMac(lookup, code)
        assertTrue(vault.withdrawalMatches(lookup, code, stored))
        assertFalse(vault.withdrawalMatches(lookup, code.replace('0', '1'), stored))
        assertFalse(vault.withdrawalMatches(vault.lookup("0123456789AB"), code, stored), "recopiée sur une autre ligne, elle ne vaut rien")
        assertFalse(SealVault(ByteArray(32) { 7 }).withdrawalMatches(lookup, code, stored), "une autre clé maîtresse ne la reconnaît pas")
    }

    @Test
    fun `sans la clé d'accès du sceau, même avec la clé maîtresse et le bon identifiant, rien ne se déchiffre`() {
        val sealed = vault.seal(seal, key)
        assertNull(vault.open("E4X10T4QZXSV", "ABCDEFGHJKMNPQRT", sealed))
        assertNull(SealVault(master).open("E4X10T4QZXSV", "0000000000000000", sealed))
    }

    @Test
    fun `chaque chiffrement tire un nonce neuf`() {
        assertNotEquals(vault.seal(seal, key).nonce.toList(), vault.seal(seal, key).nonce.toList())
    }

    @Test
    fun `une clé maîtresse trop courte ou un jeton faible empêchent le démarrage`() {
        assertFailsWith<IllegalArgumentException> { SealVault(ByteArray(16)) }
        assertFailsWith<IllegalArgumentException> { AppProperties(masterKey = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=", adminToken = "court") }
        assertFailsWith<IllegalArgumentException> { AppProperties(masterKey = "", adminToken = "x".repeat(40)) }
    }
}
