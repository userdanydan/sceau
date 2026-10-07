package be.sceau.desktop

import kotlin.test.Test
import kotlin.test.assertEquals

/** L'autotest de l'appli empaquetée doit d'abord passer sur le runtime complet (voir [SelfTest]). */
class SelfTestTest {
    @Test
    fun `l'autotest de l'appli empaquetée passe sur le runtime de développement`() {
        assertEquals(0, SelfTest.run())
    }
}
