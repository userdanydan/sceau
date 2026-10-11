// Build racine : déclare les plugins une seule fois (versions dans gradle/libs.versions.toml) sans les appliquer,
// chaque module (core, signing, desktopApp, server) applique ceux dont il a besoin. Évite que Gradle charge
// deux versions d'un même plugin dans des chargeurs de classes différents.
plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinSpring) apply false
    alias(libs.plugins.springBoot) apply false
}

// --- Pipeline de mise en production, entièrement local : tests, image Docker, envoi vers la VM Oracle -------------

/**
 * Tout ce qui doit être vrai avant de livrer : tests unitaires et d'intégration des 4 modules (Testcontainers :
 * Docker requis), barres de couverture (80 % lignes, jamais baissées) et construction du jar serveur.
 * À lancer avant tout commit important ; `deployProduction` le lance de toute façon avant d'envoyer quoi que ce soit.
 */
tasks.register("ciCheck") {
    group = "verification"
    description = "Tests, couverture et build serveur : condition pour mettre en production."
    dependsOn(
        ":core:jvmTest", ":signing:test", ":stamp:test", ":desktopApp:jvmTest", ":server:test",
        ":core:koverVerify", ":signing:koverVerify", ":stamp:koverVerify", ":desktopApp:koverVerify", ":server:koverVerify",
        ":server:bootJar",
    )
}

/**
 * Met en production le site de vérification sur la VM Oracle (deploy/oracle/deploy.sh) : image Docker construite
 * sur le Mac à partir du commit courant (refus s'il reste des modifications non commitées), envoyée par SSH, puis
 * redémarrage sur la VM sans perte des données. Dépend de [ciCheck] : on ne déploie jamais un état qui n'a pas
 * passé les tests.
 *
 * Variables d'environnement : SCEAU_HOST (IP de la VM), SCEAU_DOMAIN, et facultatif SCEAU_SSH_KEY (clé privée).
 */
tasks.register<Exec>("deployProduction") {
    group = "deployment"
    description = "Déploie le site de vérification sur la VM Oracle (SCEAU_HOST, SCEAU_DOMAIN)."
    dependsOn("ciCheck")
    commandLine("sh", "deploy/oracle/deploy.sh")
}
