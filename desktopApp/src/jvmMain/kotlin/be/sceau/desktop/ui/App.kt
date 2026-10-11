package be.sceau.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.Slider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import be.sceau.core.Retention
import be.sceau.core.StampScale
import java.awt.Cursor
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.focusable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.AlertDialog
import be.sceau.core.Conformity
import be.sceau.core.Product
import be.sceau.core.StampPosition
import be.sceau.core.TrustDisplay
import be.sceau.desktop.BuildInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import be.sceau.core.Mention
import be.sceau.core.Placement
import be.sceau.core.ReservationType
import be.sceau.core.i18n.K
import be.sceau.desktop.KeyChoice
import be.sceau.desktop.SealController
import be.sceau.signing.PadesVerifier
import be.sceau.signing.EidCard
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.DateFormat

/**
 * L'unique fenêtre : réglages à gauche (document, mention, armoirie, signature), la page à droite.
 * Chaque texte vient de l'i18n via `c.tr` ; chaque décision vient de [SealController] et de core.
 */
@Composable
fun App(c: SealController) {
    var showAbout by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.width(420.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(c.tr(K.APP_TITLE), style = MaterialTheme.typography.headlineMedium)
                    TextButton(onClick = { showAbout = true }) { Text(c.tr(K.ACTION_ABOUT)) }
                }
                DocumentSection(c)
                HorizontalDivider()
                MentionSection(c)
                HorizontalDivider()
                ArmorialSection(c)
                HorizontalDivider()
                PublicationSection(c)
                HorizontalDivider()
                SignatureSection(c)
                ResultSection(c)
            }
            Box(Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.surfaceVariant)) {
                PagePreview(c)
            }
        }
    }
    c.pinRequest?.let { PinDialog(c) }
    if (c.eidNoticePending) EidNoticeDialog(c)
    if (showAbout) AboutDialog(c) { showAbout = false }
}

/** Les messages d'état (erreur, résultat, progression) sont annoncés par le lecteur d'écran sans prendre le focus. */
private fun Modifier.announced(assertive: Boolean = false): Modifier =
    semantics { liveRegion = if (assertive) LiveRegionMode.Assertive else LiveRegionMode.Polite }

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Hint(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)

@Composable
private fun DocumentSection(c: SealController) {
    SectionTitle(c.tr(K.SECTION_DOCUMENT))
    Button(onClick = { pickFile(c.tr(K.ACTION_OPEN_PDF), "pdf")?.let(c::openDocument) }) { Text(c.tr(K.ACTION_OPEN_PDF)) }
    c.documentName?.let { Text(c.tr(K.DOCUMENT_PAGES, it, c.pages.size)) }
    if (c.existingSignatures > 0) Hint(c.tr(K.DOCUMENT_ALREADY_SIGNED, c.existingSignatures))
}

@Composable
private fun MentionSection(c: SealController) {
    SectionTitle(c.tr(K.SECTION_MENTION))
    Text(c.tr(K.FIELD_MENTION))
    Mention.entries.forEach { m ->
        Choice(selected = c.mention == m, label = c.tr(m.labelKey)) { c.selectMention(m) }
    }
    if (c.mention == Mention.CUSTOM) {
        OutlinedTextField(c.customText, { c.customText = it }, Modifier.fillMaxWidth(), label = { Text(c.tr(K.FIELD_CUSTOM_TEXT)) }, singleLine = true)
    }
    if (!c.reservationsEnabled) {
        Hint(c.tr(K.HELP_RESERVATIONS_FORBIDDEN))
    } else {
        Text(c.tr(K.FIELD_RESERVATION_TYPE))
        if (c.noReservationAllowed) Choice(c.reservationType == null, c.tr(K.RESERVATION_NONE)) { c.reservationType = null }
        c.mention.allowedReservationTypes.sortedBy { it.ordinal }.forEach { type ->
            Choice(c.reservationType == type, c.tr(type.labelKey)) { c.reservationType = type }
        }
        c.reservationType?.let { type ->
            Hint(c.tr(helpKey(type)))
            OutlinedTextField(
                c.reservations, { c.reservations = it }, Modifier.fillMaxWidth().height(120.dp),
                label = { Text(c.tr(K.FIELD_RESERVATIONS)) },
            )
            Hint(c.tr(K.HELP_RESERVATION_VISIBLE))
            Hint(c.tr(K.HELP_MANDATORY_LAW))
        }
    }
    c.intent.problems().firstOrNull()?.let { Hint(c.tr(it.messageKey), MaterialTheme.colorScheme.error) }
}

