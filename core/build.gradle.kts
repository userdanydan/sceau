import java.util.Properties

// Règles pures du sceau : mentions et réserves, identifiant du sceau et URL de vérification, textes du tampon,
// placement sur la page, demi-teinte du QR armorial. Aucun code de plateforme ici : les mêmes règles servent
// l'appli bureau, le serveur de vérification et tout futur client.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(21)
    // Cible JVM seule pour l'instant (appli bureau macOS). commonMain reste libre de toute API JVM pour que
    // des cibles wasmJs/android puissent s'ajouter sans déplacer de code.
    jvm()

    sourceSets {
        commonMain {
            kotlin.srcDir(layout.buildDirectory.dir("generated/i18n/commonMain/kotlin"))
            dependencies {
                api(libs.serialization.json)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

/**
 * Compile i18n/messages_{lang}.properties (racine du dépôt) en Kotlin : constantes de clés `K.*` et tables de
 * messages lues par `Tr`. Les textes ne vivent ainsi jamais dans le code, et le build échoue si une langue
 * n'a pas une clé ou un paramètre `{n}` : une traduction manquante se voit à la compilation, pas chez l'utilisateur.
 *
 * La première langue (ordre alphabétique des fichiers) sert de référence pour les clés et les paramètres.
 */
abstract class GenerateMessages : DefaultTask() {
    @get:InputFiles
    abstract val sources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val byLang = sources.files.sortedBy { it.name }.associate { file ->
            val lang = file.name.removePrefix("messages_").removeSuffix(".properties")
            val props = Properties().apply { file.reader(Charsets.UTF_8).use { load(it) } }
            lang to props.stringPropertyNames().associateWith { props.getProperty(it) }
        }
        require(byLang.isNotEmpty()) { "no i18n/messages_*.properties found" }
        val reference = byLang.values.first().keys
        val placeholder = Regex("""\{\d+}""")
        val problems = byLang.flatMap { (lang, msgs) ->
            (reference - msgs.keys).map { "$lang: missing key $it" } +
                (msgs.keys - reference).map { "$lang: unknown key $it" } +
                msgs.filterKeys { it in reference }.mapNotNull { (k, v) ->
                    val expected = placeholder.findAll(byLang.values.first().getValue(k)).map { it.value }.toSet()
                    val actual = placeholder.findAll(v).map { it.value }.toSet()
                    if (expected != actual) "$lang: $k has placeholders $actual instead of $expected" else null
                }
        }
        require(problems.isEmpty()) { "i18n errors:\n" + problems.joinToString("\n") }

        fun lit(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
            .replace("\n", "\\n") + "\""
        fun constName(key: String) = key.uppercase().replace('.', '_').replace('-', '_')

        val out = StringBuilder()
        out.appendLine("// GÉNÉRÉ depuis i18n/messages_*.properties par :core:generateMessages - ne pas modifier.")
        out.appendLine("package be.sceau.core.i18n\n")
        out.appendLine("/** Clés des messages ; les textes sont dans i18n/messages_{lang}.properties. */")
        out.appendLine("object K {")
        reference.sorted().forEach { out.appendLine("    const val ${constName(it)} = ${lit(it)}") }
        out.appendLine("}\n")
        out.appendLine("internal val MESSAGES: Map<String, Map<String, String>> = mapOf(")
        byLang.forEach { (lang, msgs) ->
            out.appendLine("    ${lit(lang)} to mapOf(")
            msgs.toSortedMap().forEach { (k, v) -> out.appendLine("        ${lit(k)} to ${lit(v)},") }
            out.appendLine("    ),")
        }
        out.appendLine(")")
        val dir = outputDir.get().asFile.resolve("be/sceau/core/i18n").apply { mkdirs() }
        dir.resolve("Messages.kt").writeText(out.toString())
    }
}

val generateMessages by tasks.registering(GenerateMessages::class) {
    sources.from(rootProject.fileTree("i18n") { include("messages_*.properties") })
    outputDir.set(layout.buildDirectory.dir("generated/i18n/commonMain/kotlin"))
}
tasks.matching { it.name.startsWith("compileKotlin") }.configureEach { dependsOn(generateMessages) }

kover {
    reports {
        // Les tables de messages générées sont des données, pas des règles.
        filters { excludes { classes("be.sceau.core.i18n.K", "be.sceau.core.i18n.MessagesKt") } }
        verify {
            // Gate de couverture des règles métier (standard de l'utilisateur : ~80 % des lignes du code métier).
            rule { minBound(80) }
        }
    }
}
