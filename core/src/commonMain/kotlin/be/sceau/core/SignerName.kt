package be.sceau.core

/**
 * Nom du signataire tel qu'écrit sur le tampon, tiré du sujet du certificat de signature.
 *
 * Les certificats de signature de l'eID belge portent GIVENNAME, SURNAME et un CN comme « Jean Dupont (Signature) ».
 * Ils portent aussi SERIALNUMBER = le numéro de registre national : il n'est volontairement jamais une entrée ici,
 * pour qu'il ne puisse pas finir imprimé sur un tampon.
 */
object SignerName {
    /** Suffixes que le middleware eID ajoute au CN pour distinguer les deux clés de la carte. */
    private val KEY_ROLE_SUFFIX = Regex("""\s*\((Signature|Authentication)\)\s*$""", RegexOption.IGNORE_CASE)

    /** Prénom + nom quand le certificat les donne ; sinon le CN sans son suffixe de rôle ; sinon une chaîne vide. */
    fun display(givenName: String?, surname: String?, commonName: String?): String {
        val fromParts = listOfNotNull(givenName?.trim(), surname?.trim()).filter { it.isNotEmpty() }
        if (fromParts.isNotEmpty()) return fromParts.joinToString(" ")
        return commonName?.replace(KEY_ROLE_SUFFIX, "")?.trim().orEmpty()
    }
}
