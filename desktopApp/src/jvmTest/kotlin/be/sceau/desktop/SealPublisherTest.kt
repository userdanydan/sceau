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

    @Test
    fun `la publication envoie le jeton et uniquement ce que le cachet montre`() {
        assertEquals(SealPublisher.Outcome.OK, SealPublisher().publish(base, "jeton", seal, 12))
        assertEquals("Bearer jeton", lastAuth)
        assertTrue("\"signerName\":\"Jean Dupont\"" in lastBody && "\"retentionMonths\":12" in lastBody)
        assertFalse("reservations\"" in lastBody || "documentName" in lastBody, "ni texte de réserve ni nom de fichier")
    }

    @Test
    fun `les refus du serveur et son absence sont distingués`() {
        status = 401; assertEquals(SealPublisher.Outcome.UNAUTHORIZED, SealPublisher().publish(base, "x", seal, 12))
        status = 409; assertEquals(SealPublisher.Outcome.ALREADY_PUBLISHED, SealPublisher().publish(base, "x", seal, 12))
        status = 400; assertEquals(SealPublisher.Outcome.REJECTED, SealPublisher().publish(base, "x", seal, 12))
        assertEquals(SealPublisher.Outcome.UNREACHABLE, SealPublisher().publish("http://127.0.0.1:1", "x", seal, 12))
    }

    @Test
    fun `le retrait est une suppression authentifiée`() {
        status = 204
        assertEquals(SealPublisher.Outcome.OK, SealPublisher().withdraw(base, "jeton", "E4X10T4QZXSV"))
        assertEquals("DELETE", lastMethod)
        assertEquals("Bearer jeton", lastAuth)
    }
}
