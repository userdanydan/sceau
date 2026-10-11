package be.sceau.server.vault

import be.sceau.core.PublishedSeal
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chiffrement au repos des sceaux publiés.
 *
 * Objectif (exigence RGPD de l'utilisateur) : la base seule ne révèle rien, pas même quels sceaux existent.
 *  - La clé de ligne est `lookup = HMAC-SHA256(lookupKey, sealId)` : l'identifiant du sceau n'est jamais stocké.
 *  - Chaque sceau est chiffré en AES-256-GCM sous sa propre clé
 *    `HKDF(masterKey, info = "seal:" + sealId + ":" + cléD'accès)`. La clé d'accès (80 bits, voir `AccessKey` dans
 *    core) est tirée par l'appli, imprimée dans le QR et sur le cachet, reçue à la publication puis oubliée : elle
 *    n'est stockée nulle part. Lire un enregistrement exige donc la clé maîtresse, l'identifiant ET la clé d'accès,
 *    que seuls ont les détenteurs du document : un identifiant deviné ne donne rien, et une base volée avec la clé
 *    maîtresse ne se déchiffre pas non plus.
 *  - GCM authentifie : la clé de recherche est liée comme donnée associée, donc un chiffré recopié sur une autre
 *    ligne, ou altéré, échoue au déchiffrement au lieu de montrer un contenu falsifié.
 *  - Effacer une ligne efface le sceau ; il n'en existe aucune autre copie (ni cache en clair, ni log).
 *  - Le code de retrait d'un sceau n'est gardé que sous forme d'empreinte ([withdrawalMac]) : lire la base ne donne pas
 *    le pouvoir de retirer les sceaux des autres.
 *
 * Les primitives sont celles du JDK (javax.crypto), aucun chiffrement maison ; HKDF (RFC 5869) tient en quelques
 * lignes sur HMAC et est vérifié contre le vecteur de test de la RFC.
 */
class SealVault(masterKey: ByteArray) {
    init {
        require(masterKey.size >= MIN_MASTER_KEY_BYTES) { "master key must be at least $MIN_MASTER_KEY_BYTES bytes" }
    }

    // Deux clés indépendantes dérivées de la clé maîtresse : connaître la clé de recherche ne donne pas celle de chiffrement.
    private val lookupKey = Hkdf.derive(masterKey, salt = SALT, info = "lookup".encodeToByteArray(), length = KEY_BYTES)
    private val encryptionRoot = Hkdf.derive(masterKey, salt = SALT, info = "encryption".encodeToByteArray(), length = KEY_BYTES)
    private val withdrawalKey = Hkdf.derive(masterKey, salt = SALT, info = "withdrawal".encodeToByteArray(), length = KEY_BYTES)
    private val random = SecureRandom()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    /** Une ligne de la table `published_seal`, telle que stockée. */
    data class Sealed(val lookup: String, val nonce: ByteArray, val ciphertext: ByteArray)

    /** Clé de ligne d'un identifiant. Comparée en majuscules : l'URL du QR est en majuscules, un humain peut taper en minuscules. */
    fun lookup(sealId: String): String = hex(hmac(lookupKey, sealId.uppercase().encodeToByteArray()))

    /**
     * Empreinte du code de retrait d'un sceau. HMAC avec une clé du serveur plutôt qu'un simple SHA-256 : sans la clé
     * maîtresse, une base volée ne permet même pas de tester des codes hors ligne. La clé de ligne entre dans le calcul :
     * une empreinte recopiée sur une autre ligne ne vaut pas pour elle.
     */
    fun withdrawalMac(lookup: String, code: String): ByteArray = hmac(withdrawalKey, "$lookup:$code".encodeToByteArray())

    /** Vrai si [code] est le code de retrait dont [stored] est l'empreinte ; comparaison en temps constant. */
    fun withdrawalMatches(lookup: String, code: String, stored: ByteArray): Boolean =
        MessageDigest.isEqual(withdrawalMac(lookup, code), stored)

