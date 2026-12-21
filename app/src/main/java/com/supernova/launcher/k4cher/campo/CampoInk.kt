package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.data.Pixels
import com.supernova.launcher.data.ThemedGlyph

// k4cher CAMPO: the glyph of an icon Supernova's reader finds none in (a
// white folder on a blue tile with a baked shadow, a camera on a grey
// disc). Supernova then tints the whole picture, tile and shadow included,
// which on CAMPO's bare ground drew a dark box. CAMPO keeps only the ink:
// the picture's lightest parts, or its darkest ones when the tile itself is
// the light part, as alpha (0-255) for a white glyph. Null when neither
// reads as a glyph. Same ARGB layout as ThemedGlyph.forApp.
internal object CampoInk {

    // A glyph read off a picture without its faint parts: the soft glow and
    // long shadow some icons bake in (AOSP Camera's) read as a grey square
    // around the white glyph on CAMPO's ground. Null when nothing solid is
    // left.
    fun clean(alpha: IntArray, width: Int, height: Int): IntArray? {
        val solid = IntArray(alpha.size) { ((alpha[it] - FAINT) * FULL / (FIRM - FAINT)).coerceIn(0, FULL) }
        return solid.takeIf { ThemedGlyph.coverage(it, width, height) >= MIN_COVERAGE }
    }

    fun of(pixels: IntArray, width: Int, height: Int): IntArray? {
        var low = FULL
        var high = 0
        pixels.forEach {
            if (Pixels.alpha(it) < SOLID) return@forEach
            low = minOf(low, lightness(it))
            high = maxOf(high, lightness(it))
        }
        val span = high - low
        if (span < MIN_SPAN) return null
        return listOf(false, true).firstNotNullOfOrNull { dark ->
            val ink = IntArray(pixels.size) { i ->
                val p = pixels[i]
                val shade = (lightness(p) - low) * FULL / span
                val t = if (dark) FULL - shade else shade
                // Only solid pixels: a soft baked shadow never counts as ink.
                if (Pixels.alpha(p) < SOLID) 0 else ramp(t)
            }
            ink.takeIf { ThemedGlyph.coverage(it, width, height) in MIN_COVERAGE..MAX_COVERAGE }
        }
    }

    // Ink from FROM upward, full by TO, so a tile's mid tones stay clear.
    private fun ramp(t: Int): Int = ((t - FROM) * FULL / (TO - FROM)).coerceIn(0, FULL)

    private fun lightness(p: Int): Int {
        val red = Pixels.channel(p, Pixels.RED_SHIFT) * RED_WEIGHT
        val green = Pixels.channel(p, Pixels.GREEN_SHIFT) * GREEN_WEIGHT
        return (red + green + Pixels.channel(p, 0) * BLUE_WEIGHT) / WEIGHTS
    }

    private const val FULL = 255
    private const val SOLID = 200
    private const val FAINT = 64
    private const val FIRM = 128
    private const val FROM = 150
    private const val TO = 215
    private const val MIN_SPAN = 48
    private const val MIN_COVERAGE = 0.01f
    private const val MAX_COVERAGE = 0.45f
    private const val RED_WEIGHT = 299
    private const val GREEN_WEIGHT = 587
    private const val BLUE_WEIGHT = 114
    private const val WEIGHTS = 1000
}
