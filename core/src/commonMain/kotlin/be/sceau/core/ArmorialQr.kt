package be.sceau.core

import kotlin.math.max
import kotlin.math.min

/**
 * Le QR « armorial » : le dessin du signataire fondu dans les modules du QR, qui reste lisible par une machine.
 *
 * Technique : QR en demi-teinte (Chu, Chang, Lee, Mitra, « Halftone QR Codes », ACM TOG 2013). Chaque module est
 * dessiné comme un bloc de [SUB] x [SUB] sous-pixels :
 *  - un décodeur échantillonne un module près de son *centre*, donc le bloc central de [CORE] x [CORE] porte la
 *    couleur du module (sombre ou clair) : c'est ce qui garde le code lisible ;
 *  - les sous-pixels autour sont libres et montrent le dessin, réduit à deux tons (sombre/clair) mais en gardant
 *    ses couleurs ; au moins [MIN_AGREEMENT] de chaque module garde toutefois la couleur du module ;
 *  - les motifs fonctionnels (repères de position, lignes de synchronisation, motif d'alignement, informations de
 *    format) servent au décodeur à *localiser* le code : ils sont dessinés en modules pleins et nets ;
 *  - la zone de silence (4 modules, exigée par ISO/IEC 18004) reste blanche.
 * Entre sombre et clair, les sous-pixels sont écartés d'au moins [MIN_CONTRAST] en luminance, mesurée comme le
 * font les décodeurs.
 *
 * Entrées et sortie sont des entiers ARGB pour rester indépendant de la plateforme ; l'appli bureau échantillonne
 * l'image (`ArmorialQrImage`) et transforme le résultat en image.
 */
object ArmorialQr {
    /** Sous-pixels par côté de module. 5 laisse 16/25 = 64 % de chaque module de données au dessin. */
    const val SUB = 5

    /** Côté du bloc central forcé à la couleur du module : 3/5 du module, résiste au flou d'un appareil photo. */
    const val CORE = 3

    /** Largeur de la zone de silence, en modules (minimum ISO/IEC 18004). */
    const val QUIET_ZONE = 4

    /**
     * Plafond de luminance d'un sous-pixel « sombre » et plancher d'un « clair » (0 = noir, 1 = blanc).
     * L'écart entre les deux ([MIN_CONTRAST]) est ce qui permet au décodeur de binariser sans hésiter.
     */
    const val DARK_MAX = 0.30
    const val LIGHT_MIN = 0.75
    const val MIN_CONTRAST = LIGHT_MIN - DARK_MAX

    /**
     * Version QR la plus haute prise en charge : jusqu'à 6 il n'y a qu'un motif d'alignement et pas de bloc
     * d'information de version. L'URL de [VerificationUrl] demande une version 3-4 au niveau de correction H.
     */
    const val MAX_VERSION = 6

    /**
     * Seuil de luminance qui décide si le dessin est « sombre » ou « clair » sous un sous-pixel libre : le milieu
     * de l'échelle 0-1. Plus haut, le dessin entier tirerait vers le sombre ; plus bas, vers le clair.
     */
    private const val PICTURE_DARK_THRESHOLD = 0.5

    /**
     * Marge sous [DARK_MAX] quand on assombrit une couleur : 5 % de moins que le plafond, pour qu'un arrondi
     * entier des composantes RVB ne la fasse pas repasser au-dessus.
     */
    private const val DARKEN_MARGIN = 0.95

    /** Part de blanc ajoutée en plus du minimum pour franchir [LIGHT_MIN] : même rôle, contre les arrondis. */
    private const val LIGHTEN_MARGIN = 0.02

    /** Alpha (0-255) sous lequel un pixel du dessin est tenu pour transparent, donc pour du papier blanc. */
    private const val OPAQUE_ALPHA_MIN = 128

    private const val WHITE = 0xFFFFFFFF.toInt()

    /**
     * @param modules matrice QR, `modules[y][x] == true` pour un module sombre ; côté = 17 + 4 * version.
     * @param picture couleur ARGB du dessin au sous-pixel (sx, sy), dans [0, côté * SUB) zone de silence comprise.
     * @return pixels ARGB, ligne par ligne, d'un carré de côté `(modules.size + 2 * QUIET_ZONE) * SUB`.
     */
    fun compose(modules: List<BooleanArray>, picture: (sx: Int, sy: Int) -> Int): IntArray {
        val size = modules.size
        val version = (size - 17) / 4
        require(size == 17 + 4 * version && version in 1..MAX_VERSION) { "unsupported QR size $size" }
        val side = (size + 2 * QUIET_ZONE) * SUB
        val out = IntArray(side * side) { WHITE } // la zone de silence n'est jamais réécrite : elle reste blanche
        for (my in 0 until size) for (mx in 0 until size) {
            val ox = (mx + QUIET_ZONE) * SUB
            val oy = (my + QUIET_ZONE) * SUB
            val dark = modules[my][mx]
            val tones = moduleTones(dark, isFunctionModule(version, mx, my)) { dx, dy -> picture(ox + dx, oy + dy) }
            for (dy in 0 until SUB) for (dx in 0 until SUB) {
                out[(oy + dy) * side + ox + dx] = toTone(picture(ox + dx, oy + dy), tones[dy * SUB + dx])
            }
        }
        return out
    }

