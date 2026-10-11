package be.sceau.server.web

import be.sceau.core.i18n.K
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.core.annotation.Order
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.util.UriUtils
import java.time.Clock
import java.time.Duration

/**
 * Limites de débit par adresse IP du client, par catégorie de requête. Chaque catégorie a son propre compteur : épuiser
 * `/verifier` ne bloque pas la lecture d'une page de sceau.
 *
 * - [VERIFY] : `POST /verifier`, 10 par minute. Chaque dépôt déclenche une vérification de PDF (jusqu'à 20 Mo, analyse
 *   DSS) qui occupe un des rares cœurs de la VM (1 cœur) ; un humain en fait quelques-unes par minute au plus.
 * - [PUBLISH] : `POST /api/seals`, 20 par heure. La publication est ouverte à tous, sans compte (2026-10-11) : c'est
 *   cette limite qui empêche de remplir la base. Un signataire publie un sceau par document signé ; 20 par heure
 *   couvre une matinée de signatures, alors qu'un robot sur une adresse plafonne à ~480 lignes par jour (~0,5 Mo).
 * - [API] : le reste de `/api/…` (retrait), 30 par minute. Borne le devinage d'un code de retrait (130 bits) ou du
 *   jeton d'administration : au mieux 30 essais par minute et par adresse.
 * - [LOOKUP] : `GET /V` et `GET /V/…`, 60 par minute. Un identifiant fait 60 bits (10^18 possibilités) : à 60
 *   essais par minute et par adresse, l'énumérer est impraticable, alors qu'un lecteur légitime en consulte un ou deux.
 *
 * Tout le reste (accueil, formulaire, feuille de style, confidentialité, `/actuator/health`) n'est pas limité : la
 * sonde de santé de l'hébergeur ne doit jamais recevoir 429.
 */
enum class RateLimitRule(val limit: Int, val window: Duration) {
    VERIFY(10, Duration.ofMinutes(1)),
    PUBLISH(20, Duration.ofHours(1)),
    API(30, Duration.ofMinutes(1)),
    LOOKUP(60, Duration.ofMinutes(1));

    companion object {
        /**
         * Catégorie d'une requête, ou null si elle n'est pas limitée. Le chemin est mis en minuscules car le site
         * accepte `/v/<id>` comme `/V/<ID>` ; les méthodes HEAD comptent comme GET (même coût, même fuite).
         */
        fun of(method: String, path: String): RateLimitRule? {
            val p = canonicalPath(path).lowercase()
            return when {
                p == "/verifier" && method == "POST" -> VERIFY
                p == "/api/seals" && method == "POST" -> PUBLISH
                p == "/api" || p.startsWith("/api/") -> API
                (p == "/v" || p.startsWith("/v/")) && (method == "GET" || method == "HEAD") -> LOOKUP
                else -> null
            }
        }

        /**
         * Le chemin tel que le routage de Spring le comprend, à partir du chemin brut de la requête (`requestURI`).
         *
         * Pourquoi : `requestURI` est la forme écrite par le client, alors que Spring route sur la forme décodée, sans
         * paramètres de chemin. Comparer la forme brute laissait `POST /%76erifier`, `/verifier;x` ou `/api;x/seals`
         * atteindre le contrôleur sans être comptés, ce qui annulait la limite. On refait donc les mêmes étapes que
         * Tomcat et Spring, dans le même ordre : retirer les paramètres `;…` de chaque segment (avant décodage, un
         * `%3B` reste un caractère du segment), décoder les `%xx` (un `+` reste un `+` dans un chemin), ignorer les
         * segments vides et `.`, résoudre `..`. Si on en fait trop (un chemin bizarre compté à tort), le seul effet
         * est un compteur plus strict pour un client qui écrit ses URL de travers : sans conséquence.
         */
        fun canonicalPath(rawUri: String): String {
            val segments = ArrayDeque<String>()
            for (raw in rawUri.substringBefore('?').split('/')) {
                val segment = runCatching { UriUtils.decode(raw.substringBefore(';'), Charsets.UTF_8) }
                    // Un `%` mal formé : Tomcat refuse la requête (400) ; on garde le segment brut, qui ne vise rien.
                    .getOrDefault(raw)
                when (segment) {
                    "", "." -> Unit
                    ".." -> segments.removeLastOrNull()
                    else -> segments.addLast(segment)
                }
            }
            return segments.joinToString("/", prefix = "/")
        }
    }
}

/**
 * Applique [RateLimitRule] avant tout contrôleur. Réponse refusée : 429 avec `Retry-After` (secondes) et une phrase
 * courte dans la langue de la requête (`?lang=` ou `Accept-Language`), en texte brut.
 *
 * **Adresse du client.** On lit `getRemoteAddr()` et rien d'autre : avec `server.forward-headers-strategy=native`
 * (production, derrière Caddy), Tomcat (`RemoteIpValve`) y a déjà substitué l'adresse issue de `X-Forwarded-For`, et
 * seulement si la requête vient d'un proxy de confiance : par défaut les réseaux privés (10/8, 172.16/12, 192.168/16,
 * 127/8, 169.254/16 et IPv6 locales), ce qui couvre le réseau Docker où Caddy joint le serveur. Un client d'Internet
 * qui enverrait lui-même un `X-Forwarded-For` ne serait pas cru (la requête ne vient pas d'un proxy de confiance), et
 * Caddy écrase de toute façon cet en-tête. Lire l'en-tête ici nous-mêmes rouvrirait la porte à la falsification.
 * Sans proxy (boucle locale Docker), c'est l'adresse de la connexion.
 *
 * **RGPD.** Rien n'est journalisé : ni dépassement, ni adresse. Les compteurs ne vivent qu'en mémoire
 * ([FixedWindowLimiter]) et la purge est planifiée ([purge]) pour qu'ils disparaissent même sans trafic.
 *
 * Ordre : après [SecurityHeaders] pour que la réponse 429 porte aussi les en-têtes de sécurité.
 */
@Component
@Order(RateLimitFilter.ORDER)
class RateLimitFilter(
    clock: Clock,
    private val messages: org.springframework.context.MessageSource,
    private val locales: org.springframework.web.servlet.LocaleResolver,
) : OncePerRequestFilter() {
    private val limiters = RateLimitRule.entries.associateWith {
        FixedWindowLimiter(it.limit, it.window, clock)
    }

    override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
        val rule = RateLimitRule.of(req.method, req.requestURI)
        if (rule != null) {
            val decision = limiters.getValue(rule).tryAcquire(ClientKey.of(req.remoteAddr))
            if (!decision.allowed) {
                res.status = 429
                res.setHeader("Retry-After", decision.retryAfterSeconds.toString())
                res.contentType = "text/plain;charset=UTF-8"
                // Même langue que les pages : LocaleResolver et MessageSource de Spring (I18n.kt).
                res.writer.write(messages.getMessage(K.WEB_RATE_LIMITED, arrayOf(decision.retryAfterSeconds), locales.resolveLocale(req)))
                return
            }
        }
        chain.doFilter(req, res)
    }

    /** Chaque minute : les adresses dont la fenêtre est finie quittent la mémoire, même si plus personne ne vient. */
    @Scheduled(fixedRate = 60_000)
    fun purge() {
        limiters.values.forEach { it.purge() }
    }

    /** Pour les tests : repart de compteurs vides. */
    internal fun reset() {
        limiters.values.forEach { it.clear() }
    }

    companion object {
        /** [SecurityHeaders] a l'ordre 10 : il passe avant (plus petit = plus tôt). */
        const val ORDER = 20
    }
}
