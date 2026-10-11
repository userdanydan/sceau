package be.sceau.core

import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Identité du produit et texte de confiance (voir `Product.kt`). */
class ProductTest {
    @Test
    fun `un certificat n'est présenté comme reconnu que si la validation l'établit, sinon il est dit non vérifié`() {
        assertEquals(K.VERIFY_UNTRUSTED, TrustDisplay.messageKey(false))
        assertEquals(K.VERIFY_TRUSTED, TrustDisplay.messageKey(true))
    }

    @Test
    fun `le texte d'un certificat non vérifié dit qu'il n'est pas vérifié auprès d'une autorité reconnue, dans les trois langues`() {
        assert("non vérifié auprès d'une autorité reconnue" in Tr("fr")(K.VERIFY_UNTRUSTED))
        for (lang in listOf("fr", "nl", "en")) listOf(K.VERIFY_UNTRUSTED, K.VERIFY_TRUSTED).forEach { assertNotEquals("", Tr(lang)(it)) }
    }

    @Test
    fun `le contact du produit est défini une seule fois et complet`() {
        assertEquals("Daniel Dan", Product.CONTACT_NAME)
        assert("@" in Product.CONTACT_EMAIL)
    }
}
