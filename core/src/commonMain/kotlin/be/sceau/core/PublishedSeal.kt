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
)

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

    fun isValid(months: Int): Boolean = months in 1..MAX_MONTHS
}
