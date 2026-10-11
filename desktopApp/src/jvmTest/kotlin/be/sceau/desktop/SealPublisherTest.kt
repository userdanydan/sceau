package be.sceau.desktop

import be.sceau.core.PublishedSeal
import be.sceau.core.ReservationType
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Faux serveur de vérification local (JDK HttpServer) : on regarde exactement ce que l'appli envoie. */
class SealPublisherTest {
    private var status = 201
    private var lastAuth: String? = null
    private var lastBody = ""
    private var lastMethod = ""
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/api/seals") { ex ->
            lastAuth = ex.requestHeaders.getFirst("Authorization")
            lastMethod = ex.requestMethod
            lastBody = ex.requestBody.readBytes().decodeToString()
            ex.sendResponseHeaders(status, -1)
            ex.close()
        }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val seal = PublishedSeal("E4X10T4QZXSV", "Jean Dupont", "Pour accord sous réserve", ReservationType.CLAUSE_REFUSAL, "2026-10-07T12:05:30Z", demo = false)

    @AfterTest
    fun stop() = server.stop(0)

    private val code = "0123456789ABCDEFGHJKMNPQRS"

    @Test
    fun `la publication n'envoie aucun identifiant de compte, seulement ce que le cachet montre et le code de retrait`() {
        assertEquals(SealPublisher.Outcome.OK, SealPublisher().publish(base, seal, 12, code, "ABCDEFGHJKMNPQRS"))
        assertEquals(null, lastAuth, "publication ouverte : pas d'en-tête Authorization")
        assertTrue("\"signerName\":\"Jean Dupont\"" in lastBody && "\"retentionMonths\":12" in lastBody)
        assertTrue("\"withdrawalCode\":\"$code\"" in lastBody && "\"accessKey\":\"ABCDEFGHJKMNPQRS\"" in lastBody)
        assertFalse("reservations\"" in lastBody || "documentName" in lastBody, "ni texte de réserve ni nom de fichier")
    }

    @Test
    fun `les refus du serveur et son absence sont distingués`() {
        status = 403; assertEquals(SealPublisher.Outcome.FORBIDDEN, SealPublisher().withdraw(base, "E4X10T4QZXSV", code))
        status = 409; assertEquals(SealPublisher.Outcome.ALREADY_PUBLISHED, SealPublisher().publish(base, seal, 12, code, "ABCDEFGHJKMNPQRS"))
        status = 400; assertEquals(SealPublisher.Outcome.REJECTED, SealPublisher().publish(base, seal, 12, code, "ABCDEFGHJKMNPQRS"))
        assertEquals(SealPublisher.Outcome.UNREACHABLE, SealPublisher().publish("http://127.0.0.1:1", seal, 12, code, "ABCDEFGHJKMNPQRS"))
    }

    @Test
    fun `le retrait est une suppression qui présente le code de retrait du sceau`() {
        status = 204
        assertEquals(SealPublisher.Outcome.OK, SealPublisher().withdraw(base, "E4X10T4QZXSV", code))
        assertEquals("DELETE", lastMethod)
        assertEquals("Bearer $code", lastAuth)
    }

    @Test
    fun `chaque code de retrait est neuf et a la forme attendue par le serveur`() {
        val codes = List(20) { SealPublisher.newWithdrawalCode() }
        assertTrue(codes.all { be.sceau.core.PublicationRules.WITHDRAWAL_CODE.matches(it) })
        assertEquals(codes.size, codes.toSet().size)
    }
}
