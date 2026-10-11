package be.sceau.desktop

import be.sceau.core.i18n.K
import be.sceau.signing.NoSigningKeyException
import be.sceau.signing.PinCancelledException

/**
 * Transforme un échec de signature en un message sur lequel le signataire peut agir.
 *
 * Les erreurs de la carte viennent de PKCS#11 (codes comme CKR_PIN_INCORRECT), enveloppées par SunPKCS11 et DSS
 * dans plusieurs couches d'exceptions ; seul le nom du code est fiable, donc toute la chaîne des causes est fouillée.
 * Les cas de PIN comptent le plus : trois PIN erronés bloquent la carte, et le signataire doit le savoir avant de
 * réessayer.
 */
object SigningErrors {
    fun messageKey(error: Throwable): String {
        if (error is SealWorkflow.Refused) return error.messageKey
        val chain = generateSequence(error) { it.cause }.toList()
        val text = chain.joinToString(" | ") { "${it::class.simpleName}: ${it.message}" }
        return when {
            chain.any { it is PinCancelledException } -> K.ERROR_PIN_CANCELLED
            chain.any { it is NoSigningKeyException } -> K.ERROR_NO_SIGNING_KEY
            "CKR_PIN_LOCKED" in text -> K.ERROR_PIN_LOCKED
            "CKR_PIN_INCORRECT" in text || "CKR_PIN_LEN_RANGE" in text -> K.ERROR_PIN_INCORRECT
            // Middleware chargé mais pas de lecteur ni de carte : SunPKCS11 rapporte « 0 slots » ou CKR_TOKEN_NOT_PRESENT.
            "CKR_TOKEN_NOT_PRESENT" in text || "0 slots" in text || "CKR_DEVICE_REMOVED" in text -> K.ERROR_NO_CARD
            // Message levé par EidCard.open (module signing).
            "eID middleware not found" in text -> K.ERROR_NO_MIDDLEWARE
            // Service d'horodatage injoignable ou en refus (pas d'internet, service arrêté) : DSS cite son adresse ou
            // lève une erreur de ressource externe. Rien n'est enregistré ; réessayer plus tard suffit.
            "tsa.belgium.be" in text || chain.any { it::class.simpleName == "DSSExternalResourceException" } ||
                "timestamp" in text.lowercase() -> K.ERROR_TIMESTAMP_UNAVAILABLE
            else -> K.ERROR_UNEXPECTED
        }
    }
}
