package be.sceau.core

import kotlinx.serialization.Serializable

/**
 * Un sceau émis, tel que le registre local du signataire le garde.
 *
 * Minimisation (RGPD, volonté de l'utilisateur : « on ne prend que le nécessaire ») : ni nom de fichier (souvent
 * nominatif), ni texte de réserve (peut citer des tiers), ni nom du signataire (c'est toujours lui), ni certificat.
 * Il reste ce qui sert à retrouver et retirer une publication : l'identifiant, l'empreinte, la date, la nature de
 * la déclaration, l'état de publication et le code de retrait.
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
    /**
     * Code de retrait de la publication, tiré par l'appli au moment de publier ; c'est la seule preuve, auprès du
     * serveur, que ce sceau est le vôtre. Effacé au retrait : il ne sert plus à rien. Null pour un sceau jamais publié,
     * ou publié avant les codes de retrait (le retrait passe alors par le contact du site).
     */
    val withdrawalCode: String? = null,
    /**
     * Instant ISO-8601 où le serveur efface la page publiée (échéance choisie). Passé cet instant, le code de retrait
     * ne sert plus à rien : le registre l'efface de lui-même (effacement à la volée, voir `SealRegistry`).
     */
    val publishedUntil: String? = null,
)
