package be.sceau.core

import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import kotlin.test.Test
import kotlin.test.assertEquals

/** Langues de l'appli ; la langue de signature est celle de la déclaration juridique (voir [Tr]). */
class TrTest {
    @Test
    fun `l'appli parle les trois langues officielles belges et l'anglais, et se rabat sur le français`() {
        assertEquals(setOf("fr", "nl", "de", "en"), Tr.SUPPORTED)
        assertEquals("nl", Tr.forLocale("nl-BE").language)
        assertEquals("de", Tr.forLocale("de_BE").language)
        assertEquals("fr", Tr.forLocale("es_ES").language)
    }

    @Test
    fun `les paramètres sont remplacés dans l'ordre`() {
        assertEquals("Sceau ABC", Tr("fr")(K.STAMP_SEAL_ID, "ABC"))
        assertEquals("Agreed: x", Tr("en")(K.REASON_WITH_RESERVATIONS, "Agreed", "x"))
    }
}
