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
     * Sceau créé sur le site seulement : SHA-256 (hexadécimal) du PDF tel que téléchargé, cachet compris. Le
     * destinataire peut ainsi vérifier, dans son navigateur, que le fichier reçu est bien celui qui a été cacheté.
     * Une empreinte ne révèle rien du contenu ; elle ne sert qu'à comparer deux fichiers.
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

/** Demande de publication envoyée par l'appli du signataire : le sceau et la durée pendant laquelle la page peut exister. */
@Serializable
data class PublishRequest(val seal: PublishedSeal, val retentionMonths: Int = Retention.DEFAULT_MONTHS)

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
