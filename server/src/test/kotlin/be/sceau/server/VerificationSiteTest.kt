package be.sceau.server

import be.sceau.core.Placement
import be.sceau.core.PublishRequest
import be.sceau.core.PublishedSeal
import be.sceau.core.ReservationType
import be.sceau.signing.DemoKey
import be.sceau.signing.PadesSigner
import be.sceau.signing.SigningCertificates
import kotlinx.serialization.json.Json
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.util.Date
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Le site de vérification de bout en bout : vraie application Spring, vrai Postgres (Testcontainers), horloge
 * pilotée pour l'expiration. Chaque test part d'une table vide.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfra::class)
class VerificationSiteTest {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var jdbc: JdbcClient
    @Autowired lateinit var clock: MutableClock
    @Autowired lateinit var service: SealService
    @Autowired lateinit var limits: be.sceau.server.web.RateLimitFilter

    private val admin = "Bearer jeton-de-test-suffisamment-long-0123456789"
    private val code = "0123456789ABCDEFGHJKMNPQRS"
    private val key = "ABCDEFGHJKMNPQRS"
    private val start = java.time.Instant.parse("2026-10-07T12:00:00Z")
    private val seal = PublishedSeal("E4X10T4QZXSV", "Jean Dupont", "Pour accord sous réserve", ReservationType.CLAUSE_REFUSAL, "2026-10-07T12:05:30Z", demo = false)

    @BeforeEach
    fun reset() {
        jdbc.sql("truncate published_seal").update()
        clock.now = start
        // L'horloge figée ne fait jamais expirer les fenêtres de limitation : on repart de compteurs vides.
        limits.reset()
    }

    private fun publish(s: PublishedSeal = seal, months: Int = 12, withdrawal: String = code) =
        mvc.perform(post("/api/seals").contentType(MediaType.APPLICATION_JSON)
            .content(Json.encodeToString(PublishRequest.serializer(), PublishRequest(s, months, withdrawal, key))))

    private fun withdraw(id: String, auth: String?) =
        mvc.perform(delete("/api/seals/$id").apply { if (auth != null) header("Authorization", auth) })

