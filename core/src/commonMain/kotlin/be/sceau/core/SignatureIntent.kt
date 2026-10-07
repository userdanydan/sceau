package be.sceau.core

import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr

/**
 * Ce que le signataire déclare en signant : une mention (« Pour accord », « Lu et approuvé »…) et éventuellement
 * une réserve.
 *
 * Contexte juridique : avec la signature qualifiée eID, la signature elle-même prouve *qui* a signé et que le
 * document n'a pas été modifié. La mention dit *à quel titre* : approbation, simple accusé de réception, ou accord
 * seulement partiel. Signer avec une réserve, c'est signer sans s'engager sur tout ; son effet dépend de son
 * [ReservationType]. Trois règles valent pour toute réserve :
 *  1. elle doit figurer dans le document *avant* la signature, sinon elle ne vaut rien : d'où la page d'annexe
 *     ajoutée avant de signer, et le refus d'annexer des réserves à un PDF déjà signé ;
 *  2. l'autre partie doit pouvoir la voir : d'où l'annexe, la ligne du tampon et la raison de la signature ;
 *  3. elle ne peut pas écarter une règle de droit impérative : l'appli ne peut que le rappeler au signataire.
 */
enum class Mention(val labelKey: String, val reservations: ReservationRule) {
    READ_AND_APPROVED(K.MENTION_READ_AND_APPROVED, ReservationRule.FORBIDDEN),
    AGREED(K.MENTION_AGREED, ReservationRule.FORBIDDEN),

    /** « Pour accord sous réserve » : donner son accord sans énoncer la réserve n'aurait pas de sens. */
    AGREED_WITH_RESERVATIONS(K.MENTION_AGREED_WITH_RESERVATIONS, ReservationRule.REQUIRED),

    /**
     * « Pour réception » : accuser réception n'est pas donner son accord, donc la seule réserve qui ait un sens est
     * la réserve de droits (« pour réception, sous réserve de tous droits »).
     */
    RECEIVED(K.MENTION_RECEIVED, ReservationRule.OPTIONAL),

    /** Formulation libre choisie par le signataire ; une réserve peut la compléter. */
    CUSTOM(K.MENTION_CUSTOM, ReservationRule.OPTIONAL),
    ;

    /** Types de réserve qui ont un sens avec cette mention. */
    val allowedReservationTypes: Set<ReservationType>
        get() = when {
            reservations == ReservationRule.FORBIDDEN -> emptySet()
            this == RECEIVED -> setOf(ReservationType.RIGHTS)
            else -> ReservationType.entries.toSet()
        }
}

/** Place d'une réserve pour une mention : interdite, facultative ou obligatoire. */
enum class ReservationRule { FORBIDDEN, OPTIONAL, REQUIRED }

/**
 * Les trois sortes de réserve et leur effet juridique (droit belge des contrats, tel que résumé par l'utilisateur).
 *
 * Périmètre : l'appli inscrit la réserve et son effet dans le document signé. La suite (l'autre partie qui accepte
 * une contre-offre, la condition qui se réalise) se passe hors de l'appli.
 */
enum class ReservationType(
    val labelKey: String,
    val effectKey: String,
    val stampKey: String,
    /** Une réserve de droits peut se réduire à la formule consacrée ; les deux autres doivent dire sur quoi elles portent. */
    val textRequired: Boolean,
) {
    /**
     * « Sous réserve de tous droits » : le signataire garde le droit de contester plus tard. Unilatérale : elle
     * n'a pas besoin de l'accord de l'autre partie.
     */
    RIGHTS(K.RESERVATION_RIGHTS, K.RESERVATION_RIGHTS_EFFECT, K.STAMP_RESERVATION_RIGHTS, textRequired = false),

    /**
     * « Sous réserve d'obtention du crédit » : le contrat existe mais ne produit ses effets que si l'événement se
     * produit. L'appli ne peut pas savoir s'il s'est produit ; elle ne fait qu'énoncer la condition.
     */
    SUSPENSIVE_CONDITION(K.RESERVATION_CONDITION, K.RESERVATION_CONDITION_EFFECT, K.STAMP_RESERVATION_CONDITION, textRequired = true),

    /**
     * Refuser une clause est une contre-offre : il n'y a pas de contrat tant que l'autre partie n'accepte pas la
     * réserve (elle le fait elle-même, par exemple en signant à nouveau ; hors de l'appli).
     */
    CLAUSE_REFUSAL(K.RESERVATION_COUNTER_OFFER, K.RESERVATION_COUNTER_OFFER_EFFECT, K.STAMP_RESERVATION_COUNTER_OFFER, textRequired = true),
}

/** Raisons pour lesquelles une signature ne peut pas avoir lieu, chacune montrée avec sa propre clé de message. */
enum class IntentProblem(val messageKey: String) {
    RESERVATIONS_REQUIRED(K.PROBLEM_RESERVATIONS_REQUIRED),
    RESERVATION_TYPE_REQUIRED(K.PROBLEM_RESERVATION_TYPE_REQUIRED),

