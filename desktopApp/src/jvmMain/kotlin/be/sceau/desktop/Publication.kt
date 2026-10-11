package be.sceau.desktop

import be.sceau.core.PublicationRules
import be.sceau.core.PublishRequest
import be.sceau.core.PublishedSeal
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.SecureRandom
import java.time.Duration

/**
 * Publication d'un sceau sur la page de vérification, et son retrait.
 *
 * Ce qui part sur le réseau est exactement [PublishedSeal] (ce que le cachet montre déjà), le code de retrait de
 * ce sceau, et sa clé d'accès (avec laquelle le serveur chiffre la page avant de l'oublier). Il n'y a ni compte ni
 * jeton : n'importe quelle copie de l'appli publie (décision du 2026-10-11), et seul le détenteur du code peut
 * ensuite retirer le sceau. Le serveur chiffre le sceau, ne garde qu'une empreinte du code
 * et efface tout à l'échéance choisie ; le signataire peut le retirer plus tôt ([withdraw]).
 */
open class SealPublisher(
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(),
) {
    /** FORBIDDEN : le serveur ne reconnaît pas le code de retrait (sceau publié depuis une autre installation). */
    enum class Outcome { OK, FORBIDDEN, ALREADY_PUBLISHED, REJECTED, UNREACHABLE }

    open fun publish(baseUrl: String, seal: PublishedSeal, retentionMonths: Int, withdrawalCode: String, accessKey: String): Outcome = call {
        val body = JSON.encodeToString(PublishRequest.serializer(), PublishRequest(seal, retentionMonths, withdrawalCode, accessKey))
        request(baseUrl, "/api/seals").header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build()
    }

    open fun withdraw(baseUrl: String, sealId: String, withdrawalCode: String): Outcome = call {
        request(baseUrl, "/api/seals/$sealId").header("Authorization", "Bearer $withdrawalCode").DELETE().build()
    }

    private fun request(baseUrl: String, path: String) =
        HttpRequest.newBuilder(URI.create(baseUrl.trim().trimEnd('/').lowercase() + path)).timeout(TIMEOUT)

    private fun call(build: () -> HttpRequest): Outcome = runCatching {
        when (http.send(build(), HttpResponse.BodyHandlers.discarding()).statusCode()) {
            200, 201, 204 -> Outcome.OK
            401, 403 -> Outcome.FORBIDDEN
            409 -> Outcome.ALREADY_PUBLISHED
            else -> Outcome.REJECTED
        }
    }.getOrDefault(Outcome.UNREACHABLE)

    companion object {
        /** 10 s : au-delà, le serveur est considéré injoignable plutôt que de bloquer le signataire. */
        val TIMEOUT: Duration = Duration.ofSeconds(10)
        private val JSON = Json { encodeDefaults = true }
        private val random = SecureRandom()

        /** Un code de retrait neuf, tiré d'un générateur cryptographique (forme : [PublicationRules.WITHDRAWAL_CODE]). */
        fun newWithdrawalCode(): String =
            PublicationRules.withdrawalCode(ByteArray(PublicationRules.WITHDRAWAL_RANDOM_BYTES).also(random::nextBytes))
    }
}
