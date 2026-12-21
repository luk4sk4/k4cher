package com.supernova.launcher.k4cher.usage

import com.supernova.launcher.k4cher.CensorLevel

// k4cher: the numbers said about a day of use, the same wherever they are
// shown: the "uso" screen, INICIO's line, the habit "día sin pasarte" and
// the Centralita's daily summary. Pure, so it is tested off the device.
object UsageFigures {

    private const val MINUTE_MS = 60_000L
    private const val DAY_MINUTES = 1440L

    // A day's totals: time on screen (the apps plus k4cher's own reader),
    // time reading (the reader plus the apps marked as reading apps), and
    // time in the apps that are censored now.
    data class Totals(val screenMs: Long, val readingMs: Long, val censoredMs: Long)

    // One app's line: minutes on screen and opens.
    data class AppLine(val packageName: String, val minutes: Int, val opens: Int)

    fun totals(
        day: UsageDays.Day,
        ownReadingMs: Long,
        isReadingApp: (String) -> Boolean,
        levelOf: (String) -> CensorLevel
    ): Totals = Totals(
        screenMs = day.totalMillis + ownReadingMs,
        readingMs = ownReadingMs + day.millis.filterKeys(isReadingApp).values.sum(),
        censoredMs = censoredMillis(day.millis, levelOf)
    )

    // Time in the apps that are censored now. Only the apps the drawer
    // lists are in [byPackage]: the system's own screens never count.
    fun censoredMillis(byPackage: Map<String, Long>, levelOf: (String) -> CensorLevel): Long =
        byPackage.entries.filter { levelOf(it.key) == CensorLevel.CENSORED }.sumOf { it.value }

    // The apps that took the most time, the most opened first among equals;
    // an app used under a minute and never opened is left out.
    fun top(day: UsageDays.Day, limit: Int): List<AppLine> =
        (day.millis.keys + day.opens.keys)
            .map { AppLine(it, minutes(day.millis[it] ?: 0L), day.opens[it] ?: 0) }
            .filter { it.minutes > 0 || it.opens > 0 }
            .sortedWith(compareByDescending<AppLine> { it.minutes }.thenByDescending { it.opens })
            .take(limit)

    // Whole minutes, never more than a day's.
    fun minutes(ms: Long): Int = (ms / MINUTE_MS).coerceIn(0L, DAY_MINUTES).toInt()

    // Whether a day stayed under [limitMinutes] of censored apps.
    fun underLimit(censoredMs: Long, limitMinutes: Int): Boolean = censoredMs <= limitMinutes * MINUTE_MS
}