    /** Chiffre un sceau pour le stockage, sous une clé qui dépend de [accessKey] (jamais stockée). */
    fun seal(record: PublishedSeal, accessKey: String): Sealed {
        val lookup = lookup(record.sealId)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes) // aléatoire par enregistrement : jamais réutilisé avec une même clé
        val plain = json.encodeToString(PublishedSeal.serializer(), record).encodeToByteArray()
        try {
            val cipher = cipher(Cipher.ENCRYPT_MODE, record.sealId, accessKey, nonce, lookup)
            return Sealed(lookup, nonce, cipher.doFinal(plain))
        } finally {
            plain.fill(0) // le clair ne survit pas à l'appel
        }
    }

    /**
     * Null si les données ne s'authentifient pas : mauvaise clé d'accès (GCM échoue, rien n'est révélé), ligne altérée,
     * ou pas le sceau qu'elle prétend être.
     */
    fun open(sealId: String, accessKey: String, sealed: Sealed): PublishedSeal? = runCatching {
        val plain = cipher(Cipher.DECRYPT_MODE, sealId, accessKey, sealed.nonce, sealed.lookup).doFinal(sealed.ciphertext)
        try {
            json.decodeFromString(PublishedSeal.serializer(), plain.decodeToString())
                .takeIf { it.sealId.equals(sealId, ignoreCase = true) }
        } finally {
            plain.fill(0)
        }
    }.getOrNull()

    private fun cipher(mode: Int, sealId: String, accessKey: String, nonce: ByteArray, lookup: String): Cipher {
        val info = "seal:${sealId.uppercase()}:${accessKey.uppercase()}".encodeToByteArray()
        val key = Hkdf.derive(encryptionRoot, salt = SALT, info = info, length = KEY_BYTES)
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(lookup.encodeToByteArray())
            key.fill(0) // Cipher a copié la clé : la nôtre peut être effacée tout de suite
        }
    }

    companion object {
        /** 256 bits : la taille d'une clé AES-256, et ce que produit `openssl rand -base64 32`. */
        const val MIN_MASTER_KEY_BYTES = 32
        /** Clés dérivées : 32 octets = AES-256, et aussi la taille de sortie de HMAC-SHA256. */
        private const val KEY_BYTES = 32
        private const val NONCE_BYTES = 12 // taille de nonce standard de GCM (NIST SP 800-38D)
        private const val TAG_BITS = 128 // tag GCM complet : la taille maximale, recommandée par NIST SP 800-38D
        private val SALT = "sceau-v1".encodeToByteArray() // fixe, versionné : le changer rechiffre tout (les sceaux existants deviennent illisibles)

        internal fun hmac(key: ByteArray, data: ByteArray): ByteArray =
            Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

        private fun hex(b: ByteArray) = java.util.HexFormat.of().formatHex(b)

        /** Comparaison en temps constant, pour les jetons : une différence de durée ne doit pas révéler combien d'octets concordent. */
        fun sameSecret(a: String, b: String): Boolean = MessageDigest.isEqual(a.encodeToByteArray(), b.encodeToByteArray())
    }
}

/** HKDF-SHA256 (RFC 5869) : dérivation de clé en deux temps, extraction puis expansion. */
object Hkdf {
    fun derive(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 1..255 * HASH_BYTES) // borne de la RFC 5869 : au plus 255 blocs de HMAC
        val prk = SealVault.hmac(salt, ikm)
        val out = java.io.ByteArrayOutputStream()
        var previous = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            previous = SealVault.hmac(prk, previous + info + byteArrayOf(counter.toByte()))
            out.write(previous)
            counter++
        }
        prk.fill(0)
        return out.toByteArray().copyOf(length)
    }

    /** Taille de sortie de SHA-256, en octets (le « HashLen » de la RFC). */
    private const val HASH_BYTES = 32
}
