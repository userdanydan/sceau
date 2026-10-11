package be.sceau.core

/**
 * Identifiant court d'un sceau, imprimé sur le tampon et encodé dans le QR armorial sous forme d'URL de vérification.
 *
 * [fromDigest] transforme une empreinte en identifiant. L'appelant (`SealWorkflow.sign`) lui passe
 * SHA-256(empreinte du document préparé, annexe comprise + instant de signature) : un identifiant désigne une
 * signature précise, et re-signer le même document donne un nouveau sceau (deux signatures distinctes ne partagent
 * jamais une page de vérification). 12 caractères en base 32 de Crockford = 60 bits : pour un registre
 * personnel de quelques milliers de sceaux, la probabilité de collision reste sous un sur un milliard, et l'URL
 * reste assez courte pour un QR artistique (voir [VerificationUrl]).
 */
object SealId {
    const val LENGTH = 12

    /** Base 32 de Crockford : ni I, ni L, ni O, ni U, pour qu'un humain qui lit l'identifiant sur papier ne confonde pas 1/I/L ou 0/O. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    /**
     * Identifiant tel que saisi par un humain (copié d'un papier, tapé sur un téléphone) → identifiant canonique,
     * ou null s'il ne peut pas en être un. Tolérances de la base 32 de Crockford : majuscules/minuscules, espaces et
     * tirets de lecture ignorés, I et L lus comme 1, O lu comme 0 (l'alphabet n'a ni I, ni L, ni O). Sert aussi à
     * garantir qu'un identifiant saisi sur le site ne contient rien d'autre que des caractères sûrs pour une URL.
     */
    fun normalize(input: String): String? {
        val id = input.uppercase().filterNot { it == ' ' || it == '-' }
            .map { when (it) { 'I', 'L' -> '1'; 'O' -> '0'; else -> it } }.joinToString("")
        return id.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** Les [LENGTH] premiers groupes de 5 bits de [digest], en base 32 : déterministe, donc vérifiable par quiconque a le document. */
    fun fromDigest(digest: ByteArray): String = base32(digest, LENGTH)

    /** Les [length] premiers groupes de 5 bits de [bytes], en base 32 de Crockford. */
    internal fun base32(bytes: ByteArray, length: Int): String {
        require(bytes.size * 8 >= length * 5) { "too few bytes for a $length-character code" }
        val sb = StringBuilder(length)
        var buffer = 0
        var bits = 0
        var i = 0
        while (sb.length < length) {
            if (bits < 5) {
                buffer = (buffer shl 8) or (bytes[i++].toInt() and 0xFF)
                bits += 8
            }
            bits -= 5
            sb.append(ALPHABET[(buffer shr bits) and 0x1F])
        }
        return sb.toString()
    }
}

/**
 * Clé d'accès à la page d'un sceau : 16 caractères en base 32 de Crockford (80 bits), tirés au hasard par l'appli à
 * chaque signature, et placés avec l'identifiant dans le QR et sur le cachet.
 *
 * Pourquoi (exigence de l'éditeur, 2026-10-11) : l'identifiant seul (60 bits) rend une page *difficile* à deviner ;
 * avec la clé, une page devinée est *illisible*. Le serveur chiffre la page avec une clé dérivée de cette clé d'accès
 * et ne la garde jamais : sans le QR (ou le cachet) complet, ni un visiteur chanceux, ni quelqu'un qui volerait le
 * serveur entier (base et clé maîtresse) ne lit la page. 60 + 80 = 140 bits à deviner : hors de portée de tout calcul.
 *
 * Ce n'est pas une clé privée : c'est un secret partagé à dessein avec ceux qui ont le document (comme un lien
 * « toute personne disposant du lien »). La signature, elle, repose sur la clé privée de la carte, qui ne sort jamais.
 */
object AccessKey {
    const val LENGTH = 16

    /** Octets aléatoires à fournir à [fromRandom] : 10 octets = 80 bits, tous utilisés (16 × 5). */
    const val RANDOM_BYTES = 10

    private val FORM = Regex("^[0-9A-HJKMNP-TV-Z]{$LENGTH}$")

    /** Clé tirée de [random], que l'appelant prend dans un générateur cryptographique (core n'a pas d'aléa). */
    fun fromRandom(random: ByteArray): String = SealId.base32(random, LENGTH)

    fun isValid(key: String): Boolean = FORM.matches(key)