private fun helpKey(type: ReservationType) = when (type) {
    ReservationType.RIGHTS -> K.HELP_RESERVATION_RIGHTS
    ReservationType.SUSPENSIVE_CONDITION -> K.HELP_RESERVATION_CONDITION
    ReservationType.CLAUSE_REFUSAL -> K.HELP_RESERVATION_COUNTER_OFFER
}

@Composable
private fun ArmorialSection(c: SealController) {
    SectionTitle(c.tr(K.SECTION_ARMORIAL))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        c.armorialPreview?.let {
            // Plus proche voisin : le QR doit apparaître exactement comme il sera imprimé, sans lissage.
            Image(it.toComposeImageBitmap(), null, Modifier.size(120.dp), filterQuality = FilterQuality.None)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { pickFile(c.tr(K.ACTION_CHOOSE_DRAWING), "png", "jpg", "jpeg")?.let { c.chooseDrawing(it) } }) {
                Text(c.tr(K.ACTION_CHOOSE_DRAWING))
            }
            if (c.drawing != null) TextButton(onClick = { c.chooseDrawing(null) }) { Text(c.tr(K.ACTION_REMOVE_DRAWING)) }
        }
    }
    Hint(c.tr(K.ARMORIAL_RIGHTS_WARNING))
    when {
        c.drawing == null -> Hint(c.tr(K.ARMORIAL_NONE))
        c.armorialReadable -> Hint(c.tr(K.ARMORIAL_READABLE))
        else -> Hint(c.tr(K.ARMORIAL_UNREADABLE), MaterialTheme.colorScheme.error)
    }
}

/** Adresse du site de vérification, publication (opt-in), jeton (trousseau) et durée de conservation. */
@Composable
private fun PublicationSection(c: SealController) {
    SectionTitle(c.tr(K.SECTION_PUBLICATION))
    OutlinedTextField(
        c.verificationBase, c::updateVerificationBase, Modifier.fillMaxWidth(),
        label = { Text(c.tr(K.FIELD_VERIFICATION_BASE)) }, singleLine = true,
    )
    Hint(c.tr(K.HELP_VERIFICATION_BASE))
    // Toute la ligne est la case : le texte est cliquable et sert de nom accessible (comme `Choice` pour les radios).
    Row(
        Modifier.toggleable(c.publishEnabled, role = Role.Checkbox, onValueChange = c::enablePublishing).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Checkbox(c.publishEnabled, onCheckedChange = null)
        Spacer(Modifier.width(6.dp))
        Text(c.tr(K.PUBLISH_ENABLE))
    }
    if (c.publishEnabled) {
        Hint(c.tr(K.PUBLISH_HELP))
        // Avant de publier : ce qui devient public, que rien n'est vérifié, et l'interdiction de publier pour autrui.
        Hint(c.tr(K.PUBLISH_WARNING), MaterialTheme.colorScheme.error)
        Row(
            Modifier.toggleable(c.termsAccepted, role = Role.Checkbox, onValueChange = c::acceptTerms).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Checkbox(c.termsAccepted, onCheckedChange = null)
            Spacer(Modifier.width(6.dp))
            Text(c.tr(K.PUBLISH_ACCEPT_TERMS, be.sceau.core.Product.SITE_URL + "/conditions"))
        }
        Text(c.tr(K.PUBLISH_RETENTION))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Retention.CHOICES.forEach { m -> Choice(c.retentionMonths == m, c.tr(K.PUBLISH_RETENTION_MONTHS, m)) { c.setRetention(m) } }
        }
    }
}

/** Durées proposées : de la lettre (1 mois) au contrat (10 ans, délai de prescription contractuelle). */

