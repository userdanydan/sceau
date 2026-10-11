package be.sceau.signing

import be.sceau.core.SignerName
import eu.europa.esig.dss.token.DSSPrivateKeyEntry
import eu.europa.esig.dss.token.KeyStoreSignatureTokenConnection
import eu.europa.esig.dss.token.PasswordInputCallback
import eu.europa.esig.dss.token.Pkcs11SignatureToken
import eu.europa.esig.dss.token.SignatureTokenConnection
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x500.style.IETFUtils
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date

/**
 * D'où vient la clé de signature. Le déroulé de signature ne fait pas de différence entre la carte eID et la clé
 * de démonstration : il ouvre un jeton DSS et signe avec.
 */
sealed interface SigningKeySource {
    fun open(): SignatureTokenConnection
}

/**
 * La carte eID belge, via la bibliothèque PKCS#11 du middleware officiel (installé avec le logiciel eID de
 * eid.belgium.be). La JVM l'atteint avec SunPKCS11 (module jdk.crypto.cryptoki).
 *
 * Le PIN est demandé à la dernière minute via [pin] : selon la version du middleware, la carte peut le demander
 * plutôt par sa propre fenêtre système, et [pin] n'est alors jamais appelé. Le PIN n'est jamais conservé.
 */
class EidCard(private val pin: () -> CharArray?) : SigningKeySource {
    override fun open(): SignatureTokenConnection {
        val library = middleware() ?: error("eID middleware not found (${candidates().joinToString()})")
        return Pkcs11SignatureToken(library, PasswordInputCallback { pin() ?: throw PinCancelledException() })
    }

    companion object {
        /**
         * Où le logiciel eID officiel (eid.belgium.be) installe sa bibliothèque PKCS#11, par système. Ce sont les
         * emplacements fixes de ses installateurs : on ne cherche jamais ailleurs, en particulier pas dans un dossier
         * modifiable par l'utilisateur, d'où une bibliothèque piégée pourrait être chargée dans l'appli.
         *  - macOS : le paquet officiel ;
         *  - Windows : l'installateur 64 bits copie la DLL dans System32 ;
         *  - Linux : le paquet `eid-mw` (Debian/Ubuntu : dossier multi-architecture ; Fedora/openSUSE : lib64).
         */
        fun candidates(osName: String = System.getProperty("os.name")): List<String> = osName.lowercase().let { os ->
            when {
                os.contains("mac") || os.contains("darwin") -> listOf("/Library/Belgium Identity Card/Pkcs11/libbeidpkcs11.dylib")
                os.contains("win") -> listOf("C:\\Windows\\System32\\beidpkcs11.dll")
                else -> listOf(
                    "/usr/lib/x86_64-linux-gnu/libbeidpkcs11.so.0",
                    "/usr/lib/aarch64-linux-gnu/libbeidpkcs11.so.0",
                    "/usr/lib64/libbeidpkcs11.so.0",
                    "/usr/lib/libbeidpkcs11.so.0",
                )
            }
        }

        /** La première bibliothèque installée, ou null si le logiciel eID n'est pas installé. */
        fun middleware(osName: String = System.getProperty("os.name"), exists: (String) -> Boolean = { File(it).exists() }): String? =
            candidates(osName).firstOrNull(exists)

        fun isMiddlewareInstalled() = middleware() != null
    }
}

/** L'utilisateur a fermé la demande de PIN : la signature s'arrête sans erreur à montrer. */
class PinCancelledException : RuntimeException("PIN entry cancelled")

/**
 * Une clé de démonstration auto-signée, générée en mémoire à chaque démarrage, pour essayer l'appli sans lecteur
 * de carte. Ses signatures sont cryptographiquement réelles mais juridiquement sans valeur : aucun service de
 * confiance ne se porte garant du certificat.
 */
