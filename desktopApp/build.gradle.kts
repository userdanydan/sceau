import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// Appli bureau macOS : ouvre un PDF, place le tampon, le signe avec la carte eID belge (PAdES) et le vérifie.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.kover)
}

/**
 * Numéro de version de l'appli : défini ICI, une seule fois. Il sert au paquet macOS (`packageVersion`) et, par le
 * fichier généré ci-dessous, à l'écran « À propos » : les deux ne peuvent donc pas diverger.
 */
val appVersion = "1.0.0"

val generatedBuildInfo = layout.buildDirectory.dir("generated/buildinfo/kotlin")
val generateBuildInfo by tasks.registering {
    val out = generatedBuildInfo
    val version = appVersion // copie locale : le script lui-même n'est pas sérialisable (cache de configuration)
    inputs.property("version", version)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile.resolve("be/sceau/desktop").apply { mkdirs() }
        dir.resolve("BuildInfo.kt").writeText(
            "// GÉNÉRÉ par :desktopApp:generateBuildInfo depuis `appVersion` (build.gradle.kts) - ne pas modifier.\n" +
                "package be.sceau.desktop\n\n/** Version de l'appli telle que construite. */\nobject BuildInfo { const val VERSION = \"$version\" }\n",
        )
    }
}

/**
 * Textes de licence livrés DANS l'appli (ressources du jar), affichés par « À propos → Licences » : la licence du
 * projet, les avis de tiers et le texte de la LGPL-2.1 (obligatoire pour EU DSS). Copiés depuis la racine du dépôt
 * pour n'avoir qu'une version de chaque texte : celle du dépôt.
 */
val bundledLegalDir = layout.buildDirectory.dir("generated/legal/resources")
val bundleLegal by tasks.registering(Copy::class) {
    into(bundledLegalDir.map { it.dir("licenses") })
    from(rootProject.file("LICENSE")) { rename { "LICENSE-EUPL-1.2.txt" } }
    from(rootProject.file("THIRD-PARTY-NOTICES.md"))
    from(rootProject.file("licenses/LGPL-2.1.txt"))
}

kotlin {
    jvmToolchain(21)
    jvm()

    sourceSets {
        jvmMain {
            kotlin.srcDir(generatedBuildInfo)
            resources.srcDir(bundledLegalDir)
        }
        jvmMain.dependencies {
            implementation(project(":core"))
            implementation(project(":signing"))
            implementation(project(":stamp"))
            implementation(compose.desktop.currentOs)
            implementation(libs.material3)
            implementation(libs.coroutines.swing)
            implementation(libs.zxing.core)
            implementation(libs.zxing.javase)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(project.dependencies.testFixtures(project(":stamp")))
            implementation(libs.coroutines.test)
        }
    }
}

tasks.matching { it.name.startsWith("compileKotlin") }.configureEach { dependsOn(generateBuildInfo) }
tasks.matching { it.name.endsWith("ProcessResources") }.configureEach { dependsOn(bundleLegal) }

compose.desktop {
    application {
        mainClass = "be.sceau.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Sceau"
            packageVersion = appVersion
            description = "Sceau personnel signé avec la carte eID belge"
            vendor = "Sceau"
            // Le runtime embarqué est réduit à ces modules. jdk.crypto.cryptoki = SunPKCS11, le pont vers le
            // middleware eID : sans lui l'appli empaquetée ne parle pas à la carte, alors que `run` fonctionne.
            // `Sceau --self-test` (SelfTest.kt) détecte un module manquant.
            modules("java.naming", "java.sql", "java.xml.crypto", "jdk.crypto.cryptoki", "jdk.crypto.ec")
            macOS {
                bundleID = "be.sceau.desktop"
                // Cachet de cire dessiné pour Sceau (desktopApp/icons/MakeIcon.java), sans emblème officiel ni logo tiers.
                iconFile.set(project.file("icons/sceau.icns"))
            }
        }
    }
}

kover {
    reports {
        filters {
            // Les écrans Compose sont visuels : couverts en lançant l'appli, pas par des tests unitaires
            // (stratégie de tests de l'utilisateur).
            excludes {
                packages("be.sceau.desktop.ui")
                annotatedBy("androidx.compose.runtime.Composable")
                classes("be.sceau.desktop.MainKt*", "be.sceau.desktop.BuildInfo")
            }
        }
        verify { rule { minBound(80) } } // ~80 % des lignes du code métier
    }
}