@Composable
private fun SignatureSection(c: SealController) {
    SectionTitle(c.tr(K.SECTION_SIGNATURE))
    Choice(c.keyChoice == KeyChoice.EID, c.tr(K.KEY_EID)) { c.keyChoice = KeyChoice.EID }
    if (c.keyChoice == KeyChoice.EID && !EidCard.isMiddlewareInstalled()) Hint(c.tr(K.ERROR_NO_MIDDLEWARE), MaterialTheme.colorScheme.error)
    Choice(c.keyChoice == KeyChoice.DEMO, c.tr(K.KEY_DEMO)) { c.keyChoice = KeyChoice.DEMO }
    if (c.keyChoice == KeyChoice.DEMO) Hint(c.tr(K.DEMO_WARNING), MaterialTheme.colorScheme.error)
    // Mention courte permanente : le détail s'affiche avant la première signature (EidNoticeDialog).
    if (c.keyChoice == KeyChoice.EID) Hint(c.tr(K.EID_NOTICE_SHORT))

    Text(c.tr(K.FIELD_LANGUAGE))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Chaque langue nommée dans sa propre langue ; seules celles dont les textes existent (i18n/) sont proposées.
        listOf("fr" to "Français", "nl" to "Nederlands", "de" to "Deutsch", "en" to "English")
            .filter { it.first in be.sceau.core.i18n.Tr.SUPPORTED }.forEach { (code, name) ->
            Choice(c.tr.language == code, name) { c.setLanguage(code) }
        }
    }

    val blocking = c.blockingReason()
    if (c.localBaseWarning) Hint(c.tr(K.WARNING_LOCAL_BASE), MaterialTheme.colorScheme.error)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(enabled = blocking == null && !c.busy, onClick = { c.sign { suggested -> saveFile(c.tr(K.SAVE_TITLE), suggested) } }) {
            Text(c.tr(K.ACTION_SIGN))
        }
        OutlinedButton(onClick = { pickFile(c.tr(K.ACTION_VERIFY_PDF), "pdf")?.let(c::verify) }) { Text(c.tr(K.ACTION_VERIFY_PDF)) }
    }
    if (c.busy) Row(Modifier.announced(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Hint(c.tr(K.SIGNING_IN_PROGRESS))
    }
    if (blocking != null && c.pdf != null) Hint(blocking, MaterialTheme.colorScheme.error)
    c.error?.let { Text(it, Modifier.announced(assertive = true), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ResultSection(c: SealController) {
    c.lastResult?.let { result ->
        Card(Modifier.fillMaxWidth().announced()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(c.tr(K.RESULT_SIGNED, result.record.sealId), fontWeight = FontWeight.SemiBold)
                c.signedFile?.let { file ->
                    Hint(c.tr(K.RESULT_SAVED, file.name))
                    TextButton(onClick = { java.awt.Desktop.getDesktop().open(file) }) { Text(c.tr(K.RESULT_OPEN)) }
                }
                c.publishMessage?.let { Hint(it) }
                if (c.workflowRecordPublished()) TextButton(onClick = c::withdrawLast) { Text(c.tr(K.WITHDRAW_ACTION)) }
            }
        }
    }
    c.checks?.let { checks ->
        val modifiedAfter = PadesVerifier.modifiedAfterLastSignature(checks)
        Card(Modifier.fillMaxWidth().announced(assertive = modifiedAfter || checks.any { !it.intact })) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(c.tr(K.VERIFY_TITLE), fontWeight = FontWeight.SemiBold)
                if (checks.isEmpty()) Text(c.tr(K.VERIFY_NONE))
                // Avant le détail des signatures : chacune peut être « intacte » alors que le document a été complété.
                if (modifiedAfter) Text(c.tr(K.VERIFY_MODIFIED_AFTER), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                val dateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, java.util.Locale.of(c.tr.language, "BE"))
                checks.forEach { check ->
                    // Deux informations distinctes : l'intégrité (toujours contrôlée) et l'origine du certificat (jamais vérifiée ici).
                    if (check.intact) Text(c.tr(K.VERIFY_INTACT))
                    else Text(c.tr(K.VERIFY_BROKEN), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                    // Normal pour la 1re signature d'un document signé deux fois, mais à dire : elle ne couvre pas la fin.
                    if (check.intact && !check.coversWholeDocument) Hint(c.tr(K.VERIFY_EARLIER_VERSION))
                    Hint(c.tr(K.VERIFY_SIGNER, check.signerName))
                    // « Reconnu » en ton neutre ; « non vérifié » en couleur d'alerte.
                    Hint(c.tr(TrustDisplay.messageKey(check.trusted)), if (check.trusted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                    Hint(c.tr(K.VERIFY_INDICATION, check.indication))
                    check.signingTime?.let { Hint(c.tr(K.VERIFY_DATE, dateFormat.format(it))) }
                    // Date d'une autorité d'horodatage (niveau B-T) : celle qui fait foi, à côté de la date déclarée.
                    // « Certifiée » seulement si le jeton est signé par une autorité épinglée (core TimestampDisplay).
                    check.timestampTime?.let {
                        Hint(c.tr(be.sceau.core.TimestampDisplay.messageKey(check.timestampCertified), check.timestampAuthority ?: "?", dateFormat.format(it)))
                    }
                    check.reason?.let { Hint(c.tr(K.VERIFY_REASON, it)) }
                }
            }
        }
    }
}

/**
 * La page, mise à l'échelle, avec le tampon dessiné là où il sera signé. Un clic déplace le tampon : la position
 * du clic est passée dans les coordonnées de l'image *affichée*, que [Placement] convertit en points PDF.
 */
@Composable
private fun PagePreview(c: SealController) {
    val page = c.pagePreview
    if (page == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(c.tr(K.PREVIEW_EMPTY)) }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Le triangle seul se lirait « triangle noir pointant vers la gauche » : le nom accessible est explicite.
            val previous = c.tr(K.PREVIEW_PREVIOUS)
            val next = c.tr(K.PREVIEW_NEXT)
            TextButton(enabled = c.pageIndex > 0, onClick = { c.showPage(c.pageIndex - 1) }, modifier = Modifier.semantics { contentDescription = previous }) { Text("◀") }
            Text(c.tr(K.PREVIEW_PAGE, c.pageIndex + 1, c.pages.size), Modifier.announced())
            TextButton(enabled = c.pageIndex < c.pages.lastIndex, onClick = { c.showPage(c.pageIndex + 1) }, modifier = Modifier.semantics { contentDescription = next }) { Text("▶") }
            Spacer(Modifier.width(16.dp))
            Hint(c.tr(K.PREVIEW_CLICK_TO_PLACE))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(c.tr(K.POSITION_TITLE))
            StampPosition.entries.forEach { position ->
                OutlinedButton(onClick = { c.placeAt(position) }) { Text(c.tr(position.labelKey)) }
            }
        }
        StampSizeSlider(c)
        // La même description que celle lue par le lecteur d'écran, aussi en clair, et annoncée à chaque déplacement.
        c.stampDescription()?.let { Text(it, Modifier.announced(), style = MaterialTheme.typography.bodyMedium) }
        Hint(c.tr(K.PREVIEW_KEYBOARD_HINT))
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
            val density = LocalDensity.current
            val ratio = page.width.toFloat() / page.height
            val maxW = constraints.maxWidth.toFloat()
            val maxH = constraints.maxHeight.toFloat()
            val (wPx, hPx) = if (maxW / maxH > ratio) Pair(maxH * ratio, maxH) else Pair(maxW, maxW / ratio)
            val bitmap = remember(page) { page.toComposeImageBitmap() }
            val stamp = remember(c.armorialPreview, c.mention, c.customText, c.reservations, c.tr) { c.stampPreview()?.toComposeImageBitmap() }
            Box(
                Modifier.size(with(density) { wPx.toDp() }, with(density) { hPx.toDp() })
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline))
                    .pointerInput(c.pageIndex, wPx, hPx) { detectTapGestures { o -> c.placeStamp(o.x, o.y, wPx, hPx) } },
            ) {
                Image(bitmap, c.pageDescription(), Modifier.fillMaxSize())
                val rect = c.stampRect
                val pageSize = c.pages.getOrNull(c.pageIndex)
                if (rect != null && pageSize != null && rect.pageIndex == c.pageIndex) {
                    val (l, t, w, h) = Placement.toPreview(rect, pageSize, wPx, hPx)
                    var focused by remember { mutableStateOf(false) }
                    val description = c.stampDescription().orEmpty()
                    Box(
                        Modifier.offset(with(density) { l.toDp() }, with(density) { t.toDp() })
                            .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                            // Épaissi au focus : l'indicateur de focus Material, discret, ne se verrait pas sur la page.
                            .border(BorderStroke(if (focused) 4.dp else 2.dp, STAMP_FRAME))
                            .semantics { contentDescription = description }
                            .onKeyEvent { event -> moveStampOnArrow(c, event) }
                            .onFocusChanged { focused = it.isFocused }
                            .focusable(),
                    ) {
                        stamp?.let { Image(it, null, Modifier.fillMaxSize(), alpha = 0.9f) }
                        CornerHandle(c, cornerX = l + w, cornerY = t + h, previewW = wPx, previewH = hPx, modifier = Modifier.align(Alignment.BottomEnd))
                    }
                }
            }
        }
    }
}

