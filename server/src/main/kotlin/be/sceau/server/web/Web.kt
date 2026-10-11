package be.sceau.server.web

import be.sceau.core.Conformity
import be.sceau.core.Product
import be.sceau.core.PublishRequest
import be.sceau.core.SealRef
import be.sceau.core.TimestampDisplay
import be.sceau.core.TrustDisplay
import be.sceau.core.i18n.K
import be.sceau.core.i18n.Tr
import be.sceau.server.AppProperties
import be.sceau.server.SealService
import be.sceau.server.vault.SealVault
import be.sceau.signing.PadesVerifier
import be.sceau.signing.SignatureCheck
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import kotlinx.html.*
import kotlinx.html.stream.createHTML
import kotlinx.serialization.json.Json
import org.springframework.core.annotation.Order
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.http.converter.json.KotlinSerializationJsonHttpMessageConverter
import org.springframework.stereotype.Component
import org.springframework.web.bind.annotation.*
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * API de publication utilisée par l'appli bureau (`SealPublisher`).
 *
 * - Publier est ouvert, sans authentification (décision du 2026-10-11 : l'appli est distribuée au public, un jeton
 *   commun à toutes les copies ne protégerait rien). La limitation de débit et [be.sceau.core.PublicationRules] bornent
 *   les abus ; le corps est plafonné à 64 Ko par Caddy avant même d'atteindre ce contrôleur.
 * - Retirer exige `Authorization: Bearer <code>` : le code de retrait de ce sceau, ou le jeton d'administration
 *   (modération), comparés en temps constant.
 *
 * Les réponses ne portent aucun détail qui aiderait à deviner quels sceaux existent.
 */
@RestController
@RequestMapping("/api/seals")
class SealApi(private val service: SealService, private val props: AppProperties) {

    @PostMapping(consumes = [MediaType.APPLICATION_JSON_VALUE])
    fun publish(@RequestBody req: PublishRequest): ResponseEntity<Unit> = when (service.publish(req)) {
        SealService.PublishResult.CREATED -> ResponseEntity.status(HttpStatus.CREATED).build()
        SealService.PublishResult.ALREADY_PUBLISHED -> ResponseEntity.status(HttpStatus.CONFLICT).build()
        SealService.PublishResult.INVALID -> ResponseEntity.badRequest().build()
    }

    /** 204 si le sceau est retiré ou n'existait pas ; 401 sans code ; 403 si le code ne correspond pas. */
    @DeleteMapping("/{sealId}")
    fun withdraw(@RequestHeader("Authorization", required = false) auth: String?, @PathVariable sealId: String): ResponseEntity<Unit> {
        // Le préfixe « Bearer » est exigé : un en-tête mal formé est refusé plutôt que deviné.
        val secret = auth?.takeIf { it.startsWith(BEARER) }?.removePrefix(BEARER)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build()
        val admin = SealVault.sameSecret(secret, props.adminToken)
        return when (service.withdraw(sealId, secret, admin)) {
            SealService.WithdrawResult.DONE -> ResponseEntity.noContent().build()
            SealService.WithdrawResult.FORBIDDEN -> ResponseEntity.status(HttpStatus.FORBIDDEN).build()
        }
    }

    private companion object {
        const val BEARER = "Bearer "
    }
}

/**
 * Pages publiques, rendues côté serveur en HTML simple : la page derrière le QR s'ouvre sur un téléphone juste
 * après un scan, elle doit donc être légère et immédiate (pas de bundle Wasm, aucun JavaScript).
 */
