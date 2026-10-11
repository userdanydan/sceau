package be.sceau.server

import be.sceau.core.i18n.K
import be.sceau.server.web.SharedMessageSource
import be.sceau.server.web.SiteLocaleResolver
import org.springframework.context.NoSuchMessageException
import org.springframework.mock.web.MockHttpServletRequest
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** La langue d'une page (LocaleResolver) et ses textes (MessageSource), sans cookie ni session. */
class I18nTest {
    private val resolver = SiteLocaleResolver()
    private fun request(lang: String? = null, acceptLanguage: String? = null) = MockHttpServletRequest().apply {
        lang?.let { addParameter("lang", it) }
        acceptLanguage?.let { addHeader("Accept-Language", it) }
    }

    @Test
    fun `le choix explicite par lang l'emporte sur la langue du navigateur`() {
        assertEquals("nl", resolver.resolveLocale(request(lang = "nl", acceptLanguage = "en-GB")).language)
        assertTrue(SiteLocaleResolver.isExplicit(request(lang = "NL")))
    }

    @Test
    fun `sans choix, la première langue proposée parmi les préférences du navigateur`() {
        assertEquals("en", resolver.resolveLocale(request(acceptLanguage = "es-ES,en;q=0.8,fr;q=0.5")).language)
        assertEquals("nl", resolver.resolveLocale(request(acceptLanguage = "nl-BE")).language)
    }

    @Test
    fun `une langue non proposée, un en-tête illisible ou rien du tout donnent le français`() {
        assertEquals("fr", resolver.resolveLocale(request(lang = "xx")).language)
        assertEquals("fr", resolver.resolveLocale(request(acceptLanguage = ";;;")).language)
        assertEquals("fr", resolver.resolveLocale(request()).language)
    }

    @Test
    fun `les textes du MessageSource sont ceux d'i18n, paramètres remplacés et apostrophes intactes`() {
        val source = SharedMessageSource()
        // Texte avec apostrophe ET paramètre : le cas qu'un MessageFormat standard abîmerait.
        val text = source.getMessage(K.WITHDRAW_NO_CODE, arrayOf("contact@example.be"), Locale.FRENCH)
        assertTrue(text.startsWith("Ce sceau n'a pas de code de retrait"), text)
        assertTrue("contact@example.be" in text && "{0}" !in text, text)
        assertEquals("Sceau E4X10T4QZXSV", source.getMessage(K.STAMP_SEAL_ID, arrayOf("E4X10T4QZXSV"), Locale.FRENCH))
        assertTrue(source.getMessage(K.STAMP_SEAL_ID, arrayOf("X"), Locale.of("nl")).isNotBlank())
    }

    @Test
    fun `une clé inconnue donne le texte par défaut, ou une erreur explicite`() {
        val source = SharedMessageSource()
        assertEquals("défaut", source.getMessage("cle.inconnue", null, "défaut", Locale.FRENCH))
        assertFailsWith<NoSuchMessageException> { source.getMessage("cle.inconnue", null, Locale.FRENCH) }
    }
}
