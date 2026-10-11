package be.sceau.desktop

import be.sceau.stamp.TestPdfs
import be.sceau.core.Mention
import be.sceau.core.ReservationType
import be.sceau.core.i18n.K
import be.sceau.signing.DemoKey
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Enchaînement des écrans par [SealController], avec réglages, registre et publication en mémoire. */
class SealControllerTest {
    private class MemorySettings : Settings {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    private val dir: File = Files.createTempDirectory("sceau").toFile()
    private val settings = MemorySettings().apply { put("language", "fr") }

    /** Publication simulée : enregistre les appels au lieu de toucher le réseau. */
    private class FakePublisher : SealPublisher() {
        val published = mutableListOf<String>()
        val withdrawn = mutableListOf<Pair<String, String>>()
        var publishOutcome = Outcome.OK
        override fun publish(baseUrl: String, seal: be.sceau.core.PublishedSeal, retentionMonths: Int, withdrawalCode: String, accessKey: String) =
            publishOutcome.also { if (it == Outcome.OK) published += seal.sealId }
        override fun withdraw(baseUrl: String, sealId: String, withdrawalCode: String) = Outcome.OK.also { withdrawn += sealId to withdrawalCode }
    }
    private val publisher = FakePublisher()
    private val code = "0123456789ABCDEFGHJKMNPQRS"

    private fun TestScope.controller() = SealController(
        scope = this, settings = settings, workflow = SealWorkflow(SealRegistry(File(dir, "seals.json"))),
        io = StandardTestDispatcher(testScheduler), demoKey = DemoKey(), publisher = publisher, newWithdrawalCode = { code },
    ).apply { keyChoice = KeyChoice.DEMO }

    private fun pdfFile(pages: Int = 3) = File(dir, "contrat.pdf").apply { writeBytes(TestPdfs.contract(pages)) }

    @Test
    fun `un document ouvert montre sa dernière page avec le tampon en bas à droite`() = runTest {
        val c = controller()
        c.openDocument(pdfFile(3))
        assertEquals(2, c.pageIndex)
        assertEquals(2, c.stampRect!!.pageIndex)
        assertNull(c.blockingReason())
    }

    @Test
    fun `cliquer sur une autre page y déplace le tampon`() = runTest {
        val c = controller()
        c.openDocument(pdfFile(3))
        c.showPage(0)
        c.placeStamp(10f, 10f, 595f, 842f)
        assertEquals(0, c.stampRect!!.pageIndex)
        assertEquals(c.pages[0].heightPt - 80f, c.stampRect!!.yPt) // borné en haut de la page (A4 = 841,89 pt)
    }

    @Test
    fun `la signature est bloquée tant que la déclaration et l'adresse de vérification ne sont pas valides`() = runTest {
        val c = controller()
        assertEquals(c.tr(K.PREVIEW_EMPTY), c.blockingReason())
        c.openDocument(pdfFile())
        c.selectMention(Mention.AGREED_WITH_RESERVATIONS)
        assertEquals(c.tr(K.PROBLEM_RESERVATIONS_REQUIRED), c.blockingReason())
        c.reservationType = ReservationType.SUSPENSIVE_CONDITION
        c.reservations = "Obtention du crédit"
        c.updateVerificationBase("http://pas-https.be")
        assertEquals(c.tr(K.PROBLEM_INVALID_BASE_URL), c.blockingReason())
    }

    @Test
    fun `signer enregistre le PDF signé là où l'utilisateur l'a choisi et le vérifie`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        val target = File(dir, "contrat-signé.pdf")
        var suggested: String? = null
        c.sign { name -> suggested = name; target }
        advanceUntilIdle()
        assertNull(c.error)
        assertEquals("contrat-signé.pdf", suggested)
        assertTrue(target.length() > 0)
        assertTrue(c.checks!!.single().intact)
        assertNotNull(c.lastResult)
    }

    @Test
    fun `passer à un accusé de réception retire un type de réserve qu'il ne peut pas porter`() = runTest {
        val c = controller()
        c.selectMention(Mention.AGREED_WITH_RESERVATIONS)
        c.reservationType = ReservationType.CLAUSE_REFUSAL
        c.selectMention(Mention.RECEIVED)
        assertNull(c.reservationType)
        c.reservationType = ReservationType.RIGHTS
        c.selectMention(Mention.AGREED_WITH_RESERVATIONS)
        assertEquals(ReservationType.RIGHTS, c.reservationType)
    }