/**
 * Couleur du cadre et de la poignée du cachet : fixe, indépendante du thème, parce qu'elle se superpose à la page
 * PDF, qui reste blanche en mode sombre. #6750A4 sur blanc = 6,44:1 (WCAG 1.4.11 exige 3:1) ; le `primary` clair
 * du thème sombre (#D0BCFF) n'y ferait que 1,70:1.
 */
private val STAMP_FRAME = Color(0xFF6750A4)

/** Flèches (Maj = grand pas) sur le cadre focalisé : alternative au clic pour placer le cachet (WCAG 2.1.1). */
private fun moveStampOnArrow(c: SealController, event: androidx.compose.ui.input.key.KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val (right, up) = when (event.key) {
        Key.DirectionLeft -> -1 to 0
        Key.DirectionRight -> 1 to 0
        Key.DirectionUp -> 0 to 1
        Key.DirectionDown -> 0 to -1
        else -> return false
    }
    c.moveStamp(right, up, event.isShiftPressed)
    return true
}

/**
 * Curseur de taille du cachet, de [StampScale.MIN] à l'échelle maximale que la page permet, par pas de
 * [StampScale.STEP] : les valeurs retombent sur des pourcentages ronds.
 */
@Composable
private fun StampSizeSlider(c: SealController) {
    val max = c.maxStampScale
    val steps = (((max - StampScale.MIN) / StampScale.STEP).roundToInt() - 1).coerceAtLeast(0)
    Row(Modifier.width(420.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(c.tr(K.STAMP_SIZE))
        val sliderName = c.tr(K.STAMP_SIZE)
        Slider(
            value = c.stampScale.coerceIn(StampScale.MIN, max),
            onValueChange = c::resizeStamp,
            valueRange = StampScale.MIN..max,
            steps = steps,
            modifier = Modifier.weight(1f).semantics { contentDescription = sliderName },
        )
        Text(c.tr(K.STAMP_SIZE_PERCENT, (c.stampScale * 100).roundToInt()))
    }
}

/**
 * Poignée du coin bas-droit du cadre : la tirer redimensionne le cachet, le coin haut-gauche restant fixe
 * (règle dans core `Placement.resizedByCorner`). La position du coin est suivie en coordonnées de l'aperçu,
 * en cumulant les déplacements depuis le début du geste.
 */
@Composable
private fun CornerHandle(c: SealController, cornerX: Float, cornerY: Float, previewW: Float, previewH: Float, modifier: Modifier) {
    val start = rememberUpdatedState(Offset(cornerX, cornerY))
    var dragged by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier.size(14.dp)
            .background(STAMP_FRAME)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.SE_RESIZE_CURSOR)))
            .pointerInput(previewW, previewH) {
                detectDragGestures(onDragStart = { dragged = start.value }) { change, amount ->
                    change.consume()
                    dragged += amount
                    c.dragStampCorner(dragged.x, dragged.y, previewW, previewH)
                }
            },
    )
}

