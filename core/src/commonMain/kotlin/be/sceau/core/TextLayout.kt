package be.sceau.core

/**
 * Coupure des lignes et pagination de l'annexe des réserves.
 *
 * La largeur d'une chaîne dépend de la police, que seule la plateforme connaît (PDFBox sur le bureau) ; elle est
 * passée en [measure] pour que les règles de coupure restent ici, et testables.
 */
object TextLayout {

    /**
     * Retour à la ligne glouton : les sauts de ligne du signataire sont gardés (lignes vides comprises, qui séparent
     * les paragraphes de réserves), et un mot plus large que la ligne (une URL, un IBAN) est coupé par caractères
     * plutôt que de déborder de la page.
     */
    fun wrap(text: String, maxWidth: Float, measure: (String) -> Float): List<String> =
        text.replace("\r\n", "\n").split('\n').flatMap { paragraph -> wrapParagraph(paragraph, maxWidth, measure) }

    /** Découpe en pages ; un texte vide donne quand même une page (vide), pour que l'annexe existe toujours. */
    fun <T> paginate(lines: List<T>, linesPerPage: Int): List<List<T>> {
        require(linesPerPage > 0)
        return if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(linesPerPage)
    }

    private fun wrapParagraph(paragraph: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        val words = paragraph.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words.flatMap { splitLongWord(it, maxWidth, measure) }) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (measure(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                lines += current
                current = word
            }
        }
        lines += current
        return lines
    }

    private fun splitLongWord(word: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        if (measure(word) <= maxWidth) return listOf(word)
        val parts = mutableListOf<String>()
        var part = ""
        for (c in word) {
            // Toujours au moins un caractère par morceau, même si un seul glyphe est plus large que la ligne :
            // sinon la boucle ne progresserait pas.
            if (part.isNotEmpty() && measure(part + c) > maxWidth) {
                parts += part
                part = ""
            }
            part += c
        }
        if (part.isNotEmpty()) parts += part
        return parts
    }
}