@RestController
class Pages(
    private val service: SealService,
    private val downloads: DownloadCatalog,
    private val messages: org.springframework.context.MessageSource,
    private val locales: org.springframework.web.servlet.LocaleResolver,
) {
    // Les dates sont affichées à l'heure belge, celle du signataire, quel que soit le fuseau du serveur (UTC en conteneur).
    private val zone = ZoneId.of("Europe/Brussels")

    /** Langues du site, chacune nommée dans sa propre langue ; l'ordre est celui des langues officielles belges. */
    private val LANGUAGES = listOf("fr" to "Français", "nl" to "Nederlands", "de" to "Deutsch", "en" to "English")

    @GetMapping("/", produces = [MediaType.TEXT_HTML_VALUE])
    fun home(req: HttpServletRequest): String = homePage(tr(req), null)

    /**
     * Accueil avec, pour qui ne peut pas scanner le QR (malvoyant, copie papier), un champ où saisir l'identifiant
     * imprimé sur le cachet (WCAG 1.1.1). Formulaire GET sans script : il mène à [lookup], qui redirige vers `/V/<id>`.
     * L'erreur est placée AVANT le formulaire et reliée au champ (`aria-describedby`).
     */
    private fun homePage(t: Texts, error: String?): String = page(t, t(K.WEB_TITLE), titleTag = (error?.let { t(K.WEB_ERROR_PREFIX) + " " } ?: "") + t(K.WEB_TITLE)) {
        p { +t(K.WEB_HOME_INTRO) }
        p { a(t.link("/telecharger")) { +t(K.WEB_HOME_DOWNLOAD) } }
        error?.let { p("error") { id = "id-error"; attributes["role"] = "alert"; +it } }
        form(action = "/V", method = FormMethod.get) {
            // La langue choisie suit la recherche (pas de cookie pour la garder).
            if (t.explicit) input(InputType.hidden, name = SiteLocaleResolver.PARAM) { value = t.language }
            label {
                +t(K.WEB_ID_LABEL)
                input(InputType.text, name = "id") {
                    required = true; maxLength = "60"; autoComplete = "off"
                    attributes["autocapitalize"] = "characters"
                    attributes["aria-describedby"] = if (error != null) "id-help id-error" else "id-help"
                    if (error != null) attributes["aria-invalid"] = "true"
                }
            }
            button(type = ButtonType.submit) { +t(K.WEB_ID_SUBMIT) }
        }
        p("muted") { id = "id-help"; +t(K.WEB_ID_HELP) }
        p { a(t.link("/verifier")) { +t(K.WEB_VERIFY_LINK) } }
    }

    /**
     * `/V?id=…` : cible du formulaire de l'accueil. La référence (identifiant + clé d'accès) est normalisée par core
     * ([SealRef.parse]) ; seule une référence aux caractères sûrs est redirigée, donc la redirection ne peut jamais
     * mener hors du site.
     */
    @GetMapping("/V", "/v", produces = [MediaType.TEXT_HTML_VALUE])
    fun lookup(@RequestParam("id", required = false) id: String?, req: HttpServletRequest, res: HttpServletResponse): Any {
        val ref = id?.let(SealRef::parse)
        if (ref == null) {
            res.status = HttpStatus.BAD_REQUEST.value()
            return homePage(tr(req), tr(req)(K.WEB_ID_INVALID))
        }
        // Redirection relative (303), jamais construite à partir de l'en-tête Host : même un frontal mal configuré ne
        // pourrait envoyer la référence, clé d'accès comprise, vers un autre domaine.
        res.status = HttpStatus.SEE_OTHER.value()
        res.setHeader("Location", "/V/" + SealRef.format(ref.first, ref.second))
        return ""
    }

    /**
     * `/V/<ID>-<CLÉ>` est ce qu'ouvre l'URL en majuscules du QR ; `/v/…` pour qui la tape à la main. Une référence sans
     * clé, ou avec une mauvaise clé, donne la même page 404 qu'un sceau inexistant.
     */
    @GetMapping("/V/{ref}", "/v/{ref}", produces = [MediaType.TEXT_HTML_VALUE])
    fun seal(@PathVariable ref: String, req: HttpServletRequest, res: HttpServletResponse): String {
        val t = tr(req)
        val found = SealRef.parse(ref)?.let { (id, key) -> service.find(id, key) }
        if (found == null) {
            // Inconnu, expiré et retiré se ressemblent : la page ne confirme pas qu'un sceau a jamais existé.
            res.status = HttpStatus.NOT_FOUND.value()
            return page(t, t(K.WEB_NOT_FOUND_TITLE)) {
                p { +t(K.WEB_NOT_FOUND) }
                p { a(t.link("/")) { +t(K.WEB_BACK_HOME) } }
            }
        }
        val s = found.seal
        return page(t, t(K.WEB_SEAL_TITLE, s.sealId)) {
            if (s.demo) p("warning") { +t(K.WEB_SEAL_DEMO) }
            // Dit d'abord ce que les lignes suivantes sont : des déclarations, pas des constats de ce site.
            p { +t(K.WEB_SEAL_DECLARED) }
            dl {
                dt { +t(K.WEB_SEAL_SIGNED_BY) }; dd { strong { +s.signerName } }
                dt { +t(K.WEB_SEAL_MENTION) }; dd { +s.mentionText }
                s.reservationType?.let { type ->
                    dt { +t(K.WEB_SEAL_RESERVATION) }
                    dd { +t(type.labelKey); br; small { +t(K.WEB_SEAL_RESERVATION_NOTE) } }
                }
                dt { +t(K.WEB_SEAL_DATE) }; dd { +format(Instant.parse(s.signedAt), t) }
            }
            p { +t(K.WEB_SEAL_COMPARE) }
            // Avec l'empreinte du document scellé, le lien compare le PDF reçu à ce sceau ; sinon, vérification simple.
            val key = SealRef.parse(ref)?.second
            if (s.documentSha256 != null && key != null) {
                p { a(t.link("/verifier?ref=" + SealRef.format(s.sealId, key))) { +t(K.WEB_SEAL_CHECK_PDF) } }
            } else {
                p { a(t.link("/verifier")) { +t(K.WEB_VERIFY_LINK) } }
            }
            p("muted") { +t(K.WEB_SEAL_KEPT_UNTIL, formatDate(found.expiresAt, t)) }
            // Signalement (usurpation, contenu illicite) : un courriel prérempli plutôt qu'un formulaire, pour que le
            // site ne stocke rien de plus. Champs inspirés de l'art. 16 du DSA, appliqué volontairement.
            p("muted") { a(reportLink(t, s.sealId)) { +t(K.WEB_SEAL_REPORT) } }
        }
    }

    /**
     * Notice de confidentialité (RGPD art. 13) : ce que le site traite, pourquoi, sur quelle base, combien de temps,
     * et à qui s'adresser. Les textes décrivent le fonctionnement réel : toute modification de traitement
     * (journal, cookie, tiers…) doit s'y refléter et dans docs/rgpd.md. Responsable et contact : [Product], seule source.
     */
    /**
     * Page de téléchargement : ce que fait Sceau et ce qu'il n'est pas, les installateurs de la dernière version avec
     * leur empreinte SHA-256 (les installateurs ne sont pas signés par Apple ni Microsoft : l'empreinte est le seul
     * moyen pour le visiteur de vérifier ce qu'il ouvre), le mode d'emploi avec la carte eID, et les fichiers exigés par
     * la LGPL de DSS. Les textes viennent tous d'i18n ; les fichiers, du manifeste ([DownloadCatalog]).
     */
    @GetMapping("/telecharger", produces = [MediaType.TEXT_HTML_VALUE])
    fun download(req: HttpServletRequest): String {
        val t = tr(req)
        val manifest = downloads.current()
        fun files(kinds: Set<String>) = manifest?.files.orEmpty().filter { it.kind in kinds }
        return page(t, t(K.DL_TITLE)) {
            h2 { +t(K.DL_WHAT_TITLE) }; p { +t(K.DL_WHAT_BODY) }
            h2 { +t(K.DL_NOT_TITLE) }; p { +t(K.DL_NOT_BODY) }
            val installers = files(setOf("mac", "windows", "linux"))
            if (manifest == null || installers.isEmpty()) {
                h2 { +t(K.DL_TITLE) }; p { +t(K.DL_FILES_NONE) }
            } else {
                h2 { +t(K.DL_FILES_TITLE, manifest.version) }
                p("warning") { +t(K.DL_UNSIGNED) }
                fileList(t, installers) { f -> t(K.DL_FILE_LINE, t(osLabel(f.kind)), megabytes(f.bytes)) }
                p("muted") { +t(K.DL_ACCEPT); +" "; a(t.link("/conditions")) { +t(K.WEB_FOOTER_LINKS_TERMS) } }
            }
            h2 { +t(K.DL_GUIDE_TITLE) }
            h3 { +t(K.DL_NEED_TITLE) }; p { +t(K.DL_NEED_BODY) }
            listOf(
                K.DL_STEP1_TITLE to K.DL_STEP1_BODY, K.DL_STEP2_TITLE to K.DL_STEP2_BODY, K.DL_STEP3_TITLE to K.DL_STEP3_BODY,
                K.DL_STEP4_TITLE to K.DL_STEP4_BODY, K.DL_STEP5_TITLE to K.DL_STEP5_BODY, K.DL_STEP6_TITLE to K.DL_STEP6_BODY,
            ).forEach { (title, body) ->
                h3 { +t(title) }; p { +t(body) }
                // Avertissement sur le numéro de registre national, juste après l'étape qui signe avec la carte.
                if (title == K.DL_STEP4_TITLE) p("warning") { +t(K.DL_STEP4_WARN) }
            }
            p { +t(K.DL_DEMO) }
            h3 { +t(K.DL_TROUBLE_TITLE) }; p { +t(K.DL_TROUBLE_BODY) }
            h2 { +t(K.DL_LEGAL_TITLE) }; p { +t(K.DL_LEGAL_BODY) }
            files(setOf("lgpl", "dss-source")).takeIf { it.isNotEmpty() }?.let { legal -> fileList(t, legal) { it.name } }
        }
    }

    /** Liste de fichiers téléchargeables, chacun avec son empreinte SHA-256 juste en dessous. */
    private fun DIV.fileList(t: Texts, list: List<DownloadFile>, label: (DownloadFile) -> String) = ul {
        list.forEach { f ->
            li {
                a(DownloadCatalog.PUBLIC_PATH + f.name) { +label(f) }; br
                small { code { +t(K.DL_SHA, f.sha256) } }
            }
        }
    }

    private fun osLabel(kind: String) = when (kind) {
        "mac" -> K.DL_OS_MAC
        "windows" -> K.DL_OS_WINDOWS
        else -> K.DL_OS_LINUX
    }

    /** Taille affichée en Mo, une décimale : assez pour juger d'un téléchargement. */
    private fun megabytes(bytes: Long) = "%.1f".format(Locale.ROOT, bytes / 1_000_000.0)

    /**
     * Conditions d'utilisation et mentions légales (éditeur, licence, absence de garantie, limitation de
     * responsabilité, règles de publication, signalement, droit applicable). Textes proposés par la qualification
     * réglementaire du 2026-10-11 (docs/qualification-reglementaire.md) ; éditeur et contact : [Product], seule source.
     */
    @GetMapping("/conditions", produces = [MediaType.TEXT_HTML_VALUE])
    fun terms(req: HttpServletRequest): String {
        val t = tr(req)
        return page(t, t(K.TERMS_TITLE)) {
            p("muted") { +t(K.TERMS_VERSION, Product.TERMS_DATE) }
            listOf(
                K.TERMS_EDITOR_TITLE to t(K.TERMS_EDITOR_BODY, Product.CONTACT_NAME, Product.CONTACT_EMAIL),
                K.TERMS_LICENCE_TITLE to t(K.TERMS_LICENCE_BODY),
                K.TERMS_WARRANTY_TITLE to t(K.TERMS_WARRANTY_BODY),
                K.TERMS_LIABILITY_TITLE to t(K.TERMS_LIABILITY_BODY),
                K.TERMS_YOURS_TITLE to t(K.TERMS_YOURS_BODY),
                K.TERMS_PUBLISH_TITLE to t(K.TERMS_PUBLISH_BODY),
                K.TERMS_REPORT_TITLE to t(K.TERMS_REPORT_BODY, Product.CONTACT_EMAIL),
                K.TERMS_LAW_TITLE to t(K.TERMS_LAW_BODY),
            ).forEach { (title, body) -> h2 { +t(title) }; p { +body } }
            p { a(t.link("/confidentialite")) { +t(K.WEB_PRIVACY_LINK) } }
        }
    }

    /**
     * `mailto:` prérempli pour signaler une page de sceau ; sujet et corps encodés pour l'URL (RFC 6068). Seul
     * l'identifiant y figure, jamais la clé d'accès : l'administrateur retire un sceau par son identifiant, et la clé
     * n'a pas à voyager par courriel.
     */
    private fun reportLink(t: Texts, sealId: String): String {
        fun enc(s: String) = java.net.URLEncoder.encode(s, Charsets.UTF_8).replace("+", "%20")
        val page = t(K.STAMP_SEAL_ID, sealId)
        return "mailto:${Product.CONTACT_EMAIL}?subject=${enc(t(K.WEB_SEAL_REPORT_SUBJECT, sealId))}&body=${enc(t(K.WEB_SEAL_REPORT_BODY, page))}"
    }

    @GetMapping("/confidentialite", produces = [MediaType.TEXT_HTML_VALUE])
    fun privacy(req: HttpServletRequest): String {
        val t = tr(req)
        return page(t, t(K.PRIVACY_TITLE)) {
            p { +t(K.PRIVACY_CONTROLLER, Product.CONTACT_NAME, Product.CONTACT_EMAIL) }
            listOf(
                K.PRIVACY_SEAL_TITLE to K.PRIVACY_SEAL_BODY,
                K.PRIVACY_PDF_TITLE to K.PRIVACY_PDF_BODY,
                K.PRIVACY_IP_TITLE to K.PRIVACY_IP_BODY,
                K.PRIVACY_HOST_TITLE to K.PRIVACY_HOST_BODY,
                K.PRIVACY_REPORT_TITLE to K.PRIVACY_REPORT_BODY,
                K.PRIVACY_RIGHTS_TITLE to K.PRIVACY_RIGHTS_BODY,
                K.PRIVACY_COMPLAINT_TITLE to K.PRIVACY_COMPLAINT_BODY,
            ).forEach { (title, body) ->
                h2 { +t(title) }
                p { +(if (body == K.PRIVACY_RIGHTS_BODY) t(body, Product.CONTACT_EMAIL) else t(body)) }
            }
            p { a(t.link("/")) { +t(K.WEB_BACK_HOME) } }
        }
    }

    @GetMapping("/verifier", produces = [MediaType.TEXT_HTML_VALUE])
    fun verifyForm(@RequestParam("ref", required = false) ref: String?, req: HttpServletRequest): String =
        verifyPage(tr(req), null, null, ref?.let(SealRef::parse))

    /** Issue de la comparaison d'un PDF déposé avec le document scellé d'un sceau (voir [compare]). */
    private enum class DocumentMatch(val messageKey: String) {
        MATCH(K.VERIFY_MATCH_OK), EXTENDED(K.VERIFY_MATCH_EXTENDED), MISMATCH(K.VERIFY_MATCH_KO),
        NO_FINGERPRINT(K.VERIFY_MATCH_NONE), UNKNOWN_SEAL(K.VERIFY_MATCH_UNKNOWN)
    }

    /**
     * Le PDF déposé est-il le document scellé du sceau [ref] ? Le sceau est relu avec sa clé d'accès (sans elle, rien),
     * puis l'empreinte publiée est comparée au fichier, puis à chacune de ses versions signées
     * (`PadesVerifier.compareDocument`) : « identique » seulement pour le fichier entier ; un document scellé suivi
     * d'ajouts (contre-signature ou modification) est dit tel, avec ses ajouts à examiner.
     */
    private fun compare(ref: Pair<String, String>, bytes: ByteArray, checks: List<SignatureCheck>): DocumentMatch {
        val seal = service.find(ref.first, ref.second)?.seal ?: return DocumentMatch.UNKNOWN_SEAL
        val expected = seal.documentSha256 ?: return DocumentMatch.NO_FINGERPRINT
        return when (PadesVerifier.compareDocument(bytes, checks, expected)) {
            PadesVerifier.DocumentComparison.EXACT -> DocumentMatch.MATCH
            PadesVerifier.DocumentComparison.SEALED_THEN_EXTENDED -> DocumentMatch.EXTENDED
            PadesVerifier.DocumentComparison.DIFFERENT -> DocumentMatch.MISMATCH
        }
    }

    /**
     * Vérifie un PDF signé déposé. Les octets ne vivent qu'en mémoire le temps de la vérification (seuil multipart
     * au-dessus de la taille limite : pas de fichier temporaire) et sont écrasés juste après ; rien n'est stocké ni
     * journalisé, le résultat n'est renvoyé qu'à la personne qui a déposé le fichier.
     */
    @PostMapping("/verifier", produces = [MediaType.TEXT_HTML_VALUE])
    fun verify(
        @RequestParam("pdf") file: MultipartFile,
        @RequestParam("ref", required = false) ref: String?,
        req: HttpServletRequest,
        res: HttpServletResponse,
    ): String {
        val t = tr(req)
        val sealRef = ref?.let(SealRef::parse)
        val bytes = file.bytes
        return try {
            val checks = runCatching { PadesVerifier.verify(bytes) }.getOrNull()
            if (checks == null) {
                res.status = HttpStatus.UNPROCESSABLE_CONTENT.value()
                verifyPage(t, null, t(K.WEB_VERIFY_UNREADABLE), sealRef)
            } else {
                verifyPage(t, checks, null, sealRef, sealRef?.let { compare(it, bytes, checks) })
            }
        } finally {
            bytes.fill(0)
        }
    }

    /** Fichier au-delà de `max-file-size` (application.yaml) : la page explique la limite au lieu d'une erreur brute. */
    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun tooLarge(req: HttpServletRequest, res: HttpServletResponse): String {
        res.status = HttpStatus.CONTENT_TOO_LARGE.value()
        res.contentType = MediaType.TEXT_HTML_VALUE
        return verifyPage(tr(req), null, tr(req)(K.WEB_VERIFY_TOO_LARGE))
    }

    /**
     * Page « Vérifier un PDF signé ». [sealRef] : venue de la page d'un sceau, elle compare aussi le PDF au document
     * scellé de ce sceau ([match]) ; la référence voyage dans un champ caché du formulaire, jamais dans un cookie.
     */
    private fun verifyPage(
        t: Texts,
        checks: List<SignatureCheck>?,
        error: String?,
        sealRef: Pair<String, String>? = null,
        match: DocumentMatch? = null,
    ): String =
        page(t, t(K.WEB_VERIFY_TITLE), titleTag = (error?.let { t(K.WEB_ERROR_PREFIX) + " " } ?: "") + t(K.WEB_VERIFY_TITLE)) {
            p { +t(K.WEB_VERIFY_INTRO) }
            sealRef?.let { p("warning") { +t(K.VERIFY_REF_INTRO, it.first) } }
            // Limite de la portée : intégrité seulement, ni identité garantie ni validation eIDAS.
            p("muted") { +t(K.WEB_VERIFY_SCOPE) }
            // Erreur avant le formulaire (le lecteur d'écran la rencontre d'abord) et reliée au champ fautif.
            error?.let { p("error") { id = "verify-error"; attributes["role"] = "alert"; +it } }
            form(action = t.link("/verifier"), method = FormMethod.post, encType = FormEncType.multipartFormData) {
                label {
                    +t(K.WEB_VERIFY_CHOOSE)
                    input(InputType.file, name = "pdf") {
                        accept = "application/pdf"; required = true
                        if (error != null) { attributes["aria-describedby"] = "verify-error"; attributes["aria-invalid"] = "true" }
                    }
                }
                sealRef?.let { (id, key) -> input(InputType.hidden, name = "ref") { value = SealRef.format(id, key) } }
                button(type = ButtonType.submit) { +t(K.WEB_VERIFY_SUBMIT) }
            }
            checks?.let { list ->
                h2 { +t(K.WEB_VERIFY_RESULTS) }
                // La réponse à la question posée depuis la page du sceau d'abord : est-ce bien le document scellé ?
                if (match != null && sealRef != null) {
                    val cls = when (match) { DocumentMatch.MATCH -> "ok"; DocumentMatch.EXTENDED -> "warning"; DocumentMatch.MISMATCH -> "error"; else -> "muted" }
                    p(cls) { if (match == DocumentMatch.MISMATCH) attributes["role"] = "alert"; +t(match.messageKey, sealRef.first) }
                }
                if (list.isEmpty()) p { +t(K.VERIFY_NONE) }
                // Avant le détail : chaque signature peut être « intacte » alors que le document a été complété après.
                if (PadesVerifier.modifiedAfterLastSignature(list)) p("error") { attributes["role"] = "alert"; +t(K.VERIFY_MODIFIED_AFTER) }
                list.forEach { c ->
                    div("check") {
                        // Intégrité (toujours contrôlée) et origine du certificat (jamais vérifiée ici) sont des
                        // lignes distinctes : le nom n'est jamais présenté comme une identité garantie (voir TrustDisplay).
                        if (c.intact) p("ok") { +t(K.VERIFY_INTACT) } else p("error") { +t(K.VERIFY_BROKEN) }
                        // Normal pour la 1re signature d'un document signé deux fois, mais à dire : elle ne couvre pas la fin.
                        if (c.intact && !c.coversWholeDocument) p("warning") { +t(K.VERIFY_EARLIER_VERSION) }
                        p { +t(K.VERIFY_SIGNER, c.signerName) }
                        p(if (c.trusted) "ok" else "warning") { +t(TrustDisplay.messageKey(c.trusted)) }
                        p("muted") { +t(K.VERIFY_INDICATION, c.indication) }
                        c.signingTime?.let { p { +t(K.VERIFY_DATE, format(it.toInstant(), t)) } }
                        // Date d'une autorité d'horodatage (niveau B-T) : celle qui fait foi, à côté de la date déclarée.
                        // « Certifiée » seulement si le jeton est signé par une autorité épinglée (TimestampDisplay).
                        c.timestampTime?.let {
                            p(if (c.timestampCertified) "ok" else "muted") {
                                +t(TimestampDisplay.messageKey(c.timestampCertified), c.timestampAuthority ?: "?", format(it.toInstant(), t))
                            }
                        }
                        c.reason?.let { p { +t(K.VERIFY_REASON, it) } }
                    }
                }
            }
        }

    /**
     * Gabarit commun. `main` = repère de navigation (WCAG 1.3.1) ; le pied de page identifie le produit : logiciel
     * indépendant, contact (une seule source : [Product]), portée de ce que le site affirme, mention de contrôle de conformité
     * (valeurs de [Conformity], tirées de docs/conformite.md) et confidentialité.
     */
    private fun page(t: Texts, title: String, titleTag: String = title, body: DIV.(Texts) -> Unit): String = "<!doctype html>\n" + createHTML().html {
        lang = t.language
        head {
            meta(charset = "utf-8")
            meta(name = "viewport", content = "width=device-width, initial-scale=1")
            // Les noms des signataires ne doivent pas finir dans les moteurs de recherche.
            meta(name = "robots", content = "noindex, nofollow")
            title { +titleTag }
            link(rel = "stylesheet", href = "/style.css")
        }
        body {
            div("page") {
                // Choix de la langue tout en haut, avant le titre : le visiteur qui ne lit pas la langue affichée doit
                // le trouver d'emblée. Lien vers la même page (« ?lang= » relatif), sans cookie. Chaque nom est écrit
                // dans sa propre langue et balisé comme tel (WCAG 3.1.2).
                header {
                    nav("languages") {
                        attributes["aria-label"] = t(K.WEB_LANGUAGE)
                        LANGUAGES.filter { it.first in Tr.SUPPORTED }.forEach { (code, name) ->
                            if (code == t.language) span { attributes["lang"] = code; attributes["aria-current"] = "true"; +name }
                            else a("?${SiteLocaleResolver.PARAM}=$code") { attributes["lang"] = code; attributes["hreflang"] = code; +name }
                        }
                    }
                }
                main {
                    h1 { +title }
                    div { body(t) }
                }
                footer {
                    p { +t(K.WEB_FOOTER_INDEPENDENT) }
                    p {
                        a(t.link("/telecharger")) { +t(K.WEB_FOOTER_LINKS_DOWNLOAD) }; +" · "
                        a(t.link("/conditions")) { +t(K.WEB_FOOTER_LINKS_TERMS) }
                    }
                    p {
                        +t(K.WEB_FOOTER_CONTACT, Product.CONTACT_NAME); +" "
                        a("mailto:${Product.CONTACT_EMAIL}") { +Product.CONTACT_EMAIL }
                    }
                    p { +t(K.WEB_FOOTER_SCOPE) }
                    p {
                        // Valeurs de Conformity (docs/conformite.md) : changées seulement après un passage réel des agents.
                        val rgpd = Conformity.RGPD_OPEN_HIGH + Conformity.RGPD_OPEN_MEDIUM + Conformity.RGPD_OPEN_MINOR
                        val security = Conformity.SECURITY_OPEN_CRITICAL + Conformity.SECURITY_OPEN_HIGH + Conformity.SECURITY_OPEN_MEDIUM + Conformity.SECURITY_OPEN_MINOR
                        +t(K.WEB_FOOTER_COMPLIANCE, Conformity.MODEL, Conformity.CHECK_DATE, rgpd, security, Conformity.SECURITY_OPEN_CRITICAL + Conformity.SECURITY_OPEN_HIGH)
                    }
                    p { +t(K.WEB_PRIVACY); +" "; a(t.link("/confidentialite")) { +t(K.WEB_PRIVACY_LINK) } }
                }
            }
        }
    }

    // Langue de la requête par le LocaleResolver de Spring (?lang=, puis Accept-Language, puis français : I18n.kt),
    // textes par son MessageSource.
    private fun tr(req: HttpServletRequest) = Texts(messages, locales.resolveLocale(req), SiteLocaleResolver.isExplicit(req))
    private fun locale(t: Texts) = Locale.of(t.language, "BE")
    private fun format(i: Instant, t: Texts) =
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale(t)).withZone(zone).format(i)
    private fun formatDate(i: Instant, t: Texts) =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale(t)).withZone(zone).format(i)
}

