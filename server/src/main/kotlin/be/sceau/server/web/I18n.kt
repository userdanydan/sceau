package be.sceau.server.web

import be.sceau.core.i18n.Tr
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.MessageSource
import org.springframework.context.MessageSourceResolvable
import org.springframework.context.NoSuchMessageException
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.LocaleResolver
import java.util.Locale

/**
 * Internationalisation du site par les mécanismes de Spring : un [MessageSource] (les textes) et un [LocaleResolver]
 * (la langue de chaque requête), que les pages et les filtres utilisent au lieu de choisir la langue eux-mêmes.
 *
 * **Une seule source de textes pour le site et l'appli** : les fichiers `i18n/messages_{langue}.properties` du dépôt,
 * compilés par `:core:generateMessages` (le build échoue si une langue n'a pas une clé ou un `{n}`). Le
 * [MessageSource] de Spring s'appuie sur ces tables plutôt que sur un `ResourceBundleMessageSource` qui relirait des
 * copies : celui-ci passe les textes par `MessageFormat`, où l'apostrophe est un caractère spécial (« l'appli {0} »
 * deviendrait « lappli {0} »), et les deux formats finiraient par diverger.
 */
@Configuration
class I18nConfig {
    @Bean
    fun messageSource(): MessageSource = SharedMessageSource()

    @Bean
    fun localeResolver(): LocaleResolver = SiteLocaleResolver()
}

/** Les textes de `i18n/` exposés comme un [MessageSource] Spring. Une langue non prise en charge retombe sur le français. */
class SharedMessageSource : MessageSource {
    // Spring peut passer une locale nulle (« pas de préférence ») : le français, langue de référence, s'applique alors.
    override fun getMessage(code: String, args: Array<out Any>?, defaultMessage: String?, locale: Locale?): String? =
        lookup(code, args, locale) ?: defaultMessage

    override fun getMessage(code: String, args: Array<out Any>?, locale: Locale?): String =
        lookup(code, args, locale) ?: throw NoSuchMessageException(code, locale ?: Locale.of(Tr.DEFAULT_LANGUAGE))

    override fun getMessage(resolvable: MessageSourceResolvable, locale: Locale?): String {
        resolvable.codes?.forEach { code -> lookup(code, resolvable.arguments, locale)?.let { return it } }
        return resolvable.defaultMessage
            ?: throw NoSuchMessageException(resolvable.codes?.lastOrNull() ?: "", locale ?: Locale.of(Tr.DEFAULT_LANGUAGE))
    }

    private fun lookup(code: String, args: Array<out Any?>?, locale: Locale?): String? =
        runCatching { Tr(locale?.language ?: Tr.DEFAULT_LANGUAGE)(code, *(args ?: emptyArray())) }.getOrNull()
}

/**
 * La langue d'une requête, sans cookie ni session (le site n'en pose aucun, voir /confidentialite) :
 *  1. le paramètre `?lang=` s'il désigne une langue proposée : c'est ce que pose le choix de langue du pied de page ;
 *  2. sinon la première langue proposée parmi celles que le navigateur annonce (`Accept-Language`, par préférence) ;
 *  3. sinon le français.
 */
class SiteLocaleResolver : LocaleResolver {
    override fun resolveLocale(request: HttpServletRequest): Locale {
        request.getParameter(PARAM)?.lowercase()?.takeIf { it in Tr.SUPPORTED }?.let { return Locale.of(it) }
        val header = request.getHeader("Accept-Language")
        if (!header.isNullOrBlank()) {
            runCatching { Locale.LanguageRange.parse(header) }.getOrNull()
                ?.map { it.range.substringBefore('-').lowercase() }
                ?.firstOrNull { it in Tr.SUPPORTED }
                ?.let { return Locale.of(it) }
        }
        return Locale.of(Tr.DEFAULT_LANGUAGE)
    }

    /** Rien à mémoriser : la langue voyage dans l'adresse (`?lang=`), jamais dans un cookie. */
    override fun setLocale(request: HttpServletRequest, response: HttpServletResponse?, locale: Locale?) =
        throw UnsupportedOperationException("la langue se choisit par ?lang=, sans cookie")

    companion object {
        const val PARAM = "lang"

        /** Vrai si la langue a été choisie explicitement : les liens internes la gardent alors (`?lang=`). */
        fun isExplicit(request: HttpServletRequest): Boolean = request.getParameter(PARAM)?.lowercase() in Tr.SUPPORTED
    }
}

/**
 * Les textes d'une page dans la langue de la requête, lus par le [MessageSource] : `t(K.CLÉ, arguments…)`.
 * [explicit] : la langue vient d'un choix (`?lang=`), que les liens internes doivent garder ([link]).
 */
class Texts(private val source: MessageSource, val locale: Locale, val explicit: Boolean) {
    val language: String get() = locale.language

    operator fun invoke(code: String, vararg args: Any?): String =
        source.getMessage(code, args.map { it ?: "" }.toTypedArray<Any>(), locale)

    /** Lien interne qui garde la langue choisie ; sans choix explicite, le navigateur décide comme avant. */
    fun link(path: String): String = if (explicit) "$path${if ('?' in path) '&' else '?'}${SiteLocaleResolver.PARAM}=$language" else path
}
