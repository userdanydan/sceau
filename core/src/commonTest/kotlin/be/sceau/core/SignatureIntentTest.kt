package be.sceau.core

import be.sceau.core.ReservationType.CLAUSE_REFUSAL
import be.sceau.core.ReservationType.RIGHTS
import be.sceau.core.ReservationType.SUSPENSIVE_CONDITION
import be.sceau.core.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Cohérence mention / réserve et textes signés (voir l'en-tête de [Mention]). */
class SignatureIntentTest {
    private val fr = Tr("fr")
    private fun problems(m: Mention, type: ReservationType? = null, text: String = "", custom: String = "") =
        SignatureIntent(m, custom, text, type).problems()

    @Test
    fun `un accord sous réserve exige de choisir le type de réserve`() {
        assertEquals(listOf(IntentProblem.RESERVATIONS_REQUIRED), problems(Mention.AGREED_WITH_RESERVATIONS))
        assertTrue(problems(Mention.AGREED_WITH_RESERVATIONS, SUSPENSIVE_CONDITION, "Obtention du crédit").isEmpty())
    }

    @Test
    fun `un texte de réserve sans type est refusé, son effet juridique serait inconnu`() {
        assertEquals(listOf(IntentProblem.RESERVATION_TYPE_REQUIRED), problems(Mention.AGREED_WITH_RESERVATIONS, text = "sauf article 3"))
    }

    @Test
    fun `une condition ou un refus de clause doit dire sur quoi il porte`() {
        assertEquals(listOf(IntentProblem.RESERVATION_TEXT_REQUIRED), problems(Mention.AGREED_WITH_RESERVATIONS, SUSPENSIVE_CONDITION, " "))
        assertEquals(listOf(IntentProblem.RESERVATION_TEXT_REQUIRED), problems(Mention.AGREED_WITH_RESERVATIONS, CLAUSE_REFUSAL))
    }

    @Test
    fun `une réserve de droits peut se réduire à la formule consacrée`() {
        val intent = SignatureIntent(Mention.RECEIVED, reservationType = RIGHTS)
        assertTrue(intent.problems().isEmpty())
        assertEquals("Pour réception : Réserve de droits : sous réserve de tous droits", intent.reasonText(fr))
    }

    @Test
    fun `un accusé de réception n'admet qu'une réserve de droits, ni condition ni contre-offre`() {
        assertTrue(problems(Mention.RECEIVED, RIGHTS, "Colis abîmé").isEmpty())
        assertEquals(listOf(IntentProblem.RESERVATION_TYPE_NOT_ALLOWED), problems(Mention.RECEIVED, SUSPENSIVE_CONDITION, "x"))
        assertEquals(listOf(IntentProblem.RESERVATION_TYPE_NOT_ALLOWED), problems(Mention.RECEIVED, CLAUSE_REFUSAL, "x"))
    }

    @Test
    fun `un accord simple ne peut pas porter de réserves, il se contredirait`() {
        assertEquals(listOf(IntentProblem.RESERVATIONS_NOT_ALLOWED), problems(Mention.AGREED, RIGHTS))
        assertEquals(listOf(IntentProblem.RESERVATIONS_NOT_ALLOWED), problems(Mention.READ_AND_APPROVED, text = "x"))
    }

    @Test
    fun `une mention libre doit être écrite et tenir sur une ligne du tampon`() {
        assertEquals(listOf(IntentProblem.CUSTOM_TEXT_REQUIRED), problems(Mention.CUSTOM))
        assertEquals(listOf(IntentProblem.CUSTOM_TEXT_TOO_LONG), problems(Mention.CUSTOM, custom = "x".repeat(61)))
        assertTrue(problems(Mention.CUSTOM, CLAUSE_REFUSAL, "Article 5 refusé", "x".repeat(60)).isEmpty())
    }

    @Test
    fun `des réserves au-delà de la limite de l'annexe sont refusées`() {
        assertEquals(
            listOf(IntentProblem.RESERVATIONS_TOO_LONG),
            problems(Mention.AGREED_WITH_RESERVATIONS, CLAUSE_REFUSAL, "x".repeat(SignatureIntent.MAX_RESERVATIONS + 1)),
        )
    }

    @Test
    fun `la raison de la signature porte le type et le texte complet de la réserve`() {
        val intent = SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = " Obtention du crédit ", reservationType = SUSPENSIVE_CONDITION)
        assertEquals("Pour accord sous réserve : Condition suspensive : Obtention du crédit", intent.reasonText(fr))
        assertEquals("Pour accord", SignatureIntent(Mention.AGREED).reasonText(fr))
    }

    @Test
    fun `la mention est écrite dans la langue de signature`() {
        assertEquals("Voor akkoord onder voorbehoud", SignatureIntent(Mention.AGREED_WITH_RESERVATIONS).mentionText(Tr("nl")))
        assertEquals("Bon pour pouvoir", SignatureIntent(Mention.CUSTOM, customText = " Bon pour pouvoir ").mentionText(fr))
    }
}
