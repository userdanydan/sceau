package be.sceau.signing

import eu.europa.esig.dss.enumerations.DigestAlgorithm
import eu.europa.esig.dss.model.TimestampBinary
import eu.europa.esig.dss.spi.x509.tsp.TSPSource
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.tsp.TimeStampToken
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Peut-on dire qu'un horodatage est **certifié** par une autorité reconnue ?
 *
 * Pourquoi cette classe : un jeton d'horodatage (RFC 3161) est un petit objet signé, que n'importe qui peut fabriquer
 * avec sa propre clé, en écrivant dans son certificat le nom qu'il veut (« QTSP: FPS Policy and Support - BOSA ») et
 * la date qu'il veut. Vérifier seulement qu'il porte sur la bonne signature (empreinte) ne prouve donc rien sur sa
 * date. On ne dit « certifié » que si, à la fois :
 *  1. le certificat qui a signé le jeton est émis par une **ancre épinglée** (ou en est une) ; l'ancre de Sceau est
 *     la « Timestamp CA » du prestataire qualifié BOSA (fichier `bosa-timestamp-ca.pem`, SHA-256
 *     5E:70:B1:6B:…:2D:40, émise par Belgium Root CA6, valable jusqu'au 2033-02-23). Épingler la CA plutôt que l'unité
 *     qui signe (« Timestamp Unit 202302 ») laisse BOSA renouveler ses unités sans casser la vérification ;
 *  2. ce certificat est un certificat d'horodatage (usage étendu `timeStamping`) valable à la date du jeton ;
 *  3. la signature du jeton se vérifie avec ce certificat (BouncyCastle `TimeStampToken.validate`, qui contrôle aussi
 *     le lien ESS entre la signature et le certificat).
 * Hors ligne, sans liste de révocation : c'est la même limite que pour le signataire (vérification d'intégrité et de
 * provenance, pas validation eIDAS complète), mais une date ne peut plus être inventée par un tiers.
 */
object TimestampTrust {
    /** Ancre de Sceau : la CA d'horodatage de BOSA, embarquée dans le module (ressource). */
    val BOSA: List<X509Certificate> by lazy {
        TimestampTrust::class.java.getResourceAsStream("bosa-timestamp-ca.pem")!!.use { input ->
            CertificateFactory.getInstance("X.509").generateCertificates(input).map { it as X509Certificate }
        }
    }

    /** Vrai si le jeton DER [token] est signé par un certificat d'horodatage issu de [anchors] (voir l'en-tête). */
    fun isCertified(token: ByteArray, anchors: List<X509Certificate>): Boolean = runCatching {
        val tst = TimeStampToken(CMSSignedData(token))
        // Le certificat du signataire du jeton, parmi ceux qu'il transporte, désigné par son identifiant (SID).
        @Suppress("UNCHECKED_CAST")
        val holder = (tst.certificates.getMatches(null) as Collection<X509CertificateHolder>).firstOrNull { tst.sid.match(it) } ?: return false
        val cert = JcaX509CertificateConverter().getCertificate(holder)
        val genTime = tst.timeStampInfo.genTime
        cert.checkValidity(genTime)
        val isTimestamping = cert.extendedKeyUsage?.contains(KeyPurposeId.id_kp_timeStamping.id) == true
        isTimestamping && anchors.any { issuedBy(cert, it) } &&
            run { tst.validate(JcaSimpleSignerInfoVerifierBuilder().build(cert)); true }
    }.getOrDefault(false)

    /** [cert] est l'ancre elle-même, ou porte son nom d'émetteur ET une signature vérifiable par sa clé publique. */
    private fun issuedBy(cert: X509Certificate, anchor: X509Certificate): Boolean =
        cert == anchor ||
            (cert.issuerX500Principal == anchor.subjectX500Principal && runCatching { cert.verify(anchor.publicKey) }.isSuccess)
}

/**
 * Source d'horodatage qui refuse toute réponse non certifiée, **au moment de signer** : l'adresse de BOSA est en
 * `http` (usage du protocole RFC 3161), donc un intermédiaire réseau pourrait substituer un jeton à la date de son
 * choix. Ici, une réponse n'entre dans le PDF que si elle porte sur la bonne empreinte et qu'elle est certifiée par une
 * ancre ([TimestampTrust.isCertified]) ; sinon la signature échoue (message « service d'horodatage indisponible »).
 */
class VerifiedTspSource(private val delegate: TSPSource, private val anchors: List<X509Certificate>) : TSPSource {
    override fun getTimeStampResponse(digestAlgorithm: DigestAlgorithm, digest: ByteArray): TimestampBinary {
        val binary = delegate.getTimeStampResponse(digestAlgorithm, digest)
        val token = binary.bytes
        val imprint = runCatching { TimeStampToken(CMSSignedData(token)).timeStampInfo.messageImprintDigest }.getOrNull()
        check(imprint != null && MessageDigest.isEqual(imprint, digest)) { "timestamp response does not cover this signature" }
        check(TimestampTrust.isCertified(token, anchors)) { "timestamp response is not certified by a pinned authority" }
        return binary
    }
}
