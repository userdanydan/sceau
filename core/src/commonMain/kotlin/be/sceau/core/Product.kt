package be.sceau.core

/**
 * Identité du produit, définie une seule fois pour l'appli (écran « À propos ») et le site (pied de page).
 *
 * Pourquoi ici : une mention légale ou un contact copiés à plusieurs endroits finissent par diverger ; en cas de
 * changement de responsable ou d'adresse, **on ne change que cette constante**. Le numéro de version, lui, vient du
 * build de l'appli (`BuildInfo.VERSION`, généré depuis `packageVersion` de desktopApp/build.gradle.kts).
 */
object Product {
    const val NAME = "Sceau"

    /** Responsable du logiciel et du site : à changer ICI SEULEMENT. */
    const val CONTACT_NAME = "Dan"

    /** Adresse pour toute question, signalement de sécurité, d'accessibilité ou de données : à changer ICI SEULEMENT. */
    const val CONTACT_EMAIL = "helloihaveaquestion@laposte.net"

    /** Licence du logiciel (identifiant SPDX) ; le texte officiel est dans le fichier `LICENSE` à la racine du dépôt. */
    const val LICENSE_SPDX = "EUPL-1.2"
}

/**
 * Dernier contrôle de conformité réellement effectué, repris de `docs/conformite.md` (source unique de la mention,
 * skill « mention-conformite »). À ne modifier qu'après un passage réel des agents de contrôle : jamais pour
 * « rafraîchir » une date. Les compteurs sont ceux des tableaux « Constats ouverts » de `docs/rgpd.md`.
 *
 * C'est un contrôle automatisé par IA : ni une certification, ni un audit, ni un test d'intrusion.
 */
object Conformity {
    const val CHECK_DATE = "2026-10-07"
    const val MODEL = "Claude Opus 5.5 (claude-opus-5-5)"

    /** Constats RGPD encore ouverts (docs/rgpd.md) : élevé, moyen, mineur. */
    const val RGPD_OPEN_HIGH = 0
    const val RGPD_OPEN_MEDIUM = 0
    const val RGPD_OPEN_MINOR = 1
}

/**
 * Quel texte afficher pour le certificat d'une signature (appli et site, une seule règle).
 *
 * La règle (transparence) : un nom inscrit dans un certificat que n'importe qui peut fabriquer ne doit jamais se lire
 * comme une identité garantie. Sceau vérifie l'intégrité du document hors ligne, sans rattacher le certificat à une
 * autorité reconnue : le certificat est donc annoncé « non vérifié ». Le cas « reconnu » n'existe que si DSS conclut
 * TOTAL_PASSED, ce qui suppose une chaîne de confiance que la vérification hors ligne ne fournit pas.
 */
object TrustDisplay {
    /** La clé de texte du certificat : « reconnu » seulement si [trusted], sinon « non vérifié ». */
    fun messageKey(trusted: Boolean): String =
        if (trusted) be.sceau.core.i18n.K.VERIFY_TRUSTED else be.sceau.core.i18n.K.VERIFY_UNTRUSTED
}
