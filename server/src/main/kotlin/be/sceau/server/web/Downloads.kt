package be.sceau.server.web

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.io.File

/**
 * Ce que propose la page « Télécharger » : les installateurs de la dernière version et les fichiers de licence.
 *
 * Qui fait quoi :
 *  - le pipeline de publication (`.github/workflows/release.yml`) construit les installateurs sur macOS, Windows et
 *    Linux, calcule leurs empreintes SHA-256, et dépose sur la VM les fichiers et ce `manifest.json` ;
 *  - Caddy sert les fichiers eux-mêmes sous `/telechargements/` (deploy/oracle/Caddyfile) : Java ne lit jamais un
 *    installateur ;
 *  - ce serveur ne lit que le manifeste, pour afficher noms, tailles et empreintes.
 *
 * Le dépôt de code est privé : les installateurs ne peuvent pas être servis par GitHub au public, d'où la VM.
 */
@Serializable
data class DownloadManifest(val version: String, val files: List<DownloadFile>)

/**
 * Un fichier téléchargeable. [kind] dit où l'afficher : `mac`, `windows`, `linux` (installateurs), `lgpl` (texte de
 * la licence de DSS) ou `dss-source` (code source de DSS, exigé par la LGPL puisque l'appli l'embarque).
 */
@Serializable
data class DownloadFile(val kind: String, val name: String, val bytes: Long, val sha256: String)

@Component
class DownloadCatalog(@Value("\${app.downloads-dir:}") private val dir: String) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Le manifeste, ou null s'il n'y en a pas encore (aucune version publiée) ou s'il est illisible : la page dit alors
     * « bientôt disponible » plutôt que d'échouer. Relu à chaque affichage : c'est un petit fichier, et une nouvelle
     * version apparaît ainsi sans redémarrer le serveur.
     *
     * Seuls les fichiers dont le nom et l'empreinte ont une forme sûre sont gardés : le nom finit dans un lien, et
     * l'empreinte est ce que le visiteur compare avant d'ouvrir le fichier.
     */
    fun current(): DownloadManifest? {
        if (dir.isBlank()) return null
        val file = File(dir, MANIFEST)
        val manifest = runCatching { json.decodeFromString(DownloadManifest.serializer(), file.readText()) }.getOrNull() ?: return null
        if (!VERSION.matches(manifest.version)) return null
        return manifest.copy(files = manifest.files.filter { SAFE_NAME.matches(it.name) && SHA256.matches(it.sha256) && it.bytes > 0 })
    }

    companion object {
        const val MANIFEST = "manifest.json"
        /** Chemin public des fichiers, servi par Caddy. */
        const val PUBLIC_PATH = "/telechargements/"
        private val SAFE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,120}$")
        private val SHA256 = Regex("^[0-9a-f]{64}$")
        private val VERSION = Regex("^[0-9]+\\.[0-9]+\\.[0-9]+$")
    }
}
