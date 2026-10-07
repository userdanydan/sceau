package be.sceau.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Nom imprimé sur le tampon, tiré du certificat eID sans jamais le numéro de registre national. */
class SignerNameTest {
    @Test
    fun `le tampon montre les prénoms et le nom du certificat eID`() {
        assertEquals("Jean Marie Dupont", SignerName.display("Jean Marie", "Dupont", "Jean Dupont (Signature)"))
    }

    @Test
    fun `sans attributs de nom, le suffixe de rôle de la clé est retiré du CN`() {
        assertEquals("Jean Dupont", SignerName.display(null, null, "Jean Dupont (Signature)"))
        assertEquals("Jean Dupont", SignerName.display(" ", null, "Jean Dupont (Authentication)"))
        assertEquals("Démo Sceau", SignerName.display(null, null, "Démo Sceau"))
        assertEquals("", SignerName.display(null, null, null))
    }
}
