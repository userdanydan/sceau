package be.sceau.core

import kotlinx.serialization.Serializable

/**
 * Ce que la page de vérification peut montrer d'un sceau, et rien de plus (minimisation des données, RGPD
 * art. 5.1.c) : les mêmes faits que le tampon montre déjà sur le document. Volontairement absents : nom du
 * document, texte de la réserve (l'autre partie l'a dans le PDF signé), certificat, numéro de registre national.
 *
 * Le serveur le stocke chiffré (voir SealVault côté serveur) ; seul qui connaît [sealId], c'est-à-dire qui a le
 * document ou son QR, peut le relire.
 */
@Serializable
data class PublishedSeal(
    val sealId: String,
    val signerName: String,
    val mentionText: String,
    /** Le type seul : dit au lecteur qu'il y a par exemple une contre-offre, sans en dévoiler le contenu. */
    val reservationType: ReservationType? = null,
    /** Instant ISO-8601, l'heure de signature inscrite dans la signature PAdES. */
    val signedAt: String,
    /** Signé avec la clé de démonstration : la page doit dire qu'il n'a aucune valeur juridique. */
    val demo: Boolean,
    /** D'où vient le sceau ; absent dans les sceaux publiés avant la création en ligne, d'où la valeur par défaut. */
    val origin: SealOrigin = SealOrigin.APP,
    /**
     * SHA-256 (hexadécimal) du PDF tel que remis au destinataire, cachet et signature compris. Le destinataire peut
     * ainsi vérifier sur le site que le fichier reçu est bien celui qui a été scellé, et pas un autre document sur
     * lequel on aurait recopié le QR (voir `PadesVerifier.compareDocument`). Une empreinte ne révèle rien du contenu ;
     * elle ne sert qu'à comparer deux fichiers. Null pour les sceaux publiés par l'appli avant la version 1.2.0.
     */
    val documentSha256: String? = null,
)

/**
 * Origine d'un sceau, et donc ce que sa page peut affirmer.
 *
 * - [APP] : signé dans l'appli bureau avec la carte eID (ou la clé de démonstration). Le PDF porte une signature
 *   PAdES que « Vérifier un PDF signé » contrôle.
 * - [WEB] : créé sur le site. Le navigateur ne peut pas signer avec la carte : le nom est seulement **déclaré** par la
 *   personne, personne ne l'a vérifié. Le cachet et la page le disent, et ce n'est pas une signature électronique au
 *   sens d'eIDAS, seulement une marque de consentement liée au fichier par son empreinte.
 */
@Serializable
enum class SealOrigin { APP, WEB }

/**
 * Demande de publication envoyée par l'appli du signataire : le sceau, la durée pendant laquelle la page peut exister,
 * et le code de retrait que l'appli vient de tirer au hasard pour ce sceau.
 *
 * Il n'y a ni compte ni jeton commun (décision du 2026-10-11) : n'importe quelle copie de l'appli peut publier. C'est
 * le [withdrawalCode] qui fait du publieur le seul à pouvoir retirer *ce* sceau ensuite. Le serveur n'en garde qu'une
 * empreinte (HMAC) : une base volée ne permet pas de retirer les sceaux des autres.
 */
@Serializable
data class PublishRequest(
    val seal: PublishedSeal,
    val retentionMonths: Int = Retention.DEFAULT_MONTHS,
    val withdrawalCode: String,
    /**
     * Clé d'accès du sceau ([AccessKey]) : le serveur s'en sert pour chiffrer la page, puis l'oublie. Elle ne fait pas
     * partie de [PublishedSeal], qui est ce qui est stocké (chiffré).
     */
    val accessKey: String,
)

/**
 * Ce que le serveur accepte de publier. La page d'un sceau est publique : ces bornes empêchent qu'elle serve à
 * afficher n'importe quoi de n'importe quelle taille, et qu'une date illisible fasse échouer son affichage.
 */
