// Dessin du cachet (QR armorial + textes) et opérations PDF d'avant signature (annexe des réserves), en JVM pur.
// Partagé par l'appli bureau (qui signe le PDF) et le serveur (qui fabrique le cachet d'un sceau créé sur le site,
// sans jamais recevoir le document) : les deux produisent donc exactement le même cachet.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kover)
    `java-test-fixtures`
}

kotlin { jvmToolchain(21) }

dependencies {
    api(project(":core"))
    implementation(libs.zxing.core)
    api(libs.pdfbox)
    testImplementation(kotlin("test"))
    // Outils de test partagés avec l'appli bureau : lecture de QR « comme un téléphone », PDF de test fabriqués à la volée.
    testFixturesImplementation(libs.zxing.javase)
    testFixturesImplementation(libs.pdfbox)
}

// Gate de couverture standard de l'utilisateur : ~80 % des lignes sur le code métier.
kover { reports { verify { rule { minBound(80) } } } }
