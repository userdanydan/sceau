package be.sceau.core

import be.sceau.core.i18n.Tr
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals

/** Lignes du tampon visible (voir [StampText]). */
class StampTextTest {
    @Test
    fun `le tampon dit qui a signé, à quel titre, quand, et quel sceau`() {
        val lines = StampText.lines(Tr("fr"), "Jean Dupont", SignatureIntent(Mention.AGREED), "7 oct. 2026 14:05", "E4X10T4QZXSV")
        assertEquals(
            listOf("Signé électroniquement par", "Jean Dupont", "Pour accord", "Le 7 oct. 2026 14:05", "Sceau E4X10T4QZXSV"),
            lines,
        )
    }

    @Test
    fun `le tampon montre d'un coup d'œil qu'il y a contre-offre, et renvoie à l'annexe signée`() {
        val intent = SignatureIntent(Mention.AGREED_WITH_RESERVATIONS, reservations = "Article 5 refusé", reservationType = ReservationType.CLAUSE_REFUSAL)
        val lines = StampText.lines(Tr("fr"), "Jean Dupont", intent, "7 oct. 2026", "E4X10T4QZXSV")
        assertEquals("Pour accord sous réserve", lines[2])
        assertEquals("Contre-offre : voir annexe", lines[3])
    }

    @Test
    fun `le cachet d'une clé de démonstration se termine par DÉMONSTRATION, celui d'une vraie clé n'en porte pas`() {
        val demo = StampText.lines(Tr("fr"), "Démo Sceau", SignatureIntent(Mention.AGREED), "7 oct. 2026", "E4X10T4QZXSV", demo = true)
        assertEquals("DÉMONSTRATION", demo.last())
        val real = StampText.lines(Tr("fr"), "Jean Dupont", SignatureIntent(Mention.AGREED), "7 oct. 2026", "E4X10T4QZXSV")
        assertTrue(real.none { "DÉMONSTRATION" in it })
    }

    @Test
    fun `l'adresse de vérification est imprimée en toutes lettres quand elle est fournie`() {
        val lines = StampText.lines(Tr("fr"), "Jean Dupont", SignatureIntent(Mention.AGREED), "7 oct. 2026", "E4X10T4QZXSV", verificationAddress = "sceau.be/v/e4x10t4qzxsv")
        assertEquals("Vérifier : sceau.be/v/e4x10t4qzxsv", lines.last())
    }

    @Test
    fun `un sceau créé en ligne est « déclaré » et se termine par « Identité non vérifiée »`() {
        val lines = StampText.lines(Tr("fr"), "Jean Dupont", SignatureIntent(Mention.AGREED), "8 oct. 2026", "E4X10T4QZXSV", declared = true)
        assertEquals("Sceau déclaré par", lines.first())
        assertEquals("Identité non vérifiée", lines.last())
        assertTrue(lines.none { "électroniquement" in it })
    }
}
