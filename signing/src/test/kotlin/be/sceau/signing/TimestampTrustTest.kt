package be.sceau.signing

import eu.europa.esig.dss.enumerations.DigestAlgorithm
import eu.europa.esig.dss.model.TimestampBinary
import eu.europa.esig.dss.spi.x509.tsp.TSPSource
import java.security.MessageDigest
import java.util.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Quand une date d'horodatage peut être dite certifiée, et ce que l'appli accepte d'écrire dans un PDF. */
class TimestampTrustTest {
    /** Un vrai jeton de BOSA (empreinte d'un texte de test), reçu le 2026-10-11 de http://tsa.belgium.be/connect. */
    private val bosaToken = javaClass.getResourceAsStream("/bosa-token.tst")!!.readBytes()

    @Test
    fun `un vrai jeton de BOSA est certifié par l'ancre épinglée, la CA d'horodatage de BOSA`() {
        assertEquals(1, TimestampTrust.BOSA.size)
        assertTrue(TimestampTrust.isCertified(bosaToken, TimestampTrust.BOSA))
    }

    @Test
    fun `le même jeton n'est pas certifié par une autre ancre, ni s'il est altéré`() {
        assertFalse(TimestampTrust.isCertified(bosaToken, listOf(TestTsa.ca)))
        val tampered = bosaToken.copyOf().also { it[it.size - 20] = (it[it.size - 20].toInt() xor 1).toByte() }
        assertFalse(TimestampTrust.isCertified(tampered, TimestampTrust.BOSA))
        assertFalse(TimestampTrust.isCertified(ByteArray(10), TimestampTrust.BOSA))
    }

    private val digest = MessageDigest.getInstance("SHA-256").digest("signature".toByteArray())

    @Test
    fun `à la signature, une réponse certifiée sur la bonne empreinte est acceptée`() {
        val source = VerifiedTspSource(TestTsa.source(Date()), listOf(TestTsa.ca))
        source.getTimeStampResponse(DigestAlgorithm.SHA256, digest)
    }

    @Test
    fun `à la signature, une réponse d'un faussaire au nom de BOSA est refusée`() {
        val source = VerifiedTspSource(TestTsa.forger(Date(), "QTSP: FPS Policy and Support - BOSA"), TimestampTrust.BOSA)
        assertFailsWith<IllegalStateException> { source.getTimeStampResponse(DigestAlgorithm.SHA256, digest) }
    }

    @Test
    fun `à la signature, une réponse qui porte sur une autre empreinte est refusée`() {
        val other = MessageDigest.getInstance("SHA-256").digest("autre".toByteArray())
        val replaying = object : TSPSource {
            override fun getTimeStampResponse(digestAlgorithm: DigestAlgorithm, digest: ByteArray): TimestampBinary =
                TestTsa.source(Date()).getTimeStampResponse(digestAlgorithm, other)
        }
        assertFailsWith<IllegalStateException> { VerifiedTspSource(replaying, listOf(TestTsa.ca)).getTimeStampResponse(DigestAlgorithm.SHA256, digest) }
    }
}
