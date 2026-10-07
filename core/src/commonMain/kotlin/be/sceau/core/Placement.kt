package be.sceau.core

/** Taille d'une page en points PDF (1/72 de pouce), telle que déclarée par la crop box de la page. */
data class PageSize(val widthPt: Float, val heightPt: Float)

/**
 * Emplacement du tampon, dans l'espace utilisateur PDF : origine en *bas* à gauche de la page, unité = point.
 * [pageIndex] commence à 0.
 */
data class StampRect(val pageIndex: Int, val xPt: Float, val yPt: Float, val widthPt: Float, val heightPt: Float)

/**
 * Convertit un clic sur l'aperçu de la page en rectangle du tampon.
 *
 * Le piège évité : les images à l'écran ont leur origine en *haut* à gauche, y vers le bas ; les pages PDF en
 * *bas* à gauche, y vers le haut. S'y tromper met le tampon en miroir vertical. Le clic désigne le centre du
 * tampon, et le tampon reste entièrement dans la page.
 *
 * Limite connue : les pages avec un attribut /Rotate sont affichées tournées ; la conversion suppose une rotation 0.
 */
object Placement {
    /**
     * Taille de référence (échelle 1) : ~7 x 2,8 cm, la place du QR (carré, toute la hauteur) et de six courtes
     * lignes de texte à ~7 pt. Le signataire l'agrandit ou la réduit avec [StampScale] ; les proportions ne changent pas.
     */
    const val STAMP_WIDTH_PT = 200f
    const val STAMP_HEIGHT_PT = 80f

    /** Marge de la position par défaut : 36 pt = 1/2 pouce, marge usuelle d'un document : le tampon ne colle pas au bord. */
    private const val DEFAULT_MARGIN_PT = 36f

    fun fromPreviewClick(
        pageIndex: Int,
        clickX: Float,
        clickY: Float,
        previewWidth: Float,
        previewHeight: Float,
        page: PageSize,
        scale: Float = StampScale.DEFAULT,
    ): StampRect {
        val s = StampScale.clamp(scale, page)
        val stampWidth = STAMP_WIDTH_PT * s
        val stampHeight = STAMP_HEIGHT_PT * s
        val centerX = clickX / previewWidth * page.widthPt
        val centerYFromTop = clickY / previewHeight * page.heightPt
        val x = (centerX - stampWidth / 2).coerceIn(0f, (page.widthPt - stampWidth).coerceAtLeast(0f))
        val yFromTop = (centerYFromTop - stampHeight / 2).coerceIn(0f, (page.heightPt - stampHeight).coerceAtLeast(0f))
        return StampRect(pageIndex, x, page.heightPt - yFromTop - stampHeight, stampWidth, stampHeight)
    }

    /** Position par défaut quand l'utilisateur ne clique pas : en bas à droite de la page, marges de [DEFAULT_MARGIN_PT]. */
    fun defaultFor(pageIndex: Int, page: PageSize, scale: Float = StampScale.DEFAULT): StampRect {
        val s = StampScale.clamp(scale, page)
        val w = STAMP_WIDTH_PT * s
        val h = STAMP_HEIGHT_PT * s
        val margin = DEFAULT_MARGIN_PT
        return StampRect(
            pageIndex,
            (page.widthPt - w - margin).coerceAtLeast(0f),
            margin.coerceAtMost((page.heightPt - h).coerceAtLeast(0f)),
            w,
            h,
        )
    }

    /**
     * Pas d'une pression de flèche : 5 pt (~1,8 mm) pour ajuster finement, 36 pt (la marge usuelle, 1/2 pouce) avec
     * Maj pour traverser la page en quelques pressions. Exprimé en points PDF, pas en pixels d'écran : le pas ne
     * dépend ni du zoom de l'aperçu ni de la taille de la fenêtre.
     */
    fun keyStepPt(large: Boolean): Float = if (large) DEFAULT_MARGIN_PT else FINE_STEP_PT
    private const val FINE_STEP_PT = 5f

