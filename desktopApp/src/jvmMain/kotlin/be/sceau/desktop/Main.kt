package be.sceau.desktop

import java.io.File
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import be.sceau.core.i18n.K
import be.sceau.desktop.ui.App

/**
 * Point d'entrée de l'appli bureau Sceau.
 *
 * Deux modes :
 *  - `--self-test` : sans fenêtre, signe et vérifie un PDF vierge avec la clé de démonstration ([SelfTest]) pour
 *    prouver que le runtime Java réduit de l'appli empaquetée contient tous les modules nécessaires ;
 *  - sinon : l'interface Compose. [SealController] tient l'état et orchestre le déroulé ([SealWorkflow]),
 *    `ui/App` ne fait que l'afficher. Le thème suit le mode clair/sombre du système.
 */
fun main(args: Array<String>) {
    if ("--self-test" in args) kotlin.system.exitProcess(SelfTest.run())
    gui()
}

private fun gui() = application {
    val scope = rememberCoroutineScope()
    val controller = remember { SealController(scope) }
    Window(
        onCloseRequest = ::exitApplication,
        title = controller.tr(K.APP_TITLE),
        state = rememberWindowState(width = 1280.dp, height = 860.dp),
    ) {
        MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
            App(controller)
        }
    }
}