    @Test
    fun `publier sans compte garde le code de retrait au registre, qui sert au retrait puis est effacé`() = runTest {
        val c = controller()
        c.enablePublishing(true)
        c.acceptTerms(true)
        c.openDocument(pdfFile())
        c.sign { File(dir, "out.pdf") }
        advanceUntilIdle()
        val id = c.lastResult!!.record.sealId
        assertEquals(listOf(id), publisher.published)
        assertTrue(c.workflowRecordPublished())
        assertEquals(code, SealRegistry(File(dir, "seals.json")).find(id)?.withdrawalCode)
        c.withdrawLast()
        advanceUntilIdle()
        assertEquals(listOf(id to code), publisher.withdrawn)
        assertEquals(false, c.workflowRecordPublished())
        assertNull(SealRegistry(File(dir, "seals.json")).find(id)?.withdrawalCode, "un code qui ne sert plus n'est pas gardé")
    }

    @Test
    fun `si le serveur refuse la publication, le document reste signé et aucun code n'est gardé`() = runTest {
        publisher.publishOutcome = SealPublisher.Outcome.REJECTED
        val c = controller()
        c.enablePublishing(true)
        c.acceptTerms(true)
        c.openDocument(pdfFile())
        c.sign { File(dir, "out.pdf") }
        advanceUntilIdle()
        assertEquals(c.tr(K.PUBLISH_FAILED_REJECTED), c.publishMessage)
        assertNotNull(c.lastResult)
        assertNull(SealRegistry(File(dir, "seals.json")).find(c.lastResult!!.record.sealId)?.withdrawalCode)
    }

    @Test
    fun `sans accord aux conditions d'utilisation en vigueur, le document est signé mais rien n'est publié`() = runTest {
        val c = controller()
        c.enablePublishing(true)
        c.openDocument(pdfFile())
        c.sign { File(dir, "out.pdf") }
        advanceUntilIdle()
        assertEquals(c.tr(K.PUBLISH_TERMS_REQUIRED), c.publishMessage)
        assertTrue(publisher.published.isEmpty())
        assertNotNull(c.lastResult)
    }

    @Test
    fun `l'accord porte sur une version des conditions, une version plus ancienne est redemandée`() = runTest {
        settings.put("termsAccepted", "2020-01-01")
        assertEquals(false, controller().termsAccepted)
        controller().acceptTerms(true)
        assertTrue(controller().termsAccepted, "mémorisé d'une session à l'autre")
    }

