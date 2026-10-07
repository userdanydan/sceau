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
