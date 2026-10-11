package be.sceau.signing

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Où l'appli cherche le logiciel eID officiel, selon le système : seulement à ses emplacements d'installation. */
class EidMiddlewareTest {
    @Test
    fun `sur macOS, Windows et Linux, la bibliothèque est cherchée là où l'installe le logiciel eID officiel`() {
        assertEquals("/Library/Belgium Identity Card/Pkcs11/libbeidpkcs11.dylib", EidCard.middleware("Mac OS X") { true })
        assertEquals("C:\\Windows\\System32\\beidpkcs11.dll", EidCard.middleware("Windows 11") { true })
        assertEquals("/usr/lib/x86_64-linux-gnu/libbeidpkcs11.so.0", EidCard.middleware("Linux") { true })
    }

    @Test
    fun `sous Linux, la première installation trouvée l'emporte (Debian, puis Fedora)`() {
        assertEquals("/usr/lib64/libbeidpkcs11.so.0", EidCard.middleware("Linux") { it == "/usr/lib64/libbeidpkcs11.so.0" })
    }

    @Test
    fun `sans logiciel eID installé, aucune bibliothèque n'est proposée`() {
        assertNull(EidCard.middleware("Windows 10") { false })
    }
}
