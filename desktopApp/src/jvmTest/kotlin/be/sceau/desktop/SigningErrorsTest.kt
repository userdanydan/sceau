package be.sceau.desktop

import be.sceau.core.i18n.K
import be.sceau.signing.NoSigningKeyException
import be.sceau.signing.PinCancelledException
import kotlin.test.Test
import kotlin.test.assertEquals

/** Formes d'exception telles que SunPKCS11 et DSS les produisent : le code PKCS#11 est enfoui dans la chaîne des causes. */
class SigningErrorsTest {
    private fun wrapped(inner: Throwable) = RuntimeException("DSS signing failed", java.security.ProviderException("token", inner))

    @Test
    fun `un PIN erroné est signalé comme tel, avec l'avertissement de blocage`() {
        assertEquals(K.ERROR_PIN_INCORRECT, SigningErrors.messageKey(wrapped(Exception("CKR_PIN_INCORRECT"))))
    }

    @Test
    fun `une carte bloquée se distingue d'un PIN erroné`() {
        assertEquals(K.ERROR_PIN_LOCKED, SigningErrors.messageKey(wrapped(Exception("CKR_PIN_LOCKED"))))
    }

    @Test
    fun `sans lecteur ou sans carte dans le lecteur, on demande d'insérer la carte`() {
        assertEquals(K.ERROR_NO_CARD, SigningErrors.messageKey(wrapped(Exception("slotListIndex is 0 but token only has 0 slots"))))
        assertEquals(K.ERROR_NO_CARD, SigningErrors.messageKey(wrapped(Exception("CKR_TOKEN_NOT_PRESENT"))))
    }

    @Test
    fun `l'annulation du PIN, une carte sans clé de signature et les refus ont leurs propres messages`() {
        assertEquals(K.ERROR_PIN_CANCELLED, SigningErrors.messageKey(wrapped(PinCancelledException())))
        assertEquals(K.ERROR_NO_SIGNING_KEY, SigningErrors.messageKey(NoSigningKeyException()))
        assertEquals(K.PROBLEM_STAMP_OVERLAPS, SigningErrors.messageKey(SealWorkflow.Refused(K.PROBLEM_STAMP_OVERLAPS)))
        assertEquals(K.ERROR_UNEXPECTED, SigningErrors.messageKey(IllegalStateException("boom")))
    }

    @Test
    fun `un service d'horodatage injoignable est dit tel quel, sans parler de la carte`() {
        val e = RuntimeException("Unable to process POST call for url [http://tsa.belgium.be/connect]", java.net.ConnectException("Connection refused"))
        assertEquals(K.ERROR_TIMESTAMP_UNAVAILABLE, SigningErrors.messageKey(e))
    }
}