/**
 * Les PIN de la carte eID belge comptent de 4 à 12 chiffres : le champ n'accepte pas plus de [PIN_MAX_DIGITS]
 * chiffres, et la validation n'est possible qu'à partir de [PIN_MIN_DIGITS]. Un PIN trop court envoyé à la carte
 * compterait comme un essai raté (trois essais ratés la bloquent).
 */
private const val PIN_MIN_DIGITS = 4
private const val PIN_MAX_DIGITS = 12

/**
 * Saisie du PIN de la carte eID. Limite connue : un champ de texte Compose garde le PIN dans une String immuable
 * jusqu'au passage du ramasse-miettes ; il n'est jamais journalisé ni stocké, et le champ est vidé dès la fermeture
 * de la boîte de dialogue.
 */
@Composable
private fun PinDialog(c: SealController) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    fun cancel() { pin = ""; c.answerPin(null) }
    fun confirm() { if (pin.length >= PIN_MIN_DIGITS) { val p = pin.toCharArray(); pin = ""; c.answerPin(p) } }
    // Focus directement dans le champ : au clavier ou au lecteur d'écran, on tape le PIN sans chercher le champ.
    LaunchedEffect(Unit) { focus.requestFocus() }
    DialogWindow(
        onCloseRequest = ::cancel,
        title = c.tr(K.PIN_TITLE),
        state = rememberDialogState(width = 420.dp, height = 300.dp),
        // Échap annule, comme dans toute boîte de dialogue ; Entrée valide (voir aussi keyboardActions du champ).
        onPreviewKeyEvent = { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { cancel(); true } else false },
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(c.tr(K.PIN_PROMPT))
            OutlinedTextField(
                pin, { v -> pin = v.filter(Char::isDigit).take(PIN_MAX_DIGITS) }, Modifier.focusRequester(focus), singleLine = true,
                label = { Text(c.tr(K.FIELD_PIN)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
            Hint(c.tr(K.PIN_WARNING), MaterialTheme.colorScheme.error)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = pin.length >= PIN_MIN_DIGITS, onClick = ::confirm) { Text(c.tr(K.ACTION_CONFIRM_PIN)) }
                TextButton(onClick = ::cancel) { Text(c.tr(K.ACTION_CANCEL)) }
            }
        }
    }
}