object PublicationRules {
    /** Un nom complet, même long et composé, tient en 200 caractères ; au-delà ce n'est plus un nom. */
    const val MAX_SIGNER_NAME = 200

    /** La mention du cachet est une phrase courte (« Pour accord sous réserve ») ; 500 laisse de la marge. */
    const val MAX_MENTION = 500

    /**
     * Forme du code de retrait : 26 caractères en base 32 de Crockford, soit 130 bits tirés au hasard par l'appli.
     * Impossible à deviner, même avec la limite de débit très large d'un attaquant patient.
     */
    val WITHDRAWAL_CODE = Regex("^[0-9A-HJKMNP-TV-Z]{26}$")

    /** Octets aléatoires à fournir à [withdrawalCode] : 17 octets = 136 bits, dont 130 servent (26 × 5). */
    const val WITHDRAWAL_RANDOM_BYTES = 17

    /**
     * Code de retrait tiré de [random] (que l'appelant prend dans un générateur cryptographique : core n'a pas
     * d'aléa, il reste sans API propre à une plateforme). Même alphabet que les identifiants : lisible et recopiable.
     */
    fun withdrawalCode(random: ByteArray): String = SealId.base32(random, 26)

    /** Empreinte de document : exactement un SHA-256 en hexadécimal minuscule, ou rien. */
    val DOCUMENT_SHA256 = Regex("^[0-9a-f]{64}$")

    /**
     * Vrai si le texte ne contient que des caractères visibles et des espaces simples. Refusés : caractères de contrôle
     * (retours à la ligne, tabulations…) et de mise en forme invisibles (catégorie Unicode Cf : marques de direction
     * bidi, espaces sans largeur), qui permettraient d'afficher sur une page publique un nom qui n'est pas celui qu'on
     * lit (inverser l'ordre des lettres, cacher un mot).
     */
    fun isPlainText(text: String): Boolean = text.none { it.isISOControl() || it.category == CharCategory.FORMAT }

    /** Vrai si la demande peut être publiée telle quelle (la date est contrôlée par le serveur, qui sait la lire). */
    fun isAcceptable(request: PublishRequest): Boolean {
        val s = request.seal
        return Retention.isValid(request.retentionMonths) &&
            WITHDRAWAL_CODE.matches(request.withdrawalCode) &&
            AccessKey.isValid(request.accessKey) &&
            s.signerName.isNotBlank() && s.signerName.length <= MAX_SIGNER_NAME && isPlainText(s.signerName) &&
            s.mentionText.length <= MAX_MENTION && isPlainText(s.mentionText) &&
            // Sans cette forme, ce champ libre ferait de chaque ligne un stockage de 64 Ko au choix de l'anonyme.
            (s.documentSha256 == null || DOCUMENT_SHA256.matches(s.documentSha256))
    }
}

/**
 * Durée pendant laquelle un sceau publié reste en ligne (RGPD art. 5.1.e, limitation de la conservation). Le
 * signataire choisit ; à l'échéance le serveur efface l'enregistrement de lui-même, et il peut être retiré plus
 * tôt à tout moment.
 */
object Retention {
    /** Un an : l'horizon habituel pour vérifier une lettre ou un devis signé. */
    const val DEFAULT_MONTHS = 12

    /** Dix ans : le délai de prescription général des actions contractuelles en Belgique (ancien Code civil, art. 2262bis). */
    const val MAX_MONTHS = 120

    /**
     * Durées proposées au signataire, dans l'appli comme sur le site : un mois (une démarche ponctuelle), un an, cinq
     * ans (garanties courantes) et dix ans ([MAX_MONTHS]). Le serveur accepte toute durée valide ; la liste ne fait
     * que garder des choix simples et identiques partout.
     */
    val CHOICES = listOf(1, DEFAULT_MONTHS, 60, MAX_MONTHS)

    fun isValid(months: Int): Boolean = months in 1..MAX_MONTHS
}
