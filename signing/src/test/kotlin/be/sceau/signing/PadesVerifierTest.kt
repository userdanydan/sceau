package be.sceau.signing

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** La vérification ne fait aucun appel réseau (voir [PadesVerifier.offlineVerifier]). */
class PadesVerifierTest {
    @Test
    fun `la vérification ne suit jamais une adresse inscrite dans un certificat du document (anti-SSRF)`() {
        assertNull(PadesVerifier.offlineVerifier().aiaSource)
        assertNull(PadesVerifier.offlineVerifier().ocspSource)
        assertNull(PadesVerifier.offlineVerifier().crlSource)
    }

    private fun check(indication: String) = SignatureCheck(true, "Jean Dupont", null, null, indication)

    @Test
    fun `seule la conclusion TOTAL_PASSED de DSS présente le certificat comme reconnu`() {
        assertTrue(check("TOTAL_PASSED").trusted)
        assertFalse(check("INDETERMINATE").trusted)
        assertFalse(check("TOTAL_FAILED").trusted)
    }
}