    /** « Pour accord » + réserves se contredit : le signataire doit choisir « Pour accord sous réserve ». */
    RESERVATIONS_NOT_ALLOWED(K.PROBLEM_RESERVATIONS_NOT_ALLOWED),

    /** Par exemple une « condition » sur un simple accusé de réception. */
    RESERVATION_TYPE_NOT_ALLOWED(K.PROBLEM_RESERVATION_TYPE_NOT_ALLOWED),
    RESERVATION_TEXT_REQUIRED(K.PROBLEM_RESERVATION_TEXT_REQUIRED),
    CUSTOM_TEXT_REQUIRED(K.PROBLEM_CUSTOM_TEXT_REQUIRED),
    CUSTOM_TEXT_TOO_LONG(K.PROBLEM_CUSTOM_TEXT_TOO_LONG),
    RESERVATIONS_TOO_LONG(K.PROBLEM_RESERVATIONS_TOO_LONG),
}

/**
 * La déclaration complète que le signataire s'apprête à signer : mention, texte libre éventuel et réserve.
 * [problems] doit être vide pour que la signature soit permise.
 */
data class SignatureIntent(
    val mention: Mention,
    val customText: String = "",
    val reservations: String = "",
    val reservationType: ReservationType? = null,
) {
    /** Une réserve existe dès que son type est choisi (une réserve de droits peut n'avoir aucun texte en plus). */
    val hasReservations: Boolean get() = reservationType != null

    /**
     * Tout ce qui empêche de signer. Une seule erreur de cohérence mention/réserve est rapportée à la fois (la
     * première qui s'applique, de la plus fondamentale à la plus précise) : corriger la première change souvent
     * les suivantes. Les limites de longueur s'ajoutent indépendamment.
     */
    fun problems(): List<IntentProblem> = buildList {
        val type = reservationType
        when {
            mention.reservations == ReservationRule.FORBIDDEN && (type != null || reservations.isNotBlank()) ->
                add(IntentProblem.RESERVATIONS_NOT_ALLOWED)
            type == null && reservations.isNotBlank() -> add(IntentProblem.RESERVATION_TYPE_REQUIRED)
            type == null && mention.reservations == ReservationRule.REQUIRED -> add(IntentProblem.RESERVATIONS_REQUIRED)
            type != null && type !in mention.allowedReservationTypes -> add(IntentProblem.RESERVATION_TYPE_NOT_ALLOWED)
            type != null && type.textRequired && reservations.isBlank() -> add(IntentProblem.RESERVATION_TEXT_REQUIRED)
        }
        if (mention == Mention.CUSTOM) {
            if (customText.isBlank()) add(IntentProblem.CUSTOM_TEXT_REQUIRED)
            if (customText.trim().length > MAX_CUSTOM_TEXT) add(IntentProblem.CUSTOM_TEXT_TOO_LONG)
        }
        if (reservations.trim().length > MAX_RESERVATIONS) add(IntentProblem.RESERVATIONS_TOO_LONG)
    }

    /** La mention telle qu'elle est écrite sur le tampon et dans la signature, dans la langue de signature. */
    fun mentionText(tr: Tr): String = if (mention == Mention.CUSTOM) customText.trim() else tr(mention.labelKey)

    /**
     * La réserve telle que signée : son type, puis son texte ; pour une réserve de droits sans texte, la formule
     * consacrée (« sous réserve de tous droits ») constitue toute la réserve.
     */
    fun reservationText(tr: Tr): String {
        val type = reservationType ?: return ""
        val text = reservations.trim().ifEmpty { if (type == ReservationType.RIGHTS) tr(K.RESERVATION_RIGHTS_FORMULA) else "" }
        return tr(K.RESERVATION_WITH_TYPE, tr(type.labelKey), text)
    }

    /**
     * La « raison » de la signature PDF (/Reason), affichée par Adobe Reader et les validateurs dans le panneau des
     * signatures. Elle porte la réserve en entier, pour qu'elle reste lisible même par les outils qui ignorent la
     * page d'annexe.
     */
    fun reasonText(tr: Tr): String =
        if (hasReservations) tr(K.REASON_WITH_RESERVATIONS, mentionText(tr), reservationText(tr)) else mentionText(tr)

    companion object {
        /** La mention libre s'écrit sur une ligne du tampon : au-delà de ~60 caractères elle n'y tient plus lisiblement. */
        const val MAX_CUSTOM_TEXT = 60

        /**
         * Les réserves vont dans des pages d'annexe, donc la limite ne sert qu'à éviter de coller par erreur un
         * document entier : 10 000 caractères font environ quatre pages A4.
         */
        const val MAX_RESERVATIONS = 10_000
    }
}