    @Test
    fun `sans code de retrait sur cet ordinateur, le retrait renvoie vers le contact du site`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        c.sign { File(dir, "out.pdf") }
        advanceUntilIdle()
        c.withdrawLast()
        advanceUntilIdle()
        assertEquals(c.tr(K.WITHDRAW_NO_CODE, be.sceau.core.Product.CONTACT_EMAIL), c.publishMessage)
        assertTrue(publisher.withdrawn.isEmpty())
    }

    @Test
    fun `la taille choisie au curseur est mémorisée et s'applique au prochain document`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        val center = c.stampRect!!.let { it.xPt + it.widthPt / 2 }
        c.resizeStamp(1.5f)
        assertEquals(300f, c.stampRect!!.widthPt)
        assertEquals(center, c.stampRect!!.let { it.xPt + it.widthPt / 2 }, 60f) // centre gardé, au bord près
        assertEquals("1.5", settings.map["stampScale"])
        val next = controller()
        next.openDocument(pdfFile())
        assertEquals(300f, next.stampRect!!.widthPt)
    }

    @Test
    fun `tirer le coin du cadre change la taille et synchronise le curseur`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        c.placeStamp(200f, 300f, 595f, 842f)
        val r = c.stampRect!!
        val top = c.pages[c.pageIndex].heightPt - r.yPt - r.heightPt
        c.dragStampCorner(r.xPt + 400f, top + 160f, c.pages[c.pageIndex].widthPt, c.pages[c.pageIndex].heightPt)
        assertEquals(2.0f, c.stampScale, 0.001f)
        assertEquals(r.xPt, c.stampRect!!.xPt)
    }

    @Test
    fun `le choix de langue est mémorisé et change la formulation signée`() = runTest {
        val c = controller()
        c.setLanguage("nl")
        assertEquals("nl", settings.map["language"])
        assertEquals("Voor akkoord", c.intent.mentionText(c.tr))
    }

    @Test
    fun `un fichier illisible est signalé sans planter`() = runTest {
        val c = controller()
        c.openDocument(File(dir, "faux.pdf").apply { writeText("pas un pdf") })
        assertEquals(c.tr(K.ERROR_UNREADABLE_PDF, "faux.pdf"), c.error)
        assertNull(c.pdf)
    }

    @Test
    fun `annuler le choix de l'emplacement ne signe rien, n'enregistre rien, ne publie rien`() = runTest {
        val c = controller()
        c.enablePublishing(true)
        c.openDocument(pdfFile())
        c.sign { null }
        advanceUntilIdle()
        assertNull(c.lastResult, "pas de « Document signé »")
        assertNull(c.signedFile)
        assertNull(c.checks)
        assertNull(c.error)
        assertTrue(publisher.published.isEmpty(), "rien n'est publié")
        assertTrue(File(dir, "seals.json").let { !it.exists() || SealRegistry(it).all().isEmpty() }, "rien n'est au registre")
    }

    @Test
    fun `la première signature avec la carte eID montre d'abord l'avertissement sur le certificat embarqué`() = runTest {
        val c = controller().apply { keyChoice = KeyChoice.EID }
        c.openDocument(pdfFile())
        var asked = false
        c.sign { asked = true; null }
        assertTrue(c.eidNoticePending)
        assertEquals(false, asked, "l'emplacement n'est pas demandé avant que l'avertissement soit lu")
        c.dismissEidNotice()
        assertEquals(false, c.eidNoticePending)
        assertNull(settings.map["eidNoticeSeen"], "annuler n'efface pas l'avertissement")
    }

    @Test
    fun `l'avertissement eID lu n'est plus répété et la signature interrompue reprend`() = runTest {
        val c = controller().apply { keyChoice = KeyChoice.EID }
        c.openDocument(pdfFile())
        var asked = false
        c.sign { asked = true; null }
        c.confirmEidNotice()
        assertEquals("true", settings.map["eidNoticeSeen"])
        assertTrue(asked, "la signature reprend : l'emplacement est demandé")
        c.sign { null }
        assertEquals(false, c.eidNoticePending)
    }

    @Test
    fun `la clé de démonstration n'a pas d'avertissement eID`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        c.sign { null }
        assertEquals(false, c.eidNoticePending)
    }

    @Test
    fun `par défaut le QR mène au site public, une adresse locale déclenche l'avertissement près du bouton Signer`() = runTest {
        val c = controller()
        assertEquals(be.sceau.core.Product.SITE_URL, c.verificationBase)
        assertEquals(false, c.localBaseWarning)
        c.updateVerificationBase("http://localhost:8080")
        assertTrue(c.localBaseWarning)
    }

    @Test
    fun `les flèches déplacent le cachet d'un pas fin, Maj d'un grand pas, sans sortir de la page`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        val start = c.stampRect!!
        c.moveStamp(-1, 1, large = false)
        assertEquals(start.xPt - 5f, c.stampRect!!.xPt)
        assertEquals(start.yPt + 5f, c.stampRect!!.yPt)
        c.moveStamp(-1, 0, large = true)
        assertEquals(start.xPt - 41f, c.stampRect!!.xPt)
        repeat(100) { c.moveStamp(1, -1, large = true) }
        assertEquals(c.pages[2].widthPt - 200f, c.stampRect!!.xPt, 0.01f)
        assertEquals(0f, c.stampRect!!.yPt)
    }

    @Test
    fun `les positions prédéfinies placent le cachet sur la page affichée`() = runTest {
        val c = controller()
        c.openDocument(pdfFile())
        c.showPage(0)
        c.placeAt(be.sceau.core.StampPosition.TOP_LEFT)
        assertEquals(0, c.stampRect!!.pageIndex)
        assertEquals(36f, c.stampRect!!.xPt)
    }

    @Test
    fun `la page et le cachet sont décrits en texte pour le lecteur d'écran`() = runTest {
        val c = controller()
        c.openDocument(pdfFile(3))
        assertEquals("Page 3 sur 3", c.pageDescription())
        assertEquals("Cachet, page 3, en bas à droite, taille 100 %", c.stampDescription())
        c.placeAt(be.sceau.core.StampPosition.TOP_LEFT)
        c.resizeStamp(1.2f)
        assertEquals("Cachet, page 3, en haut à gauche, taille 120 %", c.stampDescription())
    }

    @Test
    fun `la vérification d'un PDF signé ne reconnaît jamais le certificat, seule l'intégrité est contrôlée`() = runTest {
        val c = controller()
        c.openDocument(pdfFile(1))
        c.sign { name -> File(dir, name) }
        advanceUntilIdle()
        val check = assertNotNull(c.checks).single()
        assertTrue(check.intact)
        assertFalse(check.trusted, "un certificat de démonstration n'est jamais présenté comme reconnu")
    }
}