    @Test
    fun `n'importe quelle copie de l'appli publie sans compte ni jeton, mais jamais sans code de retrait`() {
        publish(withdrawal = "trop-court").andExpect(status().isBadRequest)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isNotFound)
        publish().andExpect(status().isCreated)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isOk)
    }

    @Test
    fun `une date illisible, un nom trop long ou une mention trop longue sont refusés avant d'atteindre la page publique`() {
        publish(seal.copy(signedAt = "pas une date")).andExpect(status().isBadRequest)
        publish(seal.copy(signerName = "a".repeat(201))).andExpect(status().isBadRequest)
        publish(seal.copy(mentionText = "a".repeat(501))).andExpect(status().isBadRequest)
    }

    @Test
    fun `la page du QR montre le signataire, la mention et le type de réserve, pas son texte`() {
        publish().andExpect(status().isCreated)
        mvc.perform(get("/V/E4X10T4QZXSV-$key").header("Accept-Language", "fr-BE"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Jean Dupont")))
            .andExpect(content().string(containsString("Pour accord sous réserve")))
            .andExpect(content().string(containsString("Refus de clause (contre-offre)")))
            .andExpect(content().string(containsString("conservée jusqu'au 7 octobre 2027")))
        mvc.perform(get("/v/e4x10t4qzxsv-${key.lowercase()}")).andExpect(status().isOk)
    }

    @Test
    fun `la base ne contient ni le nom du signataire ni l'identifiant du sceau en clair`() {
        publish().andExpect(status().isCreated)
        val row = jdbc.sql("select lookup, encode(ciphertext, 'escape') as c from published_seal").query { rs, _ -> rs.getString(1) + rs.getString(2) }.single()
        assertFalse("Jean" in row || "Dupont" in row || "E4X10T4QZXSV" in row)
    }

    @Test
    fun `les pages publiques ne sont ni mises en cache, ni indexées, ni scriptables`() {
        publish()
        mvc.perform(get("/V/E4X10T4QZXSV-$key"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().string("X-Robots-Tag", "noindex, nofollow"))
            .andExpect(header().string("Referrer-Policy", "no-referrer"))
            .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
    }

    @Test
    fun `un sceau publié n'est jamais écrasé, une durée invalide est refusée`() {
        publish().andExpect(status().isCreated)
        publish(seal.copy(signerName = "Usurpateur")).andExpect(status().isConflict)
        publish(seal.copy(sealId = "0123456789AB"), months = 121).andExpect(status().isBadRequest)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(content().string(not(containsString("Usurpateur"))))
    }

    @Test
    fun `seul le code de retrait du sceau le retire, et la réponse ne révèle pas s'il existait`() {
        publish()
        withdraw("E4X10T4QZXSV", null).andExpect(status().isUnauthorized)
        withdraw("E4X10T4QZXSV", code).andExpect(status().isUnauthorized) // sans le préfixe « Bearer »
        withdraw("E4X10T4QZXSV", "Bearer " + code.replace('0', '1')).andExpect(status().isForbidden)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isOk)
        withdraw("E4X10T4QZXSV", "Bearer $code").andExpect(status().isNoContent)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isNotFound)
        withdraw("ZZZZZZZZZZZZ", "Bearer $code").andExpect(status().isNoContent)
    }

    @Test
    fun `l'administrateur retire un sceau abusif sans en connaître le code`() {
        publish()
        withdraw("E4X10T4QZXSV", admin).andExpect(status().isNoContent)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isNotFound)
    }

    @Test
    fun `un sceau publié avant les codes de retrait ne se retire que par l'administrateur`() {
        publish()
        jdbc.sql("update published_seal set withdrawal_mac = null").update()
        withdraw("E4X10T4QZXSV", "Bearer $code").andExpect(status().isForbidden)
        withdraw("E4X10T4QZXSV", admin).andExpect(status().isNoContent)
    }

    @Test
    fun `à l'échéance, le sceau n'est plus montré puis la purge l'efface`() {
        publish(months = 1)
        clock.now = start.plus(Duration.ofDays(32))
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isNotFound)
        assertEquals(1, service.purge())
        assertEquals(0L, jdbc.sql("select count(*) from published_seal").query(Long::class.java).single())
    }

    @Test
    fun `un identifiant mal formé n'est même pas cherché`() {
        mvc.perform(get("/V/pas-un-id")).andExpect(status().isNotFound)
    }

    @Test
    fun `un sceau de démonstration est signalé comme sans valeur de signature qualifiée`() {
        publish(seal.copy(demo = true))
        mvc.perform(get("/V/E4X10T4QZXSV-$key").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("clé de démonstration")))
            .andExpect(content().string(containsString("aucune valeur de signature qualifiée")))
    }

    @Test
    fun `un PDF signé déposé est dit intact, mais son certificat est dit non vérifié, avec l'indication technique`() {
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "contrat.pdf", "application/pdf", signedPdf())).header("Accept-Language", "fr"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Signature intacte")))
            .andExpect(content().string(containsString("Nom inscrit dans le certificat : Démo Sceau")))
            .andExpect(content().string(containsString("Certificat : non vérifié")))
            .andExpect(content().string(containsString("non vérifié auprès d'une autorité reconnue")))
            .andExpect(content().string(containsString("INDETERMINATE")))
            .andExpect(content().string(not(containsString("modifié ou complété après la dernière signature"))))
    }

    @Test
    fun `un PDF complété après sa signature est signalé en alerte, avant le détail des signatures`() {
        val completed = signedPdf() + "\n% ajout\n".encodeToByteArray()
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "contrat.pdf", "application/pdf", completed)).header("Accept-Language", "fr"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("role=\"alert\">ATTENTION : ce PDF a été modifié ou complété après la dernière signature")))
    }

    @Test
    fun `la page d'un sceau propose de la signaler par un courriel prérempli au contact unique`() {
        publish()
        mvc.perform(get("/V/E4X10T4QZXSV-$key").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("href=\"mailto:${be.sceau.core.Product.CONTACT_EMAIL}?subject=Signalement%20du%20sceau%20E4X10T4QZXSV")))
            .andExpect(content().string(containsString("Signaler cette page")))
    }

    @Test
    fun `les conditions nomment l'éditeur, excluent la garantie sans exclure la faute intentionnelle, et décrivent le signalement`() {
        mvc.perform(get("/conditions").header("Accept-Language", "fr"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("édités par ${be.sceau.core.Product.CONTACT_NAME}")))
            .andExpect(content().string(containsString("fourni « tel quel »")))
            .andExpect(content().string(containsString("ne s'applique pas en cas de faute intentionnelle")))
            .andExpect(content().string(containsString("Signaler un abus")))
            .andExpect(content().string(containsString("Version du ${be.sceau.core.Product.TERMS_DATE}")))
    }

    @Test
    fun `la page Télécharger explique Sceau et le mode d'emploi eID, même avant la première version`() {
        mvc.perform(get("/telecharger").header("Accept-Language", "fr"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("ne sont pas encore disponibles")))
            .andExpect(content().string(containsString("Installer le logiciel eID officiel")))
            .andExpect(content().string(containsString("numéro de registre national")))
            .andExpect(content().string(containsString("LGPL 2.1")))
        mvc.perform(get("/telecharger").header("Accept-Language", "nl")).andExpect(content().string(containsString("Handleiding met uw eID-kaart")))
    }

    private fun sha256Hex(b: ByteArray) = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(b))

    private fun verifyAgainst(pdf: ByteArray, ref: String) =
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "recu.pdf", "application/pdf", pdf)).param("ref", ref).header("Accept-Language", "fr"))

    @Test
    fun `depuis la page du sceau, le PDF reçu est reconnu comme le document scellé, un autre non`() {
        val scelle = signedPdf()
        publish(seal.copy(documentSha256 = sha256Hex(scelle)))
        mvc.perform(get("/V/E4X10T4QZXSV-$key").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("href=\"/verifier?ref=E4X10T4QZXSV-$key\"")))
        mvc.perform(get("/verifier").param("ref", "E4X10T4QZXSV-$key").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("name=\"ref\" value=\"E4X10T4QZXSV-$key\"")))
        verifyAgainst(scelle, "E4X10T4QZXSV-$key").andExpect(status().isOk)
            .andExpect(content().string(containsString("Ce PDF est exactement le document scellé du sceau E4X10T4QZXSV")))
        verifyAgainst(signedPdf(), "E4X10T4QZXSV-$key")
            .andExpect(content().string(containsString("role=\"alert\">ATTENTION : ce PDF n'est pas le document scellé du sceau E4X10T4QZXSV")))
    }

    @Test
    fun `sans empreinte publiée ou sans la bonne clé, la comparaison est dite impossible, jamais réussie`() {
        publish()
        verifyAgainst(signedPdf(), "E4X10T4QZXSV-$key").andExpect(content().string(containsString("publié sans empreinte du document")))
        verifyAgainst(signedPdf(), "E4X10T4QZXSV-ABCDEFGHJKMNPQRT").andExpect(content().string(containsString("Sceau E4X10T4QZXSV introuvable")))
            .andExpect(content().string(not(containsString("exactement le document scellé"))))
    }

    @Test
    fun `chaque page porte un repère main et un pied de page avec le contact unique, le logiciel indépendant et la portée des données`() {
        listOf("/", "/verifier", "/V/ZZZZZZZZZZZZ").forEach { url ->
            mvc.perform(get(url).header("Accept-Language", "fr")).andExpect(content().string(containsString("<main>")))
                .andExpect(content().string(containsString("mailto:" + be.sceau.core.Product.CONTACT_EMAIL)))
                .andExpect(content().string(containsString("non approuvé par l'État belge ni par le SPF BOSA")))
                .andExpect(content().string(containsString("données déclarées par le signataire")))
        }
    }

    @Test
    fun `l'accueil propose un champ pour saisir l'identifiant d'un sceau, qui mène à sa page`() {
        mvc.perform(get("/").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("action=\"/V\"")))
            .andExpect(content().string(containsString("Référence du sceau")))
        mvc.perform(get("/V").param("id", "e4x1-0t4q zxsv abcd efgh jkmn pqrs")).andExpect(status().is3xxRedirection)
            .andExpect(header().string("Location", "/V/E4X10T4QZXSV-ABCDEFGHJKMNPQRS"))
        mvc.perform(get("/V").param("id", "E4X10T4QZXSV-ABCDEFGHJKMNPQRS").header("Host", "evil.example"))
            .andExpect(header().string("Location", "/V/E4X10T4QZXSV-ABCDEFGHJKMNPQRS")) // relative : jamais vers un autre domaine
        mvc.perform(get("/V").param("id", "E4X10T4QZXSV")).andExpect(status().isBadRequest) // l'identifiant seul ne suffit plus
    }

    @Test
    fun `sans la bonne clé d'accès, une page existante est indiscernable d'une page inexistante`() {
        publish()
        val absent = mvc.perform(get("/V/ZZZZZZZZZZZZ-$key").header("Accept-Language", "fr")).andReturn().response
        val wrongKey = mvc.perform(get("/V/E4X10T4QZXSV-ABCDEFGHJKMNPQRT").header("Accept-Language", "fr")).andReturn().response
        val noKey = mvc.perform(get("/V/E4X10T4QZXSV").header("Accept-Language", "fr")).andReturn().response
        listOf(absent, wrongKey, noKey).forEach { assertEquals(404, it.status) }
        assertEquals(absent.contentAsString, wrongKey.contentAsString, "même page : rien ne dit que l'identifiant existe")
        assertEquals(absent.contentAsString, noKey.contentAsString)
        mvc.perform(get("/V/E4X10T4QZXSV-$key")).andExpect(status().isOk)
    }

    @Test
    fun `la clé d'accès n'est stockée nulle part, la base seule, même avec la clé maîtresse, ne rend pas la page`() {
        publish()
        val row = jdbc.sql("select * from published_seal").query().listOfRows().single().toString()
        assertFalse(key in row && "ABCDEFGHJKMNPQRS" in row)
        assertNull(service.find("E4X10T4QZXSV", "ABCDEFGHJKMNPQRT"))
        assertNotNull(service.find("E4X10T4QZXSV", key))
    }

    @Test
    fun `un identifiant saisi invalide ramène au formulaire avec une erreur reliée au champ, sans redirection`() {
        mvc.perform(get("/V").param("id", "../../evil").header("Accept-Language", "fr"))
            .andExpect(status().isBadRequest)
            .andExpect(content().string(containsString("Erreur –")))
            .andExpect(content().string(containsString("aria-describedby=\"id-help id-error\"")))
    }

    @Test
    fun `la page d'un sceau introuvable offre un lien de retour`() {
        mvc.perform(get("/V/ZZZZZZZZZZZZ").header("Accept-Language", "fr")).andExpect(status().isNotFound)
            .andExpect(content().string(containsString("Retour à l'accueil")))
    }

    @Test
    fun `le bouton du site reste lisible en mode sombre (texte foncé sur le bleu clair)`() {
        mvc.perform(get("/style.css")).andExpect(content().string(containsString("--on-accent:#12161d")))
    }

    @Test
    fun `un fichier qui n'est pas un PDF est refusé proprement`() {
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "x.pdf", "application/pdf", "pas un pdf".toByteArray())).header("Accept-Language", "fr"))
            .andExpect(status().isUnprocessableContent)
            .andExpect(content().string(containsString("pas un PDF lisible")))
    }

    /** PDF signé avec la clé de démo via le module de signature partagé : le même code que l'appli. */
    private fun signedPdf(): ByteArray {
        val pdf = PDDocument().use { d -> d.addPage(PDPage()); ByteArrayOutputStream().also { d.save(it) }.toByteArray() }
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(100, 40, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val page = be.sceau.core.PageSize(612f, 792f)
        DemoKey().open().use { token ->
            val key = SigningCertificates.chooseSigningEntry(token.keys)
            return PadesSigner.sign(PadesSigner.Request(pdf, token, key, "Démo Sceau", "Pour accord", png, Placement.defaultFor(0, page), page, Date()))
        }
    }
}
