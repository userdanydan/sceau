package be.sceau.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import be.sceau.core.Product
import be.sceau.core.Mention
import be.sceau.core.PageSize
import be.sceau.core.Placement
import be.sceau.core.StampPosition
import be.sceau.core.ReservationRule
import be.sceau.core.Retention
import be.sceau.core.ReservationType
import be.sceau.core.SealId
import be.sceau.core.SignatureIntent
import be.sceau.core.StampRect
import be.sceau.core.StampScale
import be.sceau.core.StampText
import be.sceau.core.VerificationUrl
import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import be.sceau.stamp.PdfFiles
import be.sceau.stamp.ArmorialQrImage
import be.sceau.stamp.StampImage
import be.sceau.signing.DemoKey
import be.sceau.signing.EidCard
import be.sceau.signing.PadesVerifier
import be.sceau.signing.SignatureCheck
import be.sceau.signing.SigningKeySource
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.client.j2se.BufferedImageLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import java.time.Instant
import kotlin.math.roundToInt
import java.util.prefs.Preferences

/** Réglages persistants ; une interface pour que les tests utilisent la mémoire au lieu des préférences macOS de l'utilisateur. */
interface Settings {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

/**
 * Préférences Java de l'utilisateur (macOS : ~/Library/Preferences ; Windows : registre HKCU ; Linux : ~/.java),
 * jamais pour un secret.
 */
class MacPreferences : Settings {
    private val prefs = Preferences.userRoot().node("be/sceau")
    override fun get(key: String): String? = prefs.get(key, null)
    override fun put(key: String, value: String) = prefs.put(key, value)
}

/** Clé choisie par le signataire : la carte eID (valeur juridique) ou la clé de démonstration (aucune). */
enum class KeyChoice { EID, DEMO }

/**
 * État de l'interface de l'unique fenêtre, et les actions qu'appellent les écrans. Aucune règle ne vit ici : les
 * règles sont dans core (déclaration, placement, textes) et dans [SealWorkflow] ; cette classe ne fait que les
 * enchaîner pour les écrans.
 *
 * La signature tourne sur [io] (la carte est lente et DSS bloque) ; le PIN, si la carte le demande, est réclamé
 * depuis ce thread d'arrière-plan via [pinRequest] et la boîte de dialogue du PIN y répond.
 */
class SealController(
    private val scope: CoroutineScope,
    private val settings: Settings = MacPreferences(),
    private val workflow: SealWorkflow = SealWorkflow(SealRegistry.default()),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val demoKey: SigningKeySource = DemoKey(),
    private val publisher: SealPublisher = SealPublisher(),
    private val newWithdrawalCode: () -> String = SealPublisher::newWithdrawalCode,
    /** Autorité d'horodatage des signatures avec la carte ; remplaçable en test (aucun appel réseau). */
    private val timestampSource: () -> eu.europa.esig.dss.spi.x509.tsp.TSPSource = QualifiedTimestamp::source,
) {
    var tr by mutableStateOf(Tr.forLocale(settings.get(LANGUAGE) ?: java.util.Locale.getDefault().toLanguageTag()))
        private set

    // --- document ---
    var documentName by mutableStateOf<String?>(null); private set
    var pdf by mutableStateOf<ByteArray?>(null); private set
    var pages by mutableStateOf<List<PageSize>>(emptyList()); private set
    var existingSignatures by mutableStateOf(0); private set
    var pageIndex by mutableStateOf(0); private set
    var pagePreview by mutableStateOf<BufferedImage?>(null); private set
    var stampRect by mutableStateOf<StampRect?>(null); private set

    /** Taille du cachet choisie (1 = référence), mémorisée d'une session à l'autre. */
    var stampScale by mutableStateOf(settings.get(STAMP_SCALE)?.toFloatOrNull()?.coerceIn(StampScale.MIN, StampScale.MAX) ?: StampScale.DEFAULT)
        private set

    // --- intent ---
    var mention by mutableStateOf(Mention.AGREED)
        private set
    var customText by mutableStateOf("")
    var reservations by mutableStateOf("")
    var reservationType by mutableStateOf<ReservationType?>(null)
    val intent: SignatureIntent get() = SignatureIntent(mention, customText, reservations, reservationType)

    /**
     * Changer de mention retire un type de réserve qu'elle n'admet pas (par exemple une condition en passant à
     * « Pour réception »), pour que le formulaire ne montre jamais une combinaison impossible à signer.
     */
    fun selectMention(m: Mention) {
        mention = m
        if (reservationType != null && reservationType !in m.allowedReservationTypes) reservationType = null
    }

    // --- armorial ---
    var drawing by mutableStateOf<BufferedImage?>(null); private set
    var armorialPreview by mutableStateOf<BufferedImage?>(null); private set
    var armorialReadable by mutableStateOf(true); private set

    // --- signing ---
    var keyChoice by mutableStateOf(if (EidCard.isMiddlewareInstalled()) KeyChoice.EID else KeyChoice.DEMO)
    var verificationBase by mutableStateOf(settings.get(BASE_URL) ?: DEFAULT_BASE_URL)
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var lastResult by mutableStateOf<SealWorkflow.Output?>(null); private set
    var signedFile by mutableStateOf<File?>(null); private set
    var checks by mutableStateOf<List<SignatureCheck>?>(null); private set
    var pinRequest by mutableStateOf<CompletableDeferred<CharArray?>?>(null); private set

    /**
     * Vrai tant que l'avertissement « votre certificat eID, avec votre numéro de registre national, est dans le PDF »
     * attend la décision du signataire (première signature avec la carte). [pendingTarget] garde la demande de
     * signature interrompue, reprise à la confirmation.
     */
    var eidNoticePending by mutableStateOf(false); private set
    private var pendingTarget: ((String) -> File?)? = null

    /** Adresse de vérification locale : le QR imprimé ne servira qu'à cet ordinateur (règle dans core). */
    val localBaseWarning: Boolean
        get() = VerificationUrl.isValidBase(verificationBase) && VerificationUrl.isLocalBase(verificationBase)

    // --- publication ---
    var publishEnabled by mutableStateOf(settings.get(PUBLISH) == "true"); private set
    var retentionMonths by mutableStateOf(settings.get(RETENTION)?.toIntOrNull()?.takeIf(Retention::isValid) ?: Retention.DEFAULT_MONTHS)
        private set
    var publishMessage by mutableStateOf<String?>(null); private set

    /**
     * Conditions d'utilisation acceptées, pour leur version en vigueur ([Product.TERMS_DATE]) : une nouvelle version
     * des conditions redemande l'accord. Publier une page publique n'est possible qu'après cet accord, parce que les
     * conditions fixent ce qui est interdit (publier au nom d'autrui) et ce que l'éditeur ne garantit pas.
     */
    var termsAccepted by mutableStateOf(settings.get(TERMS) == Product.TERMS_DATE); private set

    /** PIN remis à la carte pendant la signature en cours : effacés de la mémoire dès qu'elle se termine. */
    private val pinsInUse = mutableListOf<CharArray>()

    init {
        settings.get(DRAWING)?.let { path -> runCatching { javax.imageio.ImageIO.read(File(path)) }.getOrNull()?.let { drawing = it } }
        refreshArmorial()
    }

    fun enablePublishing(enabled: Boolean) {
        publishEnabled = enabled
        settings.put(PUBLISH, enabled.toString())
    }

    fun acceptTerms(accepted: Boolean) {
        termsAccepted = accepted
        settings.put(TERMS, if (accepted) Product.TERMS_DATE else "")
    }

    fun setRetention(months: Int) {
        if (!Retention.isValid(months)) return
        retentionMonths = months
        settings.put(RETENTION, months.toString())
    }

    /** Le dernier sceau signé est-il actuellement publié (d'après le registre) ? */
    fun workflowRecordPublished(): Boolean {
        val id = lastResult?.record?.sealId ?: return false
        publishMessage // relu pour recomposer après publication ou retrait
        return workflow.registry.all().any { it.sealId == id && it.published }
    }

    /**
     * Retrait de la page de vérification (droit à l'effacement) ; le PDF signé, lui, reste valide. Le code de retrait
     * vient du registre : sans lui (sceau publié avant les codes de retrait), seul le contact du site peut le retirer.
     */
    fun withdrawLast() {
        val result = lastResult ?: return
        val code = workflow.registry.find(result.record.sealId)?.withdrawalCode
            ?: run { publishMessage = tr(K.WITHDRAW_NO_CODE, Product.CONTACT_EMAIL); return }
        scope.launch {
            val outcome = withContext(io) { publisher.withdraw(verificationBase, result.record.sealId, code) }
            publishMessage = if (outcome == SealPublisher.Outcome.OK) {
                workflow.registry.markPublished(result.record.sealId, false)
                tr(K.WITHDRAW_OK)
            } else {
                tr(publishErrorKey(outcome))
            }
        }
    }

    fun setLanguage(language: String) {
        tr = Tr(language)
        settings.put(LANGUAGE, tr.language)
    }

    fun updateVerificationBase(value: String) {
        verificationBase = value
        if (VerificationUrl.isValidBase(value)) settings.put(BASE_URL, value.trim())
        refreshArmorial()
    }

    fun openDocument(file: File) {
        error = null
        runCatching {
            val bytes = file.readBytes()
            val sizes = PdfFiles.pageSizes(bytes)
            pdf = bytes
            documentName = file.name
            pages = sizes
            existingSignatures = PadesVerifier.verify(bytes).size
            lastResult = null
            signedFile = null
            checks = null
            // Le tampon va d'habitude sur la dernière page, là où l'on attend les signatures.
            showPage(sizes.lastIndex)
            stampRect = Placement.defaultFor(sizes.lastIndex, sizes.last(), stampScale)
        }.onFailure { error = tr(K.ERROR_UNREADABLE_PDF, file.name) }
    }

    fun showPage(index: Int) {
        val bytes = pdf ?: return
        if (index !in pages.indices) return
        pageIndex = index
        pagePreview = PdfFiles.renderPage(bytes, index)
    }

    /** Clic sur l'aperçu en (x, y), dans un aperçu dessiné en (width, height). */
    fun placeStamp(x: Float, y: Float, width: Float, height: Float) {
        val page = pages.getOrNull(pageIndex) ?: return
        stampRect = Placement.fromPreviewClick(pageIndex, x, y, width, height, page, stampScale)
    }

    /**
     * Flèches du clavier sur le cadre du cachet : [right] et [up] valent -1, 0 ou 1 (sens PDF, vers le haut), [large]
     * quand Maj est enfoncée. Le pas est une règle de core ([Placement.keyStepPt]).
     */
    fun moveStamp(right: Int, up: Int, large: Boolean) {
        val rect = stampRect ?: return
        val page = pages.getOrNull(rect.pageIndex) ?: return
        val step = Placement.keyStepPt(large)
        stampRect = Placement.moved(rect, page, right * step, up * step)
    }

    /** Boutons « Bas droite »… : place le cachet dans un coin de la page affichée, à sa taille actuelle. */
    fun placeAt(position: StampPosition) {
        val page = pages.getOrNull(pageIndex) ?: return
        stampRect = Placement.atPosition(pageIndex, page, stampScale, position)
    }

    /** « Page 2 sur 3 » : nom accessible de l'aperçu et texte visible. */
    fun pageDescription(): String? =
        if (pages.isEmpty()) null else tr(K.PREVIEW_PAGE_DESCRIPTION, pageIndex + 1, pages.size)

    /** « Cachet, page 2, en bas à droite, taille 120 % » : lu par le lecteur d'écran et affiché en texte. */
    fun stampDescription(): String? {
        val rect = stampRect ?: return null
        val page = pages.getOrNull(rect.pageIndex) ?: return null
        val zone = tr(Placement.zoneOf(rect, page).labelKey)
        return tr(K.STAMP_DESCRIPTION, rect.pageIndex + 1, zone, (Placement.scaleOf(rect) * 100).roundToInt())
    }

    /** Curseur de taille : le cachet grandit ou rétrécit autour de son centre. */
    fun resizeStamp(scale: Float) {
        val rect = stampRect
        val page = rect?.let { pages.getOrNull(it.pageIndex) }
        if (rect == null || page == null) return rememberScale(scale)
        stampRect = Placement.resized(rect, page, scale)
        rememberScale(Placement.scaleOf(stampRect!!))
    }

    /** Coin du cadre tiré jusqu'à (x, y) de l'aperçu affiché en (width, height) : le coin opposé reste fixe. */
    fun dragStampCorner(x: Float, y: Float, width: Float, height: Float) {
        val rect = stampRect ?: return
        val page = pages.getOrNull(rect.pageIndex) ?: return
        stampRect = Placement.resizedByCorner(rect, page, width, height, x, y)
        rememberScale(Placement.scaleOf(stampRect!!))
    }

    /** Échelle maximale sur la page affichée (une petite page plafonne la taille). */
    val maxStampScale: Float get() = pages.getOrNull(pageIndex)?.let(StampScale::maxFor) ?: StampScale.MAX

    private fun rememberScale(scale: Float) {
        stampScale = scale.coerceIn(StampScale.MIN, StampScale.MAX)
        settings.put(STAMP_SCALE, stampScale.toString())
    }

    fun chooseDrawing(file: File?) {
        drawing = file?.let { runCatching { javax.imageio.ImageIO.read(it) }.getOrNull() }
        settings.put(DRAWING, if (drawing != null) file!!.absolutePath else "")
        refreshArmorial()
    }

    /**
     * Aperçu avec un identifiant d'exemple ; le vrai n'est connu qu'une fois le document définitif. Vérifie aussi
     * que le QR se relit avec ce dessin, pour que le signataire voie un problème avant de signer, pas après
     * l'impression.
     */
    fun refreshArmorial() {
        val base = if (VerificationUrl.isValidBase(verificationBase)) verificationBase else DEFAULT_BASE_URL
        // Empreinte factice de la taille d'un SHA-256 : l'URL a la même longueur, donc le QR la même version, que la vraie.
        val url = VerificationUrl.of(base, SealId.fromDigest(ByteArray(32) { it.toByte() }), PREVIEW_ACCESS_KEY)
        val qr = runCatching { ArmorialQrImage.render(url, drawing) }.getOrNull()
        armorialPreview = qr
        armorialReadable = qr != null && decodes(qr, url)
    }

    /** Le tampon tel qu'il apparaîtra, avec nom et identifiant fictifs, pour le rectangle d'aperçu. */
    fun stampPreview(): BufferedImage? {
        val qr = armorialPreview ?: return null
        val demo = keyChoice == KeyChoice.DEMO
        val lines = StampText.lines(
            tr, tr(K.PREVIEW_SIGNER_PLACEHOLDER), intent, workflow.formatDate(Instant.now(), tr), PREVIEW_SEAL_ID,
            verificationAddress = VerificationUrl.displayAddress(verificationBase), demo = demo, accessKey = PREVIEW_ACCESS_KEY,
        )
        // Aperçu rendu à l'échelle de référence : il est affiché réduit, inutile de le dessiner à 300 dpi en grand.
        return StampImage.render(qr, lines, alertLastLine = demo)
    }

    /** Le champ des réserves n'est actif que si la mention en admet. */
    val reservationsEnabled: Boolean get() = mention.reservations != ReservationRule.FORBIDDEN

    /** « Pas de réserve » n'est proposé que si la mention n'en exige pas. */
    val noReservationAllowed: Boolean get() = mention.reservations != ReservationRule.REQUIRED

    /** La première raison de ne pas encore signer, sous forme de message, ou null quand tout est prêt. */
    fun blockingReason(): String? = when {
        pdf == null -> tr(K.PREVIEW_EMPTY)
        !VerificationUrl.isValidBase(verificationBase) -> tr(K.PROBLEM_INVALID_BASE_URL)
        else -> intent.problems().firstOrNull()?.let { tr(it.messageKey) }
    }

    /**
     * Demande où enregistrer, signe, écrit le fichier, publie si demandé, puis vérifie ce qui a été produit.
     *
     * L'emplacement est demandé **avant** toute chose : si le signataire annule, rien n'est signé, rien n'est inscrit
     * au registre, rien n'est publié et aucun « Document signé » n'est affiché (une publication ne se rattrape pas :
     * le QR d'un PDF jamais enregistré mènerait à une page sans document). La publication vient après l'écriture du
     * fichier, pour la même raison. Quoi qu'il arrive, les PIN remis à la carte sont écrasés en mémoire (`finally`).
     *
     * Première signature avec la carte eID : l'avertissement sur le certificat embarqué passe d'abord
     * ([eidNoticePending]) ; [confirmEidNotice] relance cette méthode.
     */
    fun sign(chooseTarget: (suggestedName: String) -> File?) {
        val bytes = pdf ?: return
        val rect = stampRect ?: return
        val name = documentName ?: "document.pdf"
        if (keyChoice == KeyChoice.EID && settings.get(EID_NOTICE_SEEN) != "true") {
            pendingTarget = chooseTarget
            eidNoticePending = true
            return
        }
        val target = chooseTarget(name.removeSuffix(".pdf") + tr(K.SAVE_SUFFIX) + ".pdf") ?: return
        error = null
        busy = true
        scope.launch {
            try {
                val output = withContext(io) {
                    val source = if (keyChoice == KeyChoice.EID) EidCard { askPin() } else demoKey
                    // Horodatage qualifié pour la carte seulement : la démonstration n'a pas à solliciter BOSA.
                    val timestamp = if (keyChoice == KeyChoice.EID) timestampSource() else null
                    workflow.sign(SealWorkflow.Input(name, bytes, intent, rect, drawing, verificationBase, tr), source, timestamp)
                }
                try {
                    withContext(io) { target.writeBytes(output.signedPdf) }
                } catch (e: Throwable) {
                    // Pas de fichier : le sceau n'a pas à rester au registre.
                    workflow.registry.remove(output.record.sealId)
                    throw e
                }
                lastResult = output
                signedFile = target
                publishMessage = when {
                    !publishEnabled -> null
                    !termsAccepted -> tr(K.PUBLISH_TERMS_REQUIRED)
                    else -> publish(output)
                }
                checks = withContext(io) { PadesVerifier.verify(output.signedPdf) }
            } catch (e: Throwable) {
                val key = SigningErrors.messageKey(e)
                error = if (key == K.ERROR_UNEXPECTED) tr(key, e.message ?: e::class.simpleName) else tr(key)
            } finally {
                busy = false
                pinRequest = null
                synchronized(pinsInUse) { pinsInUse.forEach { it.fill('\u0000') }; pinsInUse.clear() }
            }
        }
    }

    /** « J'ai compris » : l'avertissement n'est plus répété (réglage), et la signature interrompue reprend. */
    fun confirmEidNotice() {
        settings.put(EID_NOTICE_SEEN, "true")
        eidNoticePending = false
        pendingTarget?.let { pendingTarget = null; sign(it) }
    }

    /** « Annuler » : rien n'est signé, l'avertissement reviendra à la prochaine tentative. */
    fun dismissEidNotice() {
        eidNoticePending = false
        pendingTarget = null
    }

    fun verify(file: File) {
        error = null
        scope.launch {
            checks = runCatching { withContext(io) { PadesVerifier.verify(file.readBytes()) } }
                .getOrElse { error = tr(K.ERROR_UNREADABLE_PDF, file.name); null }
        }
    }

    fun answerPin(pin: CharArray?) {
        pinRequest?.complete(pin)
    }

    /** Appelé par le jeton eID sur le thread de signature ; bloque jusqu'à la réponse de la boîte de dialogue. */
    private fun askPin(): CharArray? {
        val request = CompletableDeferred<CharArray?>()
        pinRequest = request
        return runBlocking { request.await() }.also { pin ->
            pinRequest = null
            if (pin != null) synchronized(pinsInUse) { pinsInUse += pin }
        }
    }

    /**
     * Publie le sceau qui vient d'être signé, avec un code de retrait neuf gardé dans le registre local ; un échec
     * n'annule pas la signature, il est seulement signalé.
     */
    private suspend fun publish(output: SealWorkflow.Output): String {
        val code = newWithdrawalCode()
        val outcome = withContext(io) { publisher.publish(verificationBase, output.publishable, retentionMonths, code, output.accessKey) }
        // Même calcul que le serveur (mois civils depuis maintenant, en UTC) : à quelques secondes près, la date à
        // laquelle la page disparaît, et donc le code de retrait avec elle.
        val until = java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).plusMonths(retentionMonths.toLong()).toInstant()
        if (outcome == SealPublisher.Outcome.OK) workflow.registry.markPublished(output.record.sealId, true, code, until)
        return if (outcome == SealPublisher.Outcome.OK) tr(K.PUBLISH_OK, retentionMonths) else tr(publishErrorKey(outcome))
    }