/**
 * En-têtes de sécurité sur chaque réponse :
 *  - CSP : seulement notre propre feuille de style, aucun script, aucun cadre : rien de tiers ne peut s'exécuter
 *    ni être chargé ;
 *  - no-referrer : suivre un lien depuis une page de sceau ne dit pas au site suivant quel sceau a été consulté ;
 *  - no-store : les pages de sceau (des noms) ne sont gardées ni dans les caches du navigateur ni dans ceux des proxys ;
 *  - X-Robots-Tag : comme la balise meta, mais aussi pour les réponses non HTML ;
 *  - Permissions-Policy : le site n'a besoin ni de caméra, ni de micro, ni de localisation.
 */
@Component
@Order(10)
class SecurityHeaders : OncePerRequestFilter() {
    override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
        res.setHeader("Content-Security-Policy", "default-src 'none'; style-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'")
        res.setHeader("Referrer-Policy", "no-referrer")
        res.setHeader("X-Content-Type-Options", "nosniff")
        res.setHeader("Cache-Control", "no-store")
        res.setHeader("X-Robots-Tag", "noindex, nofollow")
        res.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()")
        chain.doFilter(req, res)
    }
}

/** kotlinx.serialization pour le JSON du domaine (même encodage que l'appli bureau), valeurs par défaut comprises. */
@Component
class JsonConfig : WebMvcConfigurer {
    override fun configureMessageConverters(builder: HttpMessageConverters.ServerBuilder) {
        builder.withKotlinSerializationJsonConverter(
            KotlinSerializationJsonHttpMessageConverter(Json { encodeDefaults = true; ignoreUnknownKeys = true }),
        )
    }
}
