package com.supernova.launcher.k4cher.campo

import com.supernova.launcher.k4cher.CensorLevel

// k4cher CAMPO: how warm the clock field is. It starts the day a cool
// blue-grey and turns to rust as today's time in censored apps adds up,
// fully rust at FULL_MILLIS. Time spent reading (in k4cher's readers and in
// the apps marked as reading apps) cools it back by as much. Pure, so it is
// tested off the device.
object CampoWarmth {

    const val FULL_MILLIS = 2L * 60 * 60 * 1000

    const val COOL = 0xFF5E6E78.toInt()
    const val RUST = 0xFFB85A3C.toInt()
    private const val RUST_MID = 0xFFA85A45.toInt()

    // Where the middle colour sits in the field, as in the design.
    private const val MID_STOP = 0.62f
    val STOPS = floatArrayOf(0f, MID_STOP, 1f)

    // Today's time in the apps that are still censored. Only the apps the
    // drawer lists count: the system's own screens never warm the field.
    fun censoredMillis(byPackage: Map<String, Long>, levelOf: (String) -> CensorLevel): Long =
        byPackage.entries.filter { levelOf(it.key) == CensorLevel.CENSORED }.sumOf { it.value }

    // Today's time in the apps marked as reading apps, whatever their level.
    fun readingAppMillis(byPackage: Map<String, Long>, isReading: (String) -> Boolean): Long =
        byPackage.entries.filter { isReading(it.key) }.sumOf { it.value }

    // clamp((censored − reading) / FULL_MILLIS, 0..1): an hour read pays an
    // hour scrolled back, never below cool.
    fun fraction(censoredMillis: Long, readingMillis: Long = 0L): Float =
        ((censoredMillis - readingMillis).toFloat() / FULL_MILLIS).coerceIn(0f, 1f)

    // The field's gradient, top to bottom, at [fraction] warm: the bottom
    // stays cool, the top warms all the way to rust.
    fun gradient(fraction: Float): IntArray = intArrayOf(
        blend(COOL, RUST, fraction),
        blend(COOL, RUST_MID, fraction),
        COOL
    )

    // Channel by channel, alpha included; t is clamped to 0..1.
    fun blend(from: Int, to: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        var out = 0
        for (shift in intArrayOf(ALPHA, RED, GREEN, 0)) {
            val a = (from ushr shift) and BYTE
            val b = (to ushr shift) and BYTE
            val c = (a + (b - a) * k + HALF).toInt().coerceIn(0, BYTE)
            out = out or (c shl shift)
        }
        return out
    }

    private const val ALPHA = 24
    private const val RED = 16
    private const val GREEN = 8
    private const val BYTE = 0xFF
    private const val HALF = 0.5f
}