    /**
     * Part minimale d'un module de données dessinée dans la couleur du module (cœur compris) : 15 sous-pixels sur 25.
     * Rendue nécessaire par le test de flou façon appareil photo : avec un dessin uniformément sombre, un module
     * clair réduit à son cœur 3x3 se fond dans la moyenne de son entourage sombre et le code ne se lit plus.
     */
    const val MIN_AGREEMENT = 0.6

    /** Décision sombre/clair de chaque sous-pixel d'un module, ligne par ligne. */
    private fun moduleTones(dark: Boolean, function: Boolean, picture: (dx: Int, dy: Int) -> Int): BooleanArray {
        val coreStart = (SUB - CORE) / 2
        fun inCore(dx: Int, dy: Int) = (dx - coreStart) in 0 until CORE && (dy - coreStart) in 0 until CORE
        // Motifs fonctionnels : modules pleins et nets. Cœur : couleur du module. Ailleurs : le dessin, seuillé.
        val tones = BooleanArray(SUB * SUB) { i ->
            val dx = i % SUB
            val dy = i / SUB
            if (function || inCore(dx, dy)) dark else luminance(picture(dx, dy)) < PICTURE_DARK_THRESHOLD
        }
        val needed = kotlin.math.ceil(MIN_AGREEMENT * SUB * SUB).toInt()
        var agreeing = tones.count { it == dark }
        if (agreeing < needed) {
            // Rendre d'abord au module les sous-pixels discordants les plus proches de son centre : le centre est
            // là où les décodeurs échantillonnent, les coins là où le dessin se voit le mieux.
            val c = (SUB - 1) / 2.0
            val order = tones.indices.filter { tones[it] != dark }
                .sortedBy { val dx = it % SUB - c; val dy = it / SUB - c; dx * dx + dy * dy }
            for (i in order) {
                if (agreeing >= needed) break
                tones[i] = dark
                agreeing++
            }
        }
        return tones
    }

    /**
     * Motifs fonctionnels des versions 1..[MAX_VERSION] : les trois repères de position avec leurs séparateurs et
     * les informations de format (ligne/colonne 8), les lignes de synchronisation (ligne/colonne 6) et le motif
     * d'alignement en bas à droite.
     */
    fun isFunctionModule(version: Int, x: Int, y: Int): Boolean {
        val size = 17 + 4 * version
        val last = size - 1
        val inFinderArea = (x <= 8 && y <= 8) || (x >= size - 8 && y <= 8) || (x <= 8 && y >= size - 8)
        val timing = x == 6 || y == 6
        val alignment = version >= 2 && run {
            val c = last - 6 // centre d'alignement unique des versions 2 à 6 (ISO/IEC 18004, annexe E)
            x in c - 2..c + 2 && y in c - 2..c + 2
        }
        return inFinderArea || timing || alignment
    }

    /** Luminance avec les poids des décodeurs (ZXing : (306 R + 601 G + 117 B) / 1024, soit Rec. 601). */
    fun luminance(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    }

    /**
     * Garde la teinte de [argb] mais la déplace du bon côté de l'écart de contraste : assombrie par mise à
     * l'échelle vers le noir, ou éclaircie par mélange avec du blanc. Les pixels transparents comptent comme du
     * papier blanc.
     */
    fun toTone(argb: Int, dark: Boolean): Int {
        val alpha = (argb ushr 24) and 0xFF
        val c = if (alpha < OPAQUE_ALPHA_MIN) WHITE else argb
        val l = luminance(c)
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return if (dark) {
            if (l <= DARK_MAX) opaque(r, g, b)
            else { val f = DARK_MAX / l * DARKEN_MARGIN; opaque((r * f).toInt(), (g * f).toInt(), (b * f).toInt()) }
        } else {
            if (l >= LIGHT_MIN) opaque(r, g, b)
            else {
                // Mélange d'une part t de blanc : l' = l + t (1 - l) >= LIGHT_MIN
                val t = min(1.0, (LIGHT_MIN - l) / (1 - l) + LIGHTEN_MARGIN)
                opaque(mix(r, t), mix(g, t), mix(b, t))
            }
        }
    }

    private fun mix(v: Int, t: Double) = min(255, max(0, (v + (255 - v) * t).toInt()))
    private fun opaque(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}
