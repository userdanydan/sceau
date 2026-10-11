package be.sceau.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions

/**
 * Où l'appli range ses données sur chaque système : le registre des sceaux émis (avec leurs codes de retrait).
 *
 * Pourquoi un dossier par système plutôt qu'un chemin fixe : chacun a sa convention, que les sauvegardes et les outils
 * de nettoyage connaissent. On suit celle de l'utilisateur courant, jamais un dossier partagé :
 *  - macOS : `~/Library/Application Support/Sceau` ;
 *  - Windows : `%APPDATA%\Sceau` (profil itinérant de l'utilisateur) ;
 *  - Linux et autres : `$XDG_DATA_HOME/sceau`, à défaut `~/.local/share/sceau` (spécification XDG Base Directory).
 */
object AppDirs {
    /** Famille de système, déduite de `os.name` (« Mac OS X », « Windows 11 », « Linux »). */
    enum class Os { MAC, WINDOWS, LINUX }

    fun os(osName: String = System.getProperty("os.name")): Os = osName.lowercase().let {
        when {
            it.contains("mac") || it.contains("darwin") -> Os.MAC
            it.contains("win") -> Os.WINDOWS
            else -> Os.LINUX
        }
    }

    /** Le dossier de données de l'appli, selon les conventions ci-dessus. Les paramètres servent aux tests. */
    fun dataDir(
        os: Os = os(),
        home: String = System.getProperty("user.home"),
        env: (String) -> String? = System::getenv,
    ): File = when (os) {
        Os.MAC -> File(home, "Library/Application Support/Sceau")
        Os.WINDOWS -> File(env("APPDATA")?.takeIf { it.isNotBlank() } ?: "$home\\AppData\\Roaming", "Sceau")
        Os.LINUX -> File(env("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "sceau")
    }

    /**
     * Restreint un fichier à son seul propriétaire (rw-------) là où le système le permet (macOS, Linux). Le registre
     * contient les codes de retrait : un autre compte de la même machine ne doit pas pouvoir retirer vos sceaux.
     * Sous Windows, le profil de l'utilisateur est déjà fermé aux autres comptes par ses droits d'accès (ACL).
     */
    fun ownerOnly(file: File) {
        runCatching { Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------")) }
    }
}