/**
 * Avertissement avant la première signature avec la carte eID : le certificat de signature, avec le numéro de
 * registre national qu'il contient (à confirmer sur une vraie carte), est embarqué dans le PDF. Boîte de dialogue
 * modale intégrée à la fenêtre : le lecteur d'écran la lit d'emblée, et « Annuler » ne signe rien.
 */
@Composable
private fun EidNoticeDialog(c: SealController) {
    AlertDialog(
        onDismissRequest = c::dismissEidNotice,
        title = { Text(c.tr(K.EID_NOTICE_TITLE)) },
        text = { Text(c.tr(K.EID_NOTICE_BODY)) },
        confirmButton = { Button(onClick = c::confirmEidNotice) { Text(c.tr(K.EID_NOTICE_CONTINUE)) } },
        dismissButton = { TextButton(onClick = c::dismissEidNotice) { Text(c.tr(K.ACTION_CANCEL)) } },
    )
}

/** Où le registre local est écrit (SealRegistry.default, selon le système) : dit à l'utilisateur, par transparence. */
private val REGISTRY_PATH: String = be.sceau.desktop.SealRegistry.defaultFile().path

/**
 * Écran « À propos » : version, ce que valent la signature et la vérification, réseau et données, contact, licences,
 * contrôle de conformité. Le texte vient de l'i18n ; la version de [BuildInfo], le contact de [Product] et le
 * contrôle de [Conformity] : aucune valeur n'est écrite ici.
 */
