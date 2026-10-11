package be.sceau.signing

import eu.europa.esig.dss.spi.x509.tsp.KeyEntityTSPSource
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date

/**
 * Autorités d'horodatage de test, entièrement locales : les tests ne sollicitent jamais le vrai service de BOSA (pas
 * de réseau en test, pas de charge inutile sur un service public). Même structure que BOSA : une CA d'horodatage
 * ([ca], l'ancre que l'on épingle) qui émet l'unité qui signe les jetons, avec l'usage « timeStamping » critique
 * qu'exige la RFC 3161.
 */
object TestTsa {
    const val NAME = "Horodatage de test Sceau"

    private val caKeys = ecKeys()
    private val start = Date(System.currentTimeMillis() - 10L * 365 * 86_400_000L)
    private val end = Date(System.currentTimeMillis() + 10L * 365 * 86_400_000L)

    /** CA d'horodatage de test : ce que les tests passent comme ancre épinglée. */
    val ca: X509Certificate = certificate("CN=CA de test,O=$NAME,C=BE", "CN=CA de test,O=$NAME,C=BE", caKeys, caKeys, ca = true)

    /** Jetons signés par une unité émise par [ca], au nom [organization] et à la date [productionTime]. */
    fun source(productionTime: Date, organization: String = NAME): KeyEntityTSPSource = unit(productionTime, organization) { keys ->
        certificate("CN=Unité de test,O=$organization,C=BE", "CN=CA de test,O=$NAME,C=BE", keys, caKeys, ca = false)
    }

    /**
     * Un faussaire : une unité auto-signée qui se dit être [organization] (par exemple le nom exact de BOSA). Aucune
     * ancre ne l'a émise : ses jetons ne doivent jamais être dits certifiés.
     */
    fun forger(productionTime: Date, organization: String): KeyEntityTSPSource = unit(productionTime, organization) { keys ->
        val dn = "CN=Timestamp Unit 202302,O=$organization,C=BE"
        certificate(dn, dn, keys, keys, ca = false)
    }

    private fun unit(productionTime: Date, organization: String, cert: (KeyPair) -> X509Certificate): KeyEntityTSPSource {
        val keys = ecKeys()
        val c = cert(keys)
        return KeyEntityTSPSource(keys.private, c, listOf(c)).apply {
            setTsaPolicy("1.2.3.4") // politique fictive : une autorité réelle publie la sienne (BOSA : 2.16.56.13.6.3.1.1000)
            setProductionTime(productionTime)
        }
    }

    private fun ecKeys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun certificate(subject: String, issuer: String, keys: KeyPair, issuerKeys: KeyPair, ca: Boolean): X509Certificate {
        val builder = JcaX509v3CertificateBuilder(X500Name(issuer), BigInteger.valueOf(System.nanoTime()), start, end, X500Name(subject), keys.public)
        if (ca) builder.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        else builder.addExtension(Extension.extendedKeyUsage, true, ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping))
        return JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(issuerKeys.private)))
    }
}
