package be.sceau.desktop

import be.sceau.core.PublishRequest
import be.sceau.core.PublishedSeal
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Publication d'un sceau sur la page de vérification, et son retrait.
 *
 * Ce qui part sur le réseau est exactement [PublishedSeal] : ce que le cachet montre déjà. Le serveur le chiffre
 * et l'efface à l'échéance choisie ; le signataire peut le retirer plus tôt ([withdraw]).
 */
open class SealPublisher(
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build(),
) {
    enum class Outcome { OK, UNAUTHORIZED, ALREADY_PUBLISHED, REJECTED, UNREACHABLE }

    open fun publish(baseUrl: String, token: String, seal: PublishedSeal, retentionMonths: Int): Outcome = call {
        val body = JSON.encodeToString(PublishRequest.serializer(), PublishRequest(seal, retentionMonths))
        request(baseUrl, "/api/seals", token).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build()
    }

    open fun withdraw(baseUrl: String, token: String, sealId: String): Outcome = call {
        request(baseUrl, "/api/seals/$sealId", token).DELETE().build()
    }

    private fun request(baseUrl: String, path: String, token: String) =
        HttpRequest.newBuilder(URI.create(baseUrl.trim().trimEnd('/').lowercase() + path))
            .timeout(TIMEOUT)
            .header("Authorization", "Bearer $token")

    private fun call(build: () -> HttpRequest): Outcome = runCatching {
        when (http.send(build(), HttpResponse.BodyHandlers.discarding()).statusCode()) {
            200, 201, 204 -> Outcome.OK
            401 -> Outcome.UNAUTHORIZED
            409 -> Outcome.ALREADY_PUBLISHED
            else -> Outcome.REJECTED
        }
    }.getOrDefault(Outcome.UNREACHABLE)

    companion object {
        /** 10 s : au-delà, le serveur est considéré injoignable plutôt que de bloquer le signataire. */
        val TIMEOUT: Duration = Duration.ofSeconds(10)
        private val JSON = Json { encodeDefaults = true }
    }
}

/** Secret de publication (jeton) : jamais dans les préférences en clair ni dans un fichier. */
interface SecretStore {
    fun read(): String?
    fun write(value: String?)
}

/**
 * Trousseau macOS via l'outil système `security`.
 *
 * Écriture par `security -i` (commandes lues sur l'entrée standard) : le jeton n'apparaît pas dans la ligne de
 * commande, donc pas dans la liste des processus visibles par les autres utilisateurs de la machine.
 * Limite connue : l'entrée de trousseau est protégée par la session macOS, comme tout le trousseau.
 */
class MacKeychain(private val service: String = "be.sceau.publish-token", private val account: String = "sceau") : SecretStore {
    override fun read(): String? = runCatching {
        val p = ProcessBuilder("security", "find-generic-password", "-a", account, "-s", service, "-w").redirectErrorStream(false).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        if (p.waitFor() == 0 && out.isNotEmpty()) out else null
    }.getOrNull()

    override fun write(value: String?) {
        runCatching {
            if (value.isNullOrBlank()) {
                ProcessBuilder("security", "delete-generic-password", "-a", account, "-s", service).start().waitFor()
            } else {
                require(value.none { it == '"' || it == '\n' || it == '\\' }) { "jeton : caractères non autorisés" }
                val p = ProcessBuilder("security", "-i").start()
                p.outputStream.bufferedWriter().use { it.write("add-generic-password -U -a $account -s $service -w \"$value\"\n") }
                p.waitFor()
            }
        }
    }

    companion object {
        fun isAvailable() = System.getProperty("os.name").lowercase().contains("mac")
    }
}

/** Repli hors macOS (et pour les tests) : le jeton ne vit qu'en mémoire, le temps de la session. */
class MemorySecret(private var value: String? = null) : SecretStore {
    override fun read() = value
    override fun write(value: String?) { this.value = value }
}
