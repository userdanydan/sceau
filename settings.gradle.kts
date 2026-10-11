// Sceau : sceau personnel apposé sur un document et signé avec la carte eID belge.
//   core/        règles pures (mentions, identifiant du sceau, textes, mise en page) - Kotlin Multiplatform, sans code de plateforme
//   signing/     signature et vérification PAdES (DSS), clés eID / de démonstration - partagé par l'appli bureau et le serveur
//   stamp/       dessin du cachet (QR armorial + textes) et annexe PDF des réserves - partagé par l'appli et le serveur
//   desktopApp/  appli Compose Desktop : aperçu PDF, placement, déroulé de signature, interface
//   server/      site de vérification (Spring Boot) : pages des sceaux, contrôle d'un PDF ; sceaux publiés chiffrés au repos
rootProject.name = "sceau"

pluginManagement {
    repositories { gradlePluginPortal(); mavenCentral(); google() }
}
dependencyResolutionManagement {
    repositories { mavenCentral(); google() }
}

include(":core", ":signing", ":stamp", ":desktopApp", ":server")
