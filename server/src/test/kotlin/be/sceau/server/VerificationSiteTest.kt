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

    private val token = "Bearer jeton-de-test-suffisamment-long-0123456789"
    private val start = java.time.Instant.parse("2026-10-07T12:00:00Z")
    private val seal = PublishedSeal("E4X10T4QZXSV", "Jean Dupont", "Pour accord sous réserve", ReservationType.CLAUSE_REFUSAL, "2026-10-07T12:05:30Z", demo = false)

    @BeforeEach
    fun reset() {
        jdbc.sql("truncate published_seal").update()
        clock.now = start
        // L'horloge figée ne fait jamais expirer les fenêtres de limitation : on repart de compteurs vides.
        limits.reset()
    }

    private fun publish(s: PublishedSeal = seal, months: Int = 12, auth: String? = token) =
        mvc.perform(post("/api/seals").contentType(MediaType.APPLICATION_JSON)
            .content(Json.encodeToString(PublishRequest.serializer(), PublishRequest(s, months)))
            .apply { if (auth != null) header("Authorization", auth) })

    @Test
    fun `seul le détenteur du jeton peut publier`() {
        publish(auth = null).andExpect(status().isUnauthorized)
        publish(auth = "Bearer mauvais-jeton-mais-assez-long-pour-etre-teste").andExpect(status().isUnauthorized)
        mvc.perform(get("/V/E4X10T4QZXSV")).andExpect(status().isNotFound)
    }

    @Test
    fun `la page du QR montre le signataire, la mention et le type de réserve, pas son texte`() {
        publish().andExpect(status().isCreated)
        mvc.perform(get("/V/E4X10T4QZXSV").header("Accept-Language", "fr-BE"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Jean Dupont")))
            .andExpect(content().string(containsString("Pour accord sous réserve")))
            .andExpect(content().string(containsString("Refus de clause (contre-offre)")))
            .andExpect(content().string(containsString("conservée jusqu'au 7 octobre 2027")))
        mvc.perform(get("/v/e4x10t4qzxsv")).andExpect(status().isOk)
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
        mvc.perform(get("/V/E4X10T4QZXSV"))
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
        mvc.perform(get("/V/E4X10T4QZXSV")).andExpect(content().string(not(containsString("Usurpateur"))))
    }

    @Test
    fun `retiré par son signataire, le sceau disparaît, et la réponse ne révèle pas s'il existait`() {
        publish()
        mvc.perform(delete("/api/seals/E4X10T4QZXSV").header("Authorization", token)).andExpect(status().isNoContent)
        mvc.perform(get("/V/E4X10T4QZXSV")).andExpect(status().isNotFound)
        mvc.perform(delete("/api/seals/ZZZZZZZZZZZZ").header("Authorization", token)).andExpect(status().isNoContent)
        mvc.perform(delete("/api/seals/E4X10T4QZXSV")).andExpect(status().isUnauthorized)
    }

    @Test
    fun `à l'échéance, le sceau n'est plus montré puis la purge l'efface`() {
        publish(months = 1)
        clock.now = start.plus(Duration.ofDays(32))
        mvc.perform(get("/V/E4X10T4QZXSV")).andExpect(status().isNotFound)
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
        mvc.perform(get("/V/E4X10T4QZXSV").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("clé de démonstration")))
            .andExpect(content().string(containsString("aucune valeur de signature qualifiée")))
    }

    @Test
    fun `un PDF signé déposé est dit intact, mais son certificat est dit non vérifié, avec l'indication technique`() {
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "contrat.pdf", "application/pdf", signedPdf())).header("Accept-Language", "fr"))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Document intact depuis la signature")))
            .andExpect(content().string(containsString("Nom inscrit dans le certificat : Démo Sceau")))
            .andExpect(content().string(containsString("Certificat : non vérifié")))
            .andExpect(content().string(containsString("non vérifié auprès d'une autorité reconnue")))
            .andExpect(content().string(containsString("INDETERMINATE")))
            .andExpect(content().string(not(containsString("Signature intacte"))))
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
            .andExpect(content().string(containsString("Identifiant du sceau")))
        mvc.perform(get("/V").param("id", "e4x1-0t4q zxsv")).andExpect(status().is3xxRedirection)
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/V/E4X10T4QZXSV"))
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
