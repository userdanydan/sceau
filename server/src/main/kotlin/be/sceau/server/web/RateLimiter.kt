package be.sceau.server.web

import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * Règle de limitation de débit : au plus [limit] requêtes par clé (une adresse IP, voir [ClientKey]) et par fenêtre
 * de [window], les suivantes sont refusées jusqu'à la fin de la fenêtre.
 *
 * **Pourquoi une fenêtre fixe plutôt qu'un seau à jetons.** Un compteur et un instant de début par clé : deux champs,
 * aucune arithmétique flottante, et une règle qu'on énonce en une phrase (« 10 par minute »). Son défaut connu est de
 * laisser passer jusqu'à 2 x [limit] requêtes autour d'un changement de fenêtre ; pour les limites choisies ici
 * (protéger un CPU et rendre l'énumération impraticable) ce facteur 2 est sans conséquence.
 *
 * **RGPD.** Une adresse IP est une donnée personnelle. Elle n'est gardée qu'en mémoire, le temps de sa fenêtre :
 * les entrées expirées sont purgées ([purge], appelée régulièrement et à chaque dépassement de la période de
 * balayage), jamais écrites sur disque, jamais journalisées. La table est bornée à [maxKeys] clés pour qu'un
 * attaquant aux adresses nombreuses ne puisse pas épuiser la mémoire : table pleine après purge, les NOUVELLES clés
 * sont refusées (on échoue fermé, car cette règle sert à protéger le service) tandis que les clés déjà connues
 * continuent d'être comptées.
 *
 * L'horloge est injectée pour que les tests figent le temps (aucun `sleep`). Les méthodes sont synchronisées : la
 * section critique est de quelques opérations de table, bien moins coûteuses que ce qu'elle protège.
 */
class FixedWindowLimiter(
    private val limit: Int,
    private val window: Duration,
    private val clock: Clock,
    private val maxKeys: Int = DEFAULT_MAX_KEYS,
) {
    init {
        require(limit > 0 && !window.isZero && !window.isNegative && maxKeys > 0)
    }

    /** Issue d'une demande : [retryAfterSeconds] n'a de sens que si [allowed] est faux (valeur de `Retry-After`). */
    data class Decision(val allowed: Boolean, val retryAfterSeconds: Long = 0)

    private class Entry(var windowStart: Instant, var count: Int)

    private val entries = HashMap<String, Entry>()
    private var lastSweep: Instant = clock.instant()

    /** Compte une requête de [key] et dit si elle passe. */
    @Synchronized
    fun tryAcquire(key: String): Decision {
        val now = clock.instant()
        if (Duration.between(lastSweep, now) >= window) purgeAt(now)
        val entry = entries[key]
        if (entry == null || now >= entry.windowStart.plus(window)) {
            if (entry == null && entries.size >= maxKeys) {
                purgeAt(now)
                // Table encore pleine de fenêtres en cours : au plus une fenêtre à attendre pour qu'une place se libère.
                if (entries.size >= maxKeys) return Decision(false, window.toSeconds().coerceAtLeast(1))
            }
            entries[key] = Entry(now, 1)
            return Decision(true)
        }
        if (entry.count < limit) {
            entry.count++
            return Decision(true)
        }
        return Decision(false, retryAfter(entry.windowStart.plus(window), now))
    }

    /** Efface les clés dont la fenêtre est terminée ; renvoie leur nombre. */
    @Synchronized
    fun purge(): Int = purgeAt(clock.instant())

    /** Vide la table (tests). */
    @Synchronized
    fun clear() = entries.clear()

    /** Nombre de clés en mémoire (pour les tests et la borne). */
    @Synchronized
    fun size(): Int = entries.size

    private fun purgeAt(now: Instant): Int {
        lastSweep = now
        val before = entries.size
        entries.values.removeIf { now >= it.windowStart.plus(window) }
        return before - entries.size
    }

    /** Secondes entières restantes, arrondies au-dessus, au moins 1 : `Retry-After: 0` inviterait à réessayer aussitôt. */
    private fun retryAfter(end: Instant, now: Instant): Long {
        val millis = Duration.between(now, end).toMillis()
        return ((millis + 999) / 1000).coerceAtLeast(1)
    }

    companion object {
        /**
         * Borne de la table : 10 000 adresses x environ 100 octets = de l'ordre du mégaoctet, négligeable, alors que
         * 10 000 visiteurs distincts dans la même minute dépassent largement l'usage réel de ce site.
         */
        const val DEFAULT_MAX_KEYS = 10_000
    }
}

/**
 * Clé de limitation d'un client à partir de son adresse. En IPv4, l'adresse elle-même. En IPv6, le préfixe /64 :
 * un abonné reçoit au minimum un /64 et peut en tirer 2^64 adresses ; compter par adresse complète lui permettrait de
 * contourner la limite à volonté.
 */
object ClientKey {
    fun of(remoteAddr: String): String {
        if (':' !in remoteAddr || remoteAddr.any { !(it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.') }) return remoteAddr
        // Littéral IPv6 uniquement (vérifié ci-dessus) : getByName n'interroge alors aucun DNS.
        val bytes = runCatching { java.net.InetAddress.getByName(remoteAddr).address }.getOrNull() ?: return remoteAddr
        // Une IPv4 reçue sous forme IPv6 « mappée » ressort en 4 octets : on la traite comme une IPv4.
        if (bytes.size == 4) return bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
        return bytes.take(8).joinToString("") { "%02x".format(it) } + "::/64"
    }
}