    private fun publishErrorKey(o: SealPublisher.Outcome) = when (o) {
        SealPublisher.Outcome.FORBIDDEN -> K.WITHDRAW_FAILED_FORBIDDEN
        SealPublisher.Outcome.ALREADY_PUBLISHED -> K.PUBLISH_FAILED_CONFLICT
        SealPublisher.Outcome.UNREACHABLE -> K.PUBLISH_FAILED_UNREACHABLE
        else -> K.PUBLISH_FAILED_REJECTED
    }

    private fun decodes(image: BufferedImage, expected: String) = runCatching {
        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(BufferedImageLuminanceSource(image)))).text == expected
    }.getOrDefault(false)

    companion object {
        /**
         * Le site de vérification public ([Product.SITE_URL]). Modifiable dans les réglages, par exemple pour la boucle
         * locale (`http://localhost:8080`, docker compose).
         */
        const val DEFAULT_BASE_URL = Product.SITE_URL

        /** Affiché sur le tampon d'aperçu : le vrai identifiant n'est connu qu'une fois le document définitif. */
        private const val PREVIEW_SEAL_ID = "XXXXXXXXXXXX"

        /** Clé d'exemple de l'aperçu : même longueur que la vraie, donc même QR et même cachet. */
        private const val PREVIEW_ACCESS_KEY = "XXXXXXXXXXXXXXXX"
        // Clés des réglages persistants (Settings).
        private const val LANGUAGE = "language"
        private const val BASE_URL = "verificationBase"
        private const val DRAWING = "drawing"
        private const val PUBLISH = "publish"
        private const val RETENTION = "retentionMonths"
        private const val TERMS = "termsAccepted"
        private const val STAMP_SCALE = "stampScale"

        /** Mémorise que l'avertissement « certificat eID dans le PDF » a été lu, pour ne pas le répéter à chaque signature. */
        private const val EID_NOTICE_SEEN = "eidNoticeSeen"
    }
}