    /** Lisible et recopiable sur le cachet : quatre groupes de quatre (« ABCD EFGH JKMN PQRS »). */
    fun grouped(key: String): String = key.chunked(4).joinToString(" ")
}

/**
 * Référence complète d'un sceau, celle du QR et de l'URL : `<identifiant>-<clé d'accès>`. Un humain qui la recopie
 * depuis le cachet peut y mettre des espaces, des tirets ou des minuscules, et confondre O/0 et I/L/1 : [parse] le tolère,
 * comme [SealId.normalize].
 */
object SealRef {
    fun format(sealId: String, accessKey: String): String = "$sealId-$accessKey"

    /** L'identifiant et la clé d'une référence saisie ou lue dans une URL, ou null si ce n'en est pas une. */
    fun parse(input: String): Pair<String, String>? {
        val compact = input.uppercase().filterNot { it == ' ' || it == '-' }
            .map { when (it) { 'I', 'L' -> '1'; 'O' -> '0'; else -> it } }.joinToString("")
        if (compact.length != SealId.LENGTH + AccessKey.LENGTH) return null
        val id = SealId.normalize(compact.take(SealId.LENGTH)) ?: return null
        val key = compact.drop(SealId.LENGTH).takeIf(AccessKey::isValid) ?: return null
        return id to key
    }
}

/**
 * L'URL mise dans le QR : `<base>/V/<id>`, entièrement en majuscules.
 *
 * Pourquoi en majuscules : un QR en mode *alphanumérique* (0-9, A-Z, espace et `$%*+-./:`) stocke 5,5 bits par
 * caractère au lieu de 8 en mode octet. La même URL tient alors dans une version de QR plus petite, donc des modules
 * plus gros et plus de place pour le dessin : c'est ce qui garde un QR artistique lisible. Schéma et hôte sont
 * insensibles à la casse (RFC 3986) ; le serveur de vérification doit donc router le chemin `/V/<ID>` sans tenir
 * compte de la casse.
 */
object VerificationUrl {
    private const val QR_ALPHANUMERIC = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

    /** `<BASE>/V/<identifiant>-<clé d'accès>` en majuscules : le tiret fait partie de l'alphabet alphanumérique du QR. */
    fun of(baseUrl: String, sealId: String, accessKey: String): String =
        (baseUrl.trim().trimEnd('/') + "/V/" + SealRef.format(sealId, accessKey)).uppercase()

    /** Une URL de base contenant par exemple `?`, `_` ou `#` forcerait le mode octet et un QR plus dense. */
    fun isQrAlphanumeric(url: String): Boolean = url.all { it in QR_ALPHANUMERIC }

    /**
     * HTTPS est exigé, sauf pour un hôte sur la machine locale ou le réseau privé (localhost, 127.x, 10.x,
     * 172.16-31.x, 192.168.x, *.local) : la boucle Docker locale n'a pas de certificat, et ces adresses ne sont de
     * toute façon pas joignables depuis Internet.
     */
    fun isValidBase(baseUrl: String): Boolean {
        val b = baseUrl.trim().uppercase()
        if (!isQrAlphanumeric(b)) return false
        return when {
            b.startsWith("HTTPS://") -> b.length > "HTTPS://".length
            b.startsWith("HTTP://") -> isLocalHost(b.removePrefix("HTTP://").substringBefore('/').substringBefore(':'))
            else -> false
        }
    }

    /** La base désigne-t-elle une machine locale ou un réseau privé ? Le QR imprimé n'y serait lisible que par le signataire. */
    fun isLocalBase(baseUrl: String): Boolean {
        val host = baseUrl.trim().substringAfter("://", "").substringBefore('/').substringBefore(':')
        return host.isNotEmpty() && isLocalHost(host)
    }

    /**
     * Adresse du site à imprimer sur le cachet, sans schéma (`hôte`), pour qui ne peut pas scanner le QR : il y saisit
     * la référence imprimée juste au-dessus. Null si elle dépasse [MAX_DISPLAY_CHARS] (elle ne tiendrait pas à côté du
     * QR sans devenir minuscule).
     */
    fun displayAddress(baseUrl: String): String? =
        baseUrl.trim().trimEnd('/').substringAfter("://").lowercase().takeIf { it.isNotEmpty() && it.length <= MAX_DISPLAY_CHARS }

    /** Largeur du texte du cachet à sa taille minimale lisible (~48 caractères) moins une marge de sécurité. */
    const val MAX_DISPLAY_CHARS = 40

    /** Plages privées de la RFC 1918 et bouclage 127.0.0.0/8, plus localhost et les noms mDNS en `.local`. */
    fun isLocalHost(host: String): Boolean {
        val h = host.uppercase()
        if (h == "LOCALHOST" || (h.endsWith(".LOCAL") && h.length > ".LOCAL".length)) return true
        val parts = h.split('.').map { it.toIntOrNull() ?: return false }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        return parts[0] == 127 || parts[0] == 10 || (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && parts[1] in 16..31)
    }
}
