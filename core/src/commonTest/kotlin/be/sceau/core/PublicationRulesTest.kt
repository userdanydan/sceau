package be.sceau.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Ce que le serveur accepte de publier sur une page publique, sans compte ni jeton. */
class PublicationRulesTest {
    private val code = "0123456789ABCDEFGHJKMNPQRS"
    private val seal = PublishedSeal("E4X10T4QZXSV", "Jean Dupont", "Pour accord", null, "2026-10-11T10:00:00Z", demo = false)
    private fun request(s: PublishedSeal = seal, months: Int = 12, withdrawal: String = code, key: String = "ABCDEFGHJKMNPQRS") =
        PublishRequest(s, months, withdrawal, key)

    @Test
    fun `une demande ordinaire est acceptée`() {
        assertTrue(PublicationRules.isAcceptable(request()))
    }

    @Test
    fun `sans code de retrait de 26 caractères sûrs, personne ne pourrait retirer le sceau, donc refusé`() {
        assertFalse(PublicationRules.isAcceptable(request(withdrawal = "")))
        assertFalse(PublicationRules.isAcceptable(request(withdrawal = code.dropLast(1))))
        assertFalse(PublicationRules.isAcceptable(request(withdrawal = code.lowercase())), "minuscules : pas la forme produite par l'appli")
        assertFalse(PublicationRules.isAcceptable(request(withdrawal = code.dropLast(1) + "U")), "U est exclu de Crockford")
    }

    @Test
    fun `le nom est obligatoire et borné, la mention aussi`() {
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(signerName = "  "))))
        assertTrue(PublicationRules.isAcceptable(request(seal.copy(signerName = "a".repeat(PublicationRules.MAX_SIGNER_NAME)))))
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(signerName = "a".repeat(PublicationRules.MAX_SIGNER_NAME + 1)))))
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(mentionText = "a".repeat(PublicationRules.MAX_MENTION + 1)))))
    }

    @Test
    fun `un code tiré de 17 octets aléatoires a toujours la forme acceptée par le serveur`() {
        listOf(ByteArray(17), ByteArray(17) { -1 }, ByteArray(17) { it.toByte() }).forEach {
            val c = PublicationRules.withdrawalCode(it)
            assertTrue(PublicationRules.WITHDRAWAL_CODE.matches(c), c)
        }
    }

    @Test
    fun `un nom ou une mention avec des caractères invisibles ou de contrôle est refusé`() {
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(signerName = "Jean\u202EtnopuD"))), "inversion bidi")
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(signerName = "Jean\u200BDupont"))), "espace sans largeur")
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(mentionText = "Pour accord\nFaux"))), "retour à la ligne")
        assertTrue(PublicationRules.isAcceptable(request(seal.copy(signerName = "Zoë Van den Bossche-Müller"))), "accents et tirets admis")
    }

    @Test
    fun `l'empreinte du document est un SHA-256 ou rien, jamais un champ libre`() {
        assertTrue(PublicationRules.isAcceptable(request(seal.copy(documentSha256 = "a".repeat(64)))))
        assertFalse(PublicationRules.isAcceptable(request(seal.copy(documentSha256 = "x".repeat(60_000)))))
    }

    @Test
    fun `sans clé d'accès valable, la page ne pourrait être chiffrée pour ses seuls lecteurs, donc refusé`() {
        assertFalse(PublicationRules.isAcceptable(request(key = "")))
        assertFalse(PublicationRules.isAcceptable(request(key = "ABCDEFGHJKMNPQR")))
    }

    @Test
    fun `la durée suit la règle de conservation`() {
        assertFalse(PublicationRules.isAcceptable(request(months = 0)))
        assertFalse(PublicationRules.isAcceptable(request(months = Retention.MAX_MONTHS + 1)))
    }
}
