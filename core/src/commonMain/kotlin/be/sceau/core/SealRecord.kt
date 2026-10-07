package be.sceau.core

import kotlinx.serialization.Serializable

/**
 * Un sceau émis, tel que le registre local du signataire le garde.
 *
 * Minimisation (RGPD, volonté de l'utilisateur : « on ne prend que le nécessaire ») : ni nom de fichier (souvent
 * nominatif), ni texte de réserve (peut citer des tiers), ni nom du signataire (c'est toujours lui), ni certificat.
 * Il reste ce qui sert à retrouver et retirer une publication : l'identifiant, l'empreinte, la date, la nature de
 * la déclaration et l'état de publication.
 */
@Serializable
data class SealRecord(
    val sealId: String,
    /** SHA-256 (hex) du document préparé (annexe comprise) : relie le sceau au contenu signé sans le décrire. */
    val preparedDocumentSha256: String,
    val mention: Mention,
    val reservationType: ReservationType? = null,
    /** Instant ISO-8601, identique à l'heure de signature inscrite dans la signature PAdES. */
    val signedAt: String,
    val verificationUrl: String,
    /** Signé avec la clé de démonstration : jamais présenté comme un vrai sceau. */
    val demo: Boolean = false,
    /** Publié sur la page de vérification (et donc à retirer si le signataire le souhaite). */
    val published: Boolean = false,
)