    /**
     * Déplace le tampon de ([rightPt], [upPt]) points (espace PDF : vers la droite, vers le haut), sans jamais le
     * laisser sortir de la page : alternative au clavier du clic sur l'aperçu (WCAG 2.1.1).
     */
    fun moved(rect: StampRect, page: PageSize, rightPt: Float, upPt: Float): StampRect =
        keepInside(rect.copy(xPt = rect.xPt + rightPt, yPt = rect.yPt + upPt), page)

    /** Les quatre coins proposés comme positions prédéfinies, utilisables sans souris. */
    fun atPosition(pageIndex: Int, page: PageSize, scale: Float, position: StampPosition): StampRect {
        val base = defaultFor(pageIndex, page, scale) // bas droite
        val margin = DEFAULT_MARGIN_PT
        val left = margin.coerceAtMost((page.widthPt - base.widthPt).coerceAtLeast(0f))
        val top = (page.heightPt - base.heightPt - margin).coerceAtLeast(0f)
        return when (position) {
            StampPosition.BOTTOM_RIGHT -> base
            StampPosition.BOTTOM_LEFT -> base.copy(xPt = left)
            StampPosition.TOP_RIGHT -> base.copy(yPt = top)
            StampPosition.TOP_LEFT -> base.copy(xPt = left, yPt = top)
        }
    }

    /**
     * Où se trouve le tampon, pour le dire à voix haute ou par écrit : la page est découpée en tiers dans chaque
     * sens et la zone est celle du **centre** du tampon.
     */
    fun zoneOf(rect: StampRect, page: PageSize): PageZone {
        val cx = (rect.xPt + rect.widthPt / 2) / page.widthPt
        val cyFromTop = 1f - (rect.yPt + rect.heightPt / 2) / page.heightPt
        fun third(v: Float) = if (v < 1f / 3) 0 else if (v < 2f / 3) 1 else 2
        return PageZone.entries[third(cyFromTop) * 3 + third(cx)]
    }

    /** Échelle d'un tampon déjà placé (sa largeur rapportée à la largeur de référence). */
    fun scaleOf(rect: StampRect): Float = rect.widthPt / STAMP_WIDTH_PT

    /**
     * Nouvelle taille choisie au curseur : le tampon grandit ou rétrécit **autour de son centre** (il ne « saute »
     * pas), puis est ramené dans la page s'il en dépasse.
     */
    fun resized(rect: StampRect, page: PageSize, scale: Float): StampRect {
        val s = StampScale.clamp(scale, page)
        val w = STAMP_WIDTH_PT * s
        val h = STAMP_HEIGHT_PT * s
        val cx = rect.xPt + rect.widthPt / 2
        val cy = rect.yPt + rect.heightPt / 2
        return keepInside(rect.copy(xPt = cx - w / 2, yPt = cy - h / 2, widthPt = w, heightPt = h), page)
    }

    /**
     * Coin bas-droit tiré jusqu'au point (x, y) de l'aperçu : le coin **opposé** (haut-gauche) reste fixe, comme
     * dans tout logiciel de dessin. Les proportions sont verrouillées : l'échelle est la moyenne des échelles
     * horizontale et verticale demandées, pour que le cachet suive la souris dans les deux directions.
     */
    fun resizedByCorner(rect: StampRect, page: PageSize, previewWidth: Float, previewHeight: Float, x: Float, y: Float): StampRect {
        val left = rect.xPt
        val top = topOffsetPt(rect, page)
        val wantedW = x / previewWidth * page.widthPt - left
        val wantedH = y / previewHeight * page.heightPt - top
        val s = StampScale.clamp((wantedW / STAMP_WIDTH_PT + wantedH / STAMP_HEIGHT_PT) / 2, page)
        val w = STAMP_WIDTH_PT * s
        val h = STAMP_HEIGHT_PT * s
        return keepInside(rect.copy(yPt = page.heightPt - top - h, widthPt = w, heightPt = h), page)
    }

