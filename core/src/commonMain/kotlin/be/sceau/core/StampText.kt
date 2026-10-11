package be.sceau.core

import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr

/**
 * Les lignes de texte imprimées à côté du QR armorial dans le tampon visible.
 *
 * Le tampon est ce que voit un lecteur de la page (ou d'une copie papier) : qui a signé, à quel titre, quand, et
 * l'identifiant du sceau à consulter. Une réserve est trop longue pour un tampon : le tampon nomme donc son *type*
 * (l'autre partie doit voir d'un coup d'œil qu'il s'agit par exemple d'une contre-offre) et renvoie à l'annexe,
 * signée avec le document.
 */
object StampText {
    /**
     * [verificationAddress] : adresse lisible du site (voir [VerificationUrl.displayAddress]) quand elle tient, pour
     * qui ne peut pas scanner le QR. [demo] : le cachet porte alors, en dernière ligne, « DÉMONSTRATION » : le
     * destinataire du PDF, qui ne voit jamais l'écran du signataire, ne doit pas prendre une signature de démonstration
     * pour une vraie. [StampImage] la dessine en couleur d'alerte ; elle est toujours la dernière ligne.
     *
     * [declared] : sceau créé sur le site ([SealOrigin.WEB]). Il n'y a pas de signature électronique, donc le cachet
     * ne dit pas « Signé électroniquement par » mais « Sceau déclaré par », et finit par « Identité non vérifiée »
     * (même place et même couleur d'alerte que « DÉMONSTRATION ») : celui qui reçoit le document papier ou PDF doit le
     * savoir sans avoir à scanner le QR.
     */
    fun lines(
        tr: Tr, signerName: String, intent: SignatureIntent, signingTime: String, sealId: String,
        verificationAddress: String? = null, demo: Boolean = false, declared: Boolean = false, accessKey: String? = null,
    ): List<String> =
        buildList {
            add(tr(if (declared) K.STAMP_DECLARED_BY else K.STAMP_SIGNED_BY))
            add(signerName)
            add(intent.mentionText(tr))
            intent.reservationType?.let { add(tr(it.stampKey)) }
            add(tr(K.STAMP_DATE, signingTime))
            add(tr(K.STAMP_SEAL_ID, sealId))
            // Sur le cachet aussi : qui ne peut pas scanner le QR doit pouvoir saisir la référence complète.
            accessKey?.let { add(tr(K.STAMP_ACCESS_KEY, AccessKey.grouped(it))) }
            verificationAddress?.let { add(tr(K.STAMP_VERIFY_AT, it)) }
            if (demo) add(tr(K.STAMP_DEMO))
            if (declared) add(tr(K.STAMP_UNVERIFIED))
        }
}