class DemoKey(
    /**
     * Début de validité du certificat. DSS refuse de signer à un instant hors de la validité : les tests qui figent
     * l'horloge doivent passer un début antérieur à leur instant figé (sinon ils cassent dès que l'heure réelle le
     * dépasse).
     */
    private val validFrom: java.time.Instant = java.time.Instant.now().minusSeconds(VALID_FROM_MARGIN_SECONDS),
) : SigningKeySource {
    private val p12: ByteArray by lazy { generatePkcs12(validFrom) }

    override fun open(): SignatureTokenConnection =
        KeyStoreSignatureTokenConnection(p12, "PKCS12", KeyStore.PasswordProtection(PASSWORD))

    companion object {
        /**
         * Le certificat commence une minute avant sa création : l'heure de signature est prise juste après, et une
         * petite dérive d'horloge ne doit pas le rendre « pas encore valide » aux yeux de DSS.
         */
        private const val VALID_FROM_MARGIN_SECONDS = 60L

        /**
         * Validité du certificat de démonstration : un an, largement plus qu'une session de l'appli (la clé est
         * régénérée à chaque démarrage). Au-delà, DSS refuserait de signer avec.
         */
        private val DEMO_VALIDITY: java.time.Duration = java.time.Duration.ofDays(365)

        /** Le PKCS#12 ne sort jamais de la mémoire : ce mot de passe ne protège rien, le format en exige un. */
        private val PASSWORD = "demo".toCharArray()

        private fun generatePkcs12(validFrom: java.time.Instant): ByteArray {
            val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            // Mêmes attributs de sujet qu'un certificat de signature eID : la démo passe par le même code.
            val subject = X500Name("CN=Démo Sceau (Signature),GIVENNAME=Démo,SURNAME=Sceau,C=BE")
            val start = validFrom.toEpochMilli()
            val builder = JcaX509v3CertificateBuilder(
                subject, BigInteger.valueOf(System.nanoTime()), Date(start), Date(start + DEMO_VALIDITY.toMillis()), subject, kp.public,
            )
                .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.nonRepudiation or KeyUsage.digitalSignature))
                .addExtension(Extension.subjectKeyIdentifier, false, JcaX509ExtensionUtils().createSubjectKeyIdentifier(kp.public))
            val cert = JcaX509CertificateConverter().getCertificate(builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(kp.private)))
            val ks = KeyStore.getInstance("PKCS12").apply { load(null, null) }
            ks.setKeyEntry("demo", kp.private, PASSWORD, arrayOf(cert))
            return ByteArrayOutputStream().also { ks.store(it, PASSWORD) }.toByteArray()
        }
    }
}

/**
 * Règles de choix et de lecture du certificat de signature.
 */
object SigningCertificates {
    /** Bit 1 de keyUsage : nonRepudiation (renommé contentCommitment dans la RFC 5280). */
    private const val NON_REPUDIATION = 1

    /**
     * Une carte eID porte deux clés : « Authentication » (connexion à des sites web) et « Signature ». Seule la
     * seconde, dont le certificat a l'usage nonRepudiation, produit une signature électronique qualifiée équivalente
     * à une signature manuscrite (eIDAS art. 25.2). Signer un document avec la clé d'authentification serait
     * juridiquement plus faible : elle n'est donc jamais choisie.
     */
    fun chooseSigningEntry(keys: List<DSSPrivateKeyEntry>): DSSPrivateKeyEntry =
        keys.firstOrNull { it.certificate.certificate.keyUsage?.getOrNull(NON_REPUDIATION) == true }
            ?: throw NoSigningKeyException()

    /** Nom à imprimer, lu dans le sujet du certificat ; le SERIALNUMBER (registre national) n'est jamais lu. */
    fun displayName(cert: X509Certificate): String {
        val name = X500Name.getInstance(cert.subjectX500Principal.encoded)
        fun attr(oid: org.bouncycastle.asn1.ASN1ObjectIdentifier) =
            name.getRDNs(oid).firstOrNull()?.first?.value?.let { IETFUtils.valueToString(it) }
        return SignerName.display(attr(BCStyle.GIVENNAME), attr(BCStyle.SURNAME), attr(BCStyle.CN))
    }
}

/** Le jeton n'a pas de clé de non-répudiation (par exemple une carte sans certificat de signature activé). */
class NoSigningKeyException : IllegalStateException("No signature (non-repudiation) key on this token")
