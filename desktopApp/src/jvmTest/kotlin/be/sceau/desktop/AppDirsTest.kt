package be.sceau.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals

/** Où vivent les données de l'appli : selon la convention de chaque système, dans le profil de l'utilisateur. */
class AppDirsTest {
    @Test
    fun `le système est reconnu d'après os name`() {
        assertEquals(AppDirs.Os.MAC, AppDirs.os("Mac OS X"))
        assertEquals(AppDirs.Os.WINDOWS, AppDirs.os("Windows 11"))
        assertEquals(AppDirs.Os.LINUX, AppDirs.os("Linux"))
    }

    @Test
    fun `macOS range les données dans Application Support`() {
        assertEquals(File("/Users/a/Library/Application Support/Sceau"), AppDirs.dataDir(AppDirs.Os.MAC, "/Users/a") { null })
    }

    @Test
    fun `Windows utilise APPDATA, ou le profil itinérant par défaut`() {
        assertEquals(File("D:\\Roaming", "Sceau"), AppDirs.dataDir(AppDirs.Os.WINDOWS, "C:\\Users\\a") { if (it == "APPDATA") "D:\\Roaming" else null })
        assertEquals(File("C:\\Users\\a\\AppData\\Roaming", "Sceau"), AppDirs.dataDir(AppDirs.Os.WINDOWS, "C:\\Users\\a") { null })
    }

    @Test
    fun `Linux suit XDG, ou local share par défaut`() {
        assertEquals(File("/x/data", "sceau"), AppDirs.dataDir(AppDirs.Os.LINUX, "/home/a") { if (it == "XDG_DATA_HOME") "/x/data" else null })
        assertEquals(File("/home/a/.local/share", "sceau"), AppDirs.dataDir(AppDirs.Os.LINUX, "/home/a") { "" })
    }

    @Test
    fun `le registre, qui contient les codes de retrait, n'est lisible que par son propriétaire`() {
        val file = File.createTempFile("seals", ".json").apply { deleteOnExit() }
        SealRegistry(file).add(be.sceau.core.SealRecord("E4X10T4QZXSV", "00", be.sceau.core.Mention.AGREED, null, "2026-10-11T10:00:00Z", "https://x/V/E4X10T4QZXSV"))
        if (AppDirs.os() != AppDirs.Os.WINDOWS) {
            assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file.toPath())))
        }
    }
}
