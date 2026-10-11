package be.sceau.server

import be.sceau.server.web.DownloadCatalog
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Ce que la page Télécharger accepte d'afficher du manifeste déposé par le pipeline. */
class DownloadCatalogTest {
    private val sha = "a".repeat(64)
    private fun catalog(manifest: String?) = DownloadCatalog(
        Files.createTempDirectory("dl").toFile().also { dir -> manifest?.let { dir.resolve("manifest.json").writeText(it) } }.path,
    )

    @Test
    fun `sans dossier ou sans manifeste, aucune version n'est proposée`() {
        assertNull(DownloadCatalog("").current())
        assertNull(catalog(null).current())
        assertNull(catalog("pas du json").current())
    }

    @Test
    fun `seuls les fichiers au nom sûr, à l'empreinte bien formée et non vides sont affichés`() {
        val m = catalog(
            """{"version":"1.0.0","files":[
              {"kind":"mac","name":"Sceau-1.0.0.dmg","bytes":100,"sha256":"$sha"},
              {"kind":"linux","name":"../etc/passwd","bytes":100,"sha256":"$sha"},
              {"kind":"windows","name":"Sceau-1.0.0.msi","bytes":100,"sha256":"pas-une-empreinte"},
              {"kind":"lgpl","name":"LGPL-2.1.txt","bytes":0,"sha256":"$sha"}]}""",
        ).current()!!
        assertEquals("1.0.0", m.version)
        assertEquals(listOf("Sceau-1.0.0.dmg"), m.files.map { it.name })
    }

    @Test
    fun `une version qui n'a pas la forme majeur, mineur, correctif est ignorée`() {
        assertNull(catalog("""{"version":"<script>","files":[]}""").current())
    }
}