@Composable
private fun AboutDialog(c: SealController, onClose: () -> Unit) {
    var showLicenses by remember { mutableStateOf(false) }
    DialogWindow(onCloseRequest = onClose, title = c.tr(K.ABOUT_TITLE), state = rememberDialogState(width = 640.dp, height = 760.dp)) {
        SelectionContainer {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(c.tr(K.ABOUT_VERSION, BuildInfo.VERSION), style = MaterialTheme.typography.headlineSmall)
                Text(c.tr(K.ABOUT_INTRO))
                Text(c.tr(K.ABOUT_INDEPENDENT), fontWeight = FontWeight.SemiBold)
                SectionTitle(c.tr(K.ABOUT_VALUE_TITLE))
                Text(c.tr(K.ABOUT_VALUE_EID))
                Text(c.tr(K.ABOUT_VALUE_DATE))
                Text(c.tr(K.ABOUT_VALUE_DEMO))
                SectionTitle(c.tr(K.ABOUT_CHECK_TITLE))
                Text(c.tr(K.ABOUT_CHECK_INTEGRITY))
                Text(c.tr(K.ABOUT_CHECK_TRUST))
                SectionTitle(c.tr(K.ABOUT_NETWORK_TITLE))
                Text(c.tr(K.ABOUT_NETWORK_PUBLISH))
                Text(c.tr(K.ABOUT_NETWORK_VERIFY))
                Text(c.tr(K.ABOUT_DATA_CERT))
                Text(c.tr(K.ABOUT_DATA_REGISTRY, REGISTRY_PATH))
                Text(c.tr(K.ABOUT_LOCAL_QR))
                HorizontalDivider()
                Text(c.tr(K.ABOUT_CONTACT, Product.CONTACT_NAME, Product.CONTACT_EMAIL))
                Text(c.tr(K.ABOUT_LICENSE, Product.LICENSE_SPDX))
                Text(
                    c.tr(
                        K.ABOUT_CONFORMITY, Conformity.MODEL, Conformity.CHECK_DATE,
                        Conformity.RGPD_OPEN_HIGH, Conformity.RGPD_OPEN_MEDIUM, Conformity.RGPD_OPEN_MINOR,
                        Conformity.SECURITY_OPEN_CRITICAL, Conformity.SECURITY_OPEN_HIGH, Conformity.SECURITY_OPEN_MEDIUM, Conformity.SECURITY_OPEN_MINOR,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showLicenses = true }) { Text(c.tr(K.ABOUT_LICENSES_ACTION)) }
                    Button(onClick = onClose) { Text(c.tr(K.ACTION_CLOSE)) }
                }
            }
        }
    }
    if (showLicenses) LicensesDialog(c) { showLicenses = false }
}

/** Les textes de licence livrés dans l'appli (ressources `licenses/`, copiées depuis la racine du dépôt par le build). */
private val LICENSE_FILES = listOf(
    K.LICENSES_PROJECT to "licenses/LICENSE.txt",
    K.LICENSES_THIRD_PARTY to "licenses/THIRD-PARTY-NOTICES.md",
    K.LICENSES_LGPL to "licenses/LGPL-2.1.txt",
)

@Composable
private fun LicensesDialog(c: SealController, onClose: () -> Unit) {
    var selected by remember { mutableStateOf(0) }
    val text = remember(selected, c.tr) {
        object {}.javaClass.classLoader.getResourceAsStream(LICENSE_FILES[selected].second)?.use { it.readBytes().decodeToString() }
            ?: c.tr(K.LICENSES_MISSING)
    }
    DialogWindow(onCloseRequest = onClose, title = c.tr(K.LICENSES_TITLE), state = rememberDialogState(width = 760.dp, height = 720.dp)) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LICENSE_FILES.forEachIndexed { i, (label, _) -> Choice(selected == i, c.tr(label)) { selected = i } }
                Spacer(Modifier.weight(1f))
                Button(onClick = onClose) { Text(c.tr(K.ACTION_CLOSE)) }
            }
            SelectionContainer(Modifier.weight(1f)) {
                Text(text, Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Choice(selected: Boolean, label: String, onSelect: () -> Unit) {
    Row(
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

/** Panneau d'ouverture natif de macOS (java.awt.FileDialog), filtré par extension. */
private fun pickFile(title: String, vararg extensions: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.setFilenameFilter { _, name -> extensions.any { name.lowercase().endsWith(".$it") } }
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}

/** Panneau d'enregistrement natif ; ajoute « .pdf » si l'utilisateur l'a retiré du nom. */
private fun saveFile(title: String, suggested: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = suggested
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, if (it.lowercase().endsWith(".pdf")) it else "$it.pdf") }
}
