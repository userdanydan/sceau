package be.sceau.server

import be.sceau.core.Product
import be.sceau.server.web.RateLimitFilter
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/**
 * La limitation de débit dans l'application complète. MockMvc ne traverse pas la valve Tomcat qui applique
 * `X-Forwarded-For` : le test fixe donc directement l'adresse de la connexion (`remoteAddr`), ce que Tomcat ferait
 * en production après avoir lu l'en-tête d'un proxy de confiance. Les compteurs sont remis à zéro avant chaque test
 * (l'horloge figée ne ferait jamais expirer les fenêtres).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfra::class)
class RateLimitIntegrationTest {
    @Autowired lateinit var mvc: MockMvc
    @Autowired lateinit var limits: RateLimitFilter

    @BeforeEach
    fun reset() = limits.reset()

    private fun from(ip: String): (org.springframework.mock.web.MockHttpServletRequest) -> org.springframework.mock.web.MockHttpServletRequest =
        { it.remoteAddr = ip; it }

    private fun upload(ip: String) = multipart("/verifier")
        .file(MockMultipartFile("pdf", "x.pdf", "application/pdf", "pas un pdf".toByteArray()))
        .header("Accept-Language", "fr")
        .with(from(ip))

    @Test
    fun `après 10 dépôts par minute, le suivant reçoit 429 avec Retry-After et une phrase dans la langue demandée`() {
        repeat(10) { mvc.perform(upload("203.0.113.1")).andExpect(status().isUnprocessableContent) }
        mvc.perform(upload("203.0.113.1"))
            .andExpect(status().isTooManyRequests)
            .andExpect(header().string("Retry-After", "60"))
            .andExpect(content().string(containsString("Trop de requêtes")))
            .andExpect(header().string("Cache-Control", "no-store"))
        mvc.perform(multipart("/verifier").file(MockMultipartFile("pdf", "x.pdf", "application/pdf", ByteArray(1))).header("Accept-Language", "nl").with(from("203.0.113.1")))
            .andExpect(status().isTooManyRequests).andExpect(content().string(containsString("Te veel verzoeken")))
    }

    @Test
    fun `une autre adresse n'est pas touchée par la limite d'un voisin`() {
        repeat(11) { mvc.perform(upload("203.0.113.2")) }
        mvc.perform(upload("203.0.113.3")).andExpect(status().isUnprocessableContent)
    }

    @Test
    fun `les pages de sceau sont limitées à 60 par minute et par adresse`() {
        fun look(): MockHttpServletRequestBuilder = get("/V/ZZZZZZZZZZZZ").with(from("203.0.113.4"))
        repeat(60) { mvc.perform(look()).andExpect(status().isNotFound) }
        mvc.perform(look()).andExpect(status().isTooManyRequests).andExpect(header().exists("Retry-After"))
    }

    @Test
    fun `l'API de publication est limitée à 30 par minute, même sans jeton valide`() {
        fun api(): MockHttpServletRequestBuilder = get("/api/seals/ZZZZZZZZZZZZ").with(from("203.0.113.5"))
        repeat(30) { mvc.perform(api()).andExpect { assert(it.response.status != 429) } }
        mvc.perform(api()).andExpect(status().isTooManyRequests)
    }

    @Test
    fun `la sonde de santé n'est jamais limitée`() {
        repeat(100) { mvc.perform(get("/actuator/health").with(from("203.0.113.6"))).andExpect(status().isOk) }
    }

    @Test
    fun `la page de confidentialité nomme le responsable, couvre chaque traitement, et n'est pas limitée`() {
        repeat(80) {
            mvc.perform(get("/confidentialite").header("Accept-Language", "fr").with(from("203.0.113.7")))
                .andExpect(status().isOk)
        }
        mvc.perform(get("/confidentialite").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("Responsable du traitement : ${Product.CONTACT_NAME} – ${Product.CONTACT_EMAIL}")))
            .andExpect(content().string(containsString("Pages de sceau")))
            .andExpect(content().string(containsString("PDF déposés pour vérification")))
            .andExpect(content().string(containsString("Adresses IP")))
            .andExpect(content().string(containsString("Oracle Cloud Infrastructure")))
            .andExpect(content().string(containsString("Francfort")))
            .andExpect(content().string(containsString("Let's Encrypt")))
            .andExpect(content().string(containsString("Aucun cookie")))
            .andExpect(content().string(containsString("autoriteprotectiondonnees.be")))
        mvc.perform(get("/confidentialite").header("Accept-Language", "nl"))
            .andExpect(content().string(containsString("Verwerkingsverantwoordelijke")))
            .andExpect(content().string(containsString("gegevensbeschermingsautoriteit.be")))
        mvc.perform(get("/confidentialite").header("Accept-Language", "en"))
            .andExpect(content().string(containsString("Data controller")))
            .andExpect(content().string(containsString("dataprotectionauthority.be")))
    }

    @Test
    fun `la langue se choisit en haut de chaque page, avant le contenu, sans cookie, et les liens internes la gardent`() {
        val res = mvc.perform(get("/conditions").param("lang", "nl").header("Accept-Language", "fr").with(from("203.0.113.10")))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("<html lang=\"nl\"")))
            .andExpect(content().string(containsString("Gebruiksvoorwaarden")))
            .andExpect(content().string(containsString("href=\"/confidentialite?lang=nl\"")))
            .andExpect(content().string(containsString("href=\"?lang=fr\"")))
            .andExpect(content().string(org.hamcrest.Matchers.matchesPattern("(?s).*<header>\\s*<nav class=\"languages\".*</header>\\s*<main>.*")))
            .andReturn().response
        assert(res.getHeader("Set-Cookie") == null) { "aucun cookie pour retenir la langue" }
        mvc.perform(get("/").header("Accept-Language", "nl-BE")).andExpect(content().string(containsString("<html lang=\"nl\"")))
        mvc.perform(get("/")).andExpect(content().string(containsString("<html lang=\"fr\"")))
    }

    @Test
    fun `chaque page renvoie vers la confidentialité depuis son pied de page`() {
        listOf("/", "/verifier", "/V/ZZZZZZZZZZZZ", "/confidentialite").forEach { url ->
            mvc.perform(get(url).header("Accept-Language", "fr").with(from("203.0.113.8")))
                .andExpect(content().string(containsString("<a href=\"/confidentialite\">")))
        }
    }

    @Test
    fun `la page d'un sceau dit que les données sont déclarées, et le contrôle de PDF qu'il ne valide pas la signature au sens d'eIDAS`() {
        mvc.perform(get("/V/ZZZZZZZZZZZZ").header("Accept-Language", "fr").with(from("203.0.113.9")))
            .andExpect(content().string(containsString("non vérifiées par ce site")))
        mvc.perform(get("/verifier").header("Accept-Language", "fr"))
            .andExpect(content().string(containsString("intégrité du document")))
            .andExpect(content().string(containsString("pas une validation de signature qualifiée")))
    }
}
