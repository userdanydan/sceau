package be.sceau.signing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Choix de la clé de signature : toujours la clé de non-répudiation (voir [SigningCertificates]). */
class SigningCertificatesTest {
    @Test
    fun `la clé de signature est celle certifiée pour la non-répudiation`() {
        DemoKey().open().use { token ->
            val entry = SigningCertificates.chooseSigningEntry(token.keys)
            assertEquals("Démo Sceau", SigningCertificates.displayName(entry.certificate.certificate))
        }
    }

    @Test
    fun `un jeton sans clé de non-répudiation ne peut pas signer de documents`() {
        assertFailsWith<NoSigningKeyException> { SigningCertificates.chooseSigningEntry(emptyList()) }
    }
}
