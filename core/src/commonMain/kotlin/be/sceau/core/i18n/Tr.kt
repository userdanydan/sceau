package be.sceau.core.i18n

/**
 * Traducteur sur les tables générées depuis i18n/messages_{lang}.properties (voir `K` et :core:generateMessages).
 *
 * La langue compte au-delà de l'interface : la mention et les lignes du tampon sont *signées* dans le document,
 * donc la langue choisie au moment de signer est celle de la déclaration juridique.
 */
class Tr(requestedLanguage: String) {

    /** Une langue non prise en charge retombe sur le français, langue de l'utilisateur et traduction de référence. */
    val language: String = if (requestedLanguage in MESSAGES) requestedLanguage else DEFAULT_LANGUAGE

    private val table = MESSAGES.getValue(language)

    /** `{0}`, `{1}`… sont remplacés par [args] dans l'ordre ; le générateur garantit que chaque langue les a tous. */
    operator fun invoke(key: String, vararg args: Any?): String {
        val pattern = table[key] ?: error("Unknown message key '$key'")
        return args.foldIndexed(pattern) { i, text, arg -> text.replace("{$i}", arg.toString()) }
    }

    companion object {
        const val DEFAULT_LANGUAGE = "fr"
        val SUPPORTED: Set<String> get() = MESSAGES.keys

        /** Accepte une étiquette de locale système comme « nl-BE » ou « fr_BE » : seule la langue compte. */
        fun forLocale(tag: String): Tr = Tr(tag.substringBefore('-').substringBefore('_').lowercase())
    }
}
