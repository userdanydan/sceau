package be.sceau.server

import be.sceau.core.AccessKey
import be.sceau.core.PublicationRules
import be.sceau.core.PublishRequest
import be.sceau.core.PublishedSeal
import be.sceau.server.vault.SealVault
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Base64

/**
 * Le serveur de vérification Sceau (Spring Boot) : la page derrière le QR armorial (`/V/<ID>`), la page « vérifier
 * un PDF signé » et l'API de publication/retrait appelée par l'appli bureau (voir `web/Web.kt`).
 *
 * Ce fichier assemble le domaine serveur : [AppProperties] (secrets lus dans l'environnement, refus de démarrer
 * sans eux), [SealVault] (chiffrement au repos), [SealRepository] (SQL sur la table chiffrée) et [SealService]
 * (règles de publication et purge automatique). L'horloge est un bean pour que les tests puissent la figer.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class SceauServer {
    @Bean
    fun clock(): Clock = Clock.systemUTC()

    @Bean
    fun sealVault(props: AppProperties): SealVault = SealVault(props.masterKeyBytes())
}

fun main(args: Array<String>) {
    runApplication<SceauServer>(*args)
}

/**
 * Secrets lus dans l'environnement. Validés au démarrage : un jeton d'administration vide laisserait n'importe qui
 * retirer n'importe quel sceau, une clé faible ne protégerait rien.
 *
 * [adminToken] : jeton de l'administrateur du site (modération). Il ne sert plus à publier (publication ouverte depuis
 * le 2026-10-11, voir [SealService.publish]) mais à retirer un sceau abusif signalé, quel que soit son code de retrait.
 */
@ConfigurationProperties("app")
// Pas de valeurs par défaut : avec des défauts partout, Kotlin génère un constructeur sans argument que Spring
// préfère, et la validation ci-dessous verrait des secrets vides même quand la configuration les fournit.
data class AppProperties(val masterKey: String, val adminToken: String) {
    init {
        require(adminToken.length >= MIN_TOKEN_LENGTH) { "SCEAU_ADMIN_TOKEN must be set (at least $MIN_TOKEN_LENGTH characters)" }
        require(masterKeyBytes().size >= SealVault.MIN_MASTER_KEY_BYTES) { "SCEAU_MASTER_KEY must be 32 random bytes in base64" }
    }

    /** Clé maîtresse décodée ; une valeur qui n'est pas du base64 donne un tableau vide, donc un refus au démarrage. */
    fun masterKeyBytes(): ByteArray = runCatching { Base64.getDecoder().decode(masterKey.trim()) }.getOrDefault(ByteArray(0))

    companion object {
        /** 32 caractères de `openssl rand -base64 24` : ~190 bits, hors de portée de toute devinette. */
        const val MIN_TOKEN_LENGTH = 32
    }
}

/** SQL sur la table chiffrée ; il ne voit jamais un sceau en clair ni un identifiant de sceau. */
@Repository
class SealRepository(private val jdbc: JdbcClient) {
    /** Faux si la clé de recherche existe déjà : un sceau publié n'est jamais écrasé en silence. */
    fun insert(sealed: SealVault.Sealed, withdrawalMac: ByteArray, expiresAt: Instant): Boolean = jdbc.sql(
        """
        insert into published_seal (lookup, nonce, ciphertext, withdrawal_mac, expires_at) values (?, ?, ?, ?, ?)
        on conflict (lookup) do nothing
        """.trimIndent(),
    ).params(listOf(sealed.lookup, sealed.nonce, sealed.ciphertext, withdrawalMac, OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))).update() == 1

    /**
     * Empreinte du code de retrait d'une ligne : null si la ligne n'existe pas, tableau vide si elle a été publiée avant
     * les codes de retrait (seul l'administrateur peut alors la retirer).
     */
    fun withdrawalMac(lookup: String): ByteArray? = jdbc.sql("select withdrawal_mac from published_seal where lookup = ?")
        .params(listOf(lookup)).query { rs, _ -> rs.getBytes("withdrawal_mac") ?: ByteArray(0) }.optional().orElse(null)

    /** Les lignes expirées ne sont jamais renvoyées, même avant le passage de la purge. */
    fun find(lookup: String, now: Instant): Pair<SealVault.Sealed, Instant>? = jdbc.sql(
        "select nonce, ciphertext, expires_at from published_seal where lookup = ? and expires_at > ?",
    ).params(listOf(lookup, OffsetDateTime.ofInstant(now, ZoneOffset.UTC))).query { rs, _ ->
        SealVault.Sealed(lookup, rs.getBytes("nonce"), rs.getBytes("ciphertext")) to
            rs.getObject("expires_at", OffsetDateTime::class.java).toInstant()
    }.optional().orElse(null)

    /** Nombre de lignes supprimées (0 si le sceau n'était pas publié). */
    fun delete(lookup: String): Int = jdbc.sql("delete from published_seal where lookup = ?").params(listOf(lookup)).update()

    fun purgeExpired(now: Instant): Int =
        jdbc.sql("delete from published_seal where expires_at <= ?").params(listOf(OffsetDateTime.ofInstant(now, ZoneOffset.UTC))).update()
}