    /** Ramène un rectangle entièrement dans la page (il y tient toujours : voir [StampScale.maxFor]). */
    private fun keepInside(r: StampRect, page: PageSize): StampRect = r.copy(
        xPt = r.xPt.coerceIn(0f, (page.widthPt - r.widthPt).coerceAtLeast(0f)),
        yPt = r.yPt.coerceIn(0f, (page.heightPt - r.heightPt).coerceAtLeast(0f)),
    )

    /**
     * Distance du haut de la page au haut du tampon. DSS positionne les signatures visibles depuis le coin
     * haut-gauche de la page (contrairement à l'espace utilisateur PDF) : lui passer [StampRect.yPt] tel quel
     * retournerait le tampon.
     */
    fun topOffsetPt(rect: StampRect, page: PageSize): Float = page.heightPt - rect.yPt - rect.heightPt

    /** Inverse de [fromPreviewClick], pour dessiner le rectangle choisi sur l'aperçu : (gauche, haut, largeur, hauteur). */
    fun toPreview(rect: StampRect, page: PageSize, previewWidth: Float, previewHeight: Float): List<Float> {
        val sx = previewWidth / page.widthPt
        val sy = previewHeight / page.heightPt
        val topPt = topOffsetPt(rect, page)
        return listOf(rect.xPt * sx, topPt * sy, rect.widthPt * sx, rect.heightPt * sy)
    }
}

/**
 * Échelle du tampon choisie par le signataire.
 *
 * - [MIN] 75 % : le QR fait alors ~2 cm, soit ~0,5 mm par module ; en dessous, un téléphone peine à lire un QR
 *   armorial (dont une partie de chaque module est occupée par le dessin), et le texte passerait sous ~3 pt.
 * - [MAX] 200 % : ~14 x 5,6 cm, au-delà le cachet masque une part notable de la page.
 * - Une petite page (A6, étiquette) plafonne encore l'échelle pour que le tampon y tienne en entier.
 */
object StampScale {
    const val MIN = 0.75f
    const val MAX = 2.0f
    const val DEFAULT = 1.0f

    /** Pas du curseur : 5 %, assez fin pour ajuster, assez grossier pour retomber sur des valeurs rondes. */
    const val STEP = 0.05f

    fun maxFor(page: PageSize): Float =
        minOf(MAX, page.widthPt / Placement.STAMP_WIDTH_PT, page.heightPt / Placement.STAMP_HEIGHT_PT).coerceAtLeast(MIN)

    fun clamp(scale: Float, page: PageSize): Float = scale.coerceIn(MIN, maxFor(page))
}

/** Positions prédéfinies du cachet (coins de la page, marge usuelle). [labelKey] : texte du bouton. */
enum class StampPosition(val labelKey: String) {
    BOTTOM_RIGHT(be.sceau.core.i18n.K.POSITION_BOTTOM_RIGHT),
    BOTTOM_LEFT(be.sceau.core.i18n.K.POSITION_BOTTOM_LEFT),
    TOP_RIGHT(be.sceau.core.i18n.K.POSITION_TOP_RIGHT),
    TOP_LEFT(be.sceau.core.i18n.K.POSITION_TOP_LEFT),
}

/** Les neuf zones de la page (tiers x tiers), dans l'ordre de lecture ; [labelKey] : « en bas à droite », etc. */
enum class PageZone(val labelKey: String) {
    TOP_LEFT(be.sceau.core.i18n.K.ZONE_TOP_LEFT), TOP(be.sceau.core.i18n.K.ZONE_TOP), TOP_RIGHT(be.sceau.core.i18n.K.ZONE_TOP_RIGHT),
    LEFT(be.sceau.core.i18n.K.ZONE_LEFT), CENTER(be.sceau.core.i18n.K.ZONE_CENTER), RIGHT(be.sceau.core.i18n.K.ZONE_RIGHT),
    BOTTOM_LEFT(be.sceau.core.i18n.K.ZONE_BOTTOM_LEFT), BOTTOM(be.sceau.core.i18n.K.ZONE_BOTTOM), BOTTOM_RIGHT(be.sceau.core.i18n.K.ZONE_BOTTOM_RIGHT),
}
