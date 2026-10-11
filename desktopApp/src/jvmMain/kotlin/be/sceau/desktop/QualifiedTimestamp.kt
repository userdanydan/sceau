package be.sceau.desktop

import be.sceau.signing.TimestampTrust
import be.sceau.signing.VerifiedTspSource
import eu.europa.esig.dss.service.SecureRandomNonceSource
import eu.europa.esig.dss.service.http.commons.TimestampDataLoader
import eu.europa.esig.dss.service.tsp.OnlineTSPSource
import eu.europa.esig.dss.spi.x509.tsp.TSPSource

/**
 * L'horodatage qualifié des signatures faites avec la carte eID : la date et l'heure sont certifiées par un service
 * de confiance qualifié, et non plus prises à l'horloge de l'ordinateur (niveau PAdES B-T, voir `PadesSigner`).
 *
 * Le service choisi est celui de l'État belge, « Time Stamping Authority » du SPF Stratégie et Appui (BOSA), dont le
 * certificat se présente comme « QTSP: FPS Policy and Support - BOSA » (prestataire de services de confiance
 * qualifié). Pourquoi lui : il est belge comme la carte, et **gratuit pour un usage non commercial** dans les limites
 * de volume de ses conditions (repository.eid.belgium.be/downloads/timestamp/fr/timestamping.pdf, version du
 * 30 août 2019) ; Sceau est un projet personnel, non commercial. BOSA peut arrêter le service à tout moment : la
 * signature échoue alors avec un message clair plutôt que de retomber en silence sur l'horloge de l'ordinateur.
 *
 * Ce qui part sur le réseau (RFC 3161) : une empreinte SHA-256 de la valeur de signature, et l'adresse IP de
 * l'ordinateur comme pour toute connexion. Ni le document, ni le nom, ni le certificat. L'adresse est en `http` :
 * c'est l'usage du protocole, la réponse étant elle-même signée par l'autorité et vérifiée par DSS.
 */
object QualifiedTimestamp {
    const val URL = "http://tsa.belgium.be/connect"

    /**
     * 15 s par étape : la carte a déjà signé quand on demande l'horodatage, inutile de faire attendre le signataire une
     * minute ou deux (défaut de la bibliothèque) avant de lui dire que le service ne répond pas.
     */
    private const val TIMEOUT_MS = 15_000

    /**
     * Une source d'horodatage neuve vers le service de BOSA (aucune connexion avant la signature) :
     *  - un nonce aléatoire par demande, que la réponse doit reprendre (pas de rejeu d'une ancienne réponse) ;
     *  - toute réponse est vérifiée avant d'entrer dans le PDF ([VerifiedTspSource]) : empreinte, puis signature par
     *    la CA d'horodatage de BOSA épinglée ([TimestampTrust.BOSA]). L'adresse étant en `http`, c'est ce qui empêche
     *    un intermédiaire réseau de glisser une fausse date.
     */
    fun source(): TSPSource {
        val loader = TimestampDataLoader().apply {
            setTimeoutConnection(TIMEOUT_MS); setTimeoutResponse(TIMEOUT_MS); setTimeoutSocket(TIMEOUT_MS)
        }
        val online = OnlineTSPSource(URL, loader).apply { setNonceSource(SecureRandomNonceSource()) }
        return VerifiedTspSource(online, TimestampTrust.BOSA)
    }
}