/**
 * Intervalle de la purge des sceaux expirés : toutes les heures. Un sceau survit donc au plus une heure à son
 * échéance dans la base, sans jamais être montré entre-temps ([SealRepository.find] filtre déjà les expirés).
 */
private const val PURGE_INTERVAL = "PT1H"

/**
 * Délai avant la première purge : une minute, pour laisser le démarrage se terminer (migrations Flyway, pool de
 * connexions) avant la première requête de suppression.
 */
private const val PURGE_INITIAL_DELAY = "PT1M"

/**
 * Règles de publication : ce qui peut être publié, pour combien de temps, et l'effacement automatique.
 */
@Service
class SealService(private val repo: SealRepository, private val vault: SealVault, private val clock: Clock) {
    /** Issue d'une publication, traduite en code HTTP par la couche web (201, 409, 400). */
    enum class PublishResult { CREATED, ALREADY_PUBLISHED, INVALID }

    /** Issue d'un retrait, traduite en code HTTP par la couche web (204, 403). */
    enum class WithdrawResult { DONE, FORBIDDEN }

    data class Found(val seal: PublishedSeal, val expiresAt: Instant)

    /**
     * Publie un sceau pour la durée demandée. Ouvert à toute copie de l'appli, sans compte ni jeton : le nom affiché
     * est de toute façon « déclaré » (la page le dit), et c'est le code de retrait qui réserve le retrait au publieur.
     * Les abus sont bornés par la limitation de débit ([be.sceau.server.web.RateLimitRule.PUBLISH]) et retirés par
     * l'administrateur sur signalement.
     *
     * Refusé (INVALID) si la demande sort de [PublicationRules], si l'identifiant n'a pas la forme d'un
     * [be.sceau.core.SealId], ou si la date n'est pas un instant ISO-8601 : la page publique doit pouvoir l'afficher.
     */
    fun publish(request: PublishRequest): PublishResult {
        val seal = request.seal
        if (!PublicationRules.isAcceptable(request) || !SEAL_ID.matches(seal.sealId) || !isInstant(seal.signedAt)) return PublishResult.INVALID
        val expiresAt = OffsetDateTime.now(clock).plusMonths(request.retentionMonths.toLong()).toInstant()
        val sealed = vault.seal(seal, request.accessKey)
        val inserted = repo.insert(sealed, vault.withdrawalMac(sealed.lookup, request.withdrawalCode), expiresAt)
        return if (inserted) PublishResult.CREATED else PublishResult.ALREADY_PUBLISHED
    }

    private fun isInstant(text: String) = runCatching { Instant.parse(text) }.isSuccess

    /**
     * Le sceau publié et son échéance, ou null s'il n'existe pas, a expiré, ou si [accessKey] n'est pas la sienne :
     * ces cas se ressemblent tous pour l'appelant, une page devinée ne se distingue pas d'une page inexistante.
     */
    fun find(sealId: String, accessKey: String): Found? {
        if (!SEAL_ID.matches(sealId.uppercase()) || !AccessKey.isValid(accessKey.uppercase())) return null
        val (sealed, expiresAt) = repo.find(vault.lookup(sealId), clock.instant()) ?: return null
        return vault.open(sealId, accessKey, sealed)?.let { Found(it, expiresAt) }
    }

    /**
     * Retrait (RGPD, droit à l'effacement ; ou modération) : la ligne, et donc le sceau, disparaissent.
     *
     * Permis à qui présente le code de retrait de ce sceau, ou à l'administrateur ([admin] vrai). Un sceau absent
     * donne DONE : rien à retirer, et la réponse ne dit pas s'il a existé. Un mauvais code sur un sceau présent donne
     * FORBIDDEN ; cela ne révèle rien de plus que sa page publique, que tout détenteur de l'identifiant voit déjà.
     */
    fun withdraw(sealId: String, code: String?, admin: Boolean): WithdrawResult {
        val lookup = vault.lookup(sealId)
        val stored = repo.withdrawalMac(lookup) ?: return WithdrawResult.DONE
        val allowed = admin || (code != null && stored.isNotEmpty() && vault.withdrawalMatches(lookup, code, stored))
        if (!allowed) return WithdrawResult.FORBIDDEN
        repo.delete(lookup)
        return WithdrawResult.DONE
    }

    /** Effacement « au fil de l'eau » : à chaque [PURGE_INTERVAL], les enregistrements arrivés à échéance sont supprimés. */
    @Scheduled(fixedDelayString = PURGE_INTERVAL, initialDelayString = PURGE_INITIAL_DELAY)
    fun purge(): Int = repo.purgeExpired(clock.instant())

    companion object {
        /** 12 caractères en base 32 de Crockford (SealId de core). Tout le reste n'est même pas recherché. */
        val SEAL_ID = Regex("^[0-9A-HJKMNP-TV-Z]{12}$")
    }
}
