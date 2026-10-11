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
 * Numéro de version de l'appli : défini ICI, une seule fois. Il sert aux paquets (`packageVersion`) et, par le
 * fichier généré ci-dessous, à l'écran « À propos » : les deux ne peuvent donc pas diverger. Pour publier une
 * version : changer ce numéro, committer, puis poser le tag `v<numéro>` ; le pipeline de publication refuse un tag
 * qui ne correspond pas (.github/workflows/release.yml).
 */
val appVersion = "1.2.0"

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
    from(rootProject.file("LICENSE")) { rename { "LICENSE.txt" } }
    from(rootProject.file("THIRD-PARTY-NOTICES.md"))
    from(rootProject.file("licenses/LGPL-2.1.txt"))
}

/**
 * Code source de EU DSS, tel qu'embarqué dans l'appli, en une archive : la LGPL-2.1 (section 6) oblige à le fournir
 * avec l'appli, puisque celle-ci n'est plus elle-même publiée sous licence libre. Les archives `-sources` officielles
 * de chaque module DSS présent à l'exécution sont prises sur Maven Central, à la version exacte livrée. Le pipeline de
 * publication dépose l'archive à côté des installateurs (page /telecharger).
 */
val dssSourcesZip by tasks.registering(Zip::class) {
    val runtime = configurations.named("jvmRuntimeClasspath")
    val sources = runtime.map { conf ->
        val dss = conf.resolvedConfiguration.resolvedArtifacts
            .map { it.moduleVersion.id }
            .filter { it.group == "eu.europa.ec.joinup.sd-dss" }
            .distinct()
        configurations.detachedConfiguration(
            *dss.map { dependencies.create("${it.group}:${it.name}:${it.version}:sources") }.toTypedArray(),
        ).apply { isTransitive = false }
    }
    from(sources)
    from(rootProject.file("licenses/LGPL-2.1.txt"))
    archiveFileName.set("dss-sources.zip")
    destinationDirectory.set(layout.buildDirectory.dir("legal"))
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
            // Client d'horodatage (OnlineTSPSource, HTTP) : seulement l'appli en a besoin, le serveur ne signe pas.
            implementation(libs.dss.service)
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
            // Un format par système, chacun construit sur son propre système par le pipeline de publication
            // (.github/workflows/release.yml) : jpackage ne sait pas fabriquer un .msi ailleurs que sous Windows.
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Sceau"
            packageVersion = appVersion
            description = "Signature de PDF avec la carte eID belge et cachet armorié"
            vendor = "Daniel Dan"
            copyright = "© 2026 Daniel Dan. Tous droits réservés. Logiciel gratuit, voir LICENSE."
            // Licence montrée par l'installateur (Windows) et jointe au paquet : celle du dépôt, une seule version.
            licenseFile.set(rootProject.file("LICENSE"))
            // Le runtime embarqué est réduit à ces modules. jdk.crypto.cryptoki = SunPKCS11, le pont vers le
            // middleware eID : sans lui l'appli empaquetée ne parle pas à la carte, alors que `run` fonctionne.
            // `Sceau --self-test` (SelfTest.kt) détecte un module manquant.
            modules("java.naming", "java.sql", "java.xml.crypto", "jdk.crypto.cryptoki", "jdk.crypto.ec")
            macOS {
                bundleID = "be.sceau.desktop"
                // Cachet de cire dessiné pour Sceau (desktopApp/icons/MakeIcon.java), sans emblème officiel ni logo tiers.
                iconFile.set(project.file("icons/sceau.icns"))
            }
            windows {
                iconFile.set(project.file("icons/sceau.ico"))
                // Identifiant FIXE du produit pour Windows : c'est lui qui fait qu'une nouvelle version remplace
                // l'ancienne au lieu de s'installer à côté. Ne jamais le changer.
                upgradeUuid = "6d0f3c1e-8b2a-4f5e-9c47-3a1d2b8e5f60"
                menuGroup = "Sceau"
                shortcut = true
                // Installation pour l'utilisateur courant : pas de droits administrateur à demander.
                perUserInstall = true
            }
            linux {
                iconFile.set(project.file("icons/sceau.png"))
                packageName = "sceau"
                debMaintainer = "helloihaveaquestion@laposte.net"
                menuGroup = "Office"
                appCategory = "Office"
                shortcut = true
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
