// Signature et vérification PAdES avec EU DSS, et les clés de signature (carte eID via PKCS#11, clé de démonstration).
// Simple bibliothèque JVM : l'appli bureau signe avec, le serveur vérifie avec, et les versions Windows/Linux
// la reprendront telle quelle (seul le chemin du middleware eID change selon l'OS).
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kover)
}

kotlin { jvmToolchain(21) }

dependencies {
    api(project(":core"))
    api(libs.dss.pades.pdfbox)
    api(libs.dss.token)
    implementation(libs.dss.validation)
    implementation(libs.dss.utils.apache)
    implementation(libs.dss.crl.parser)
    implementation(libs.dss.cms.`object`)
    implementation(libs.dss.policy.jaxb)
    implementation(libs.bouncycastle.pkix)
    testImplementation(kotlin("test"))
}

// Gate de couverture standard de l'utilisateur : ~80 % des lignes sur le code métier.
kover { reports { verify { rule { minBound(80) } } } }
