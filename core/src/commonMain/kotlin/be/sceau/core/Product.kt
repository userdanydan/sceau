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

    /**
     * Éditeur du logiciel et responsable du traitement du site : à changer ICI SEULEMENT. Nom complet exigé par le
     * RGPD (art. 13.1.a) et pour les mentions légales (docs/qualification-reglementaire.md).
     */
    const val CONTACT_NAME = "Daniel Dan"

    /** Adresse pour toute question, signalement de sécurité, d'accessibilité ou de données : à changer ICI SEULEMENT. */
    const val CONTACT_EMAIL = "helloihaveaquestion@laposte.net"

    /**
     * Le site de vérification public : adresse par défaut des QR imprimés par l'appli, et page de téléchargement.
     * Elle est gravée dans chaque cachet émis : la changer ne change pas les cachets déjà imprimés (d'où l'intérêt, à
     * terme, d'un domaine qui appartienne au responsable, voir docs/revues/2026-10-11.md).
     */
    const val SITE_URL = "https://sceau-dan.duckdns.org"

    /**
     * Licence du logiciel : gratuit, propriétaire (tous droits réservés), décision de l'éditeur du 2026-10-11 qui
     * remplace l'EUPL-1.2. Identifiant SPDX « LicenseRef » : une licence propre, dont le texte est le fichier `LICENSE`
     * et la page /conditions. Les composants libres embarqués gardent leur licence (THIRD-PARTY-NOTICES.md).
     */
    const val LICENSE_SPDX = "LicenseRef-Sceau-Freeware"

    /** Date de la version en vigueur des conditions d'utilisation (page /conditions, et acceptation dans l'appli). */
    const val TERMS_DATE = "2026-10-11"
}

/**
 * Dernier contrôle de conformité réellement effectué, repris de `docs/conformite.md` (source unique de la mention,
 * skill « mention-conformite »). À ne modifier qu'après un passage réel des agents de contrôle : jamais pour
 * « rafraîchir » une date. Les compteurs sont ceux des tableaux « Constats ouverts » de `docs/rgpd.md`.
 *
 * C'est un contrôle automatisé par IA : ni une certification, ni un audit, ni un test d'intrusion.
 */
object Conformity {
    /**
     * Date et modèles des derniers passages réels des sous-agents, le 2026-10-11 : `rgpd` sur Sonnet 5.5 (1.1.0 et 1.2.0),
     * `securite` sur Opus 5.5 (1.1.0, conception cryptographique) puis Sonnet 5.5 (1.2.0).
     */
    const val CHECK_DATE = "2026-10-11"
    const val MODEL = "Claude Sonnet 5.5 (claude-sonnet-5-5) · Claude Opus 5.5 (claude-opus-5-5)"

    /** Constats RGPD encore ouverts (docs/rgpd.md) : élevé, moyen (« important »), mineur. */
    const val RGPD_OPEN_HIGH = 0
    const val RGPD_OPEN_MEDIUM = 4
    const val RGPD_OPEN_MINOR = 9

    /** Constats de sécurité (OWASP) encore ouverts (docs/securite.md) : critique, élevé, moyen, mineur. */
    const val SECURITY_OPEN_CRITICAL = 0
    const val SECURITY_OPEN_HIGH = 1
    const val SECURITY_OPEN_MEDIUM = 8
    const val SECURITY_OPEN_MINOR = 8
}


/**
 * Ce qu'on a le droit de dire de la date d'un horodatage : « certifiée par … » seulement si la vérification l'établit
 * (jeton signé par une autorité épinglée, voir `TimestampTrust` dans signing) ; sinon « déclarée par … (non vérifiée) ».
 * Un seul endroit décide, pour l'appli comme pour le site : un jeton fabriqué au nom de BOSA ne doit jamais s'afficher
 * comme certifié.
 */
object TimestampDisplay {
    fun messageKey(certified: Boolean): String =
        if (certified) be.sceau.core.i18n.K.VERIFY_TIMESTAMP else be.sceau.core.i18n.K.VERIFY_TIMESTAMP_UNVERIFIED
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
