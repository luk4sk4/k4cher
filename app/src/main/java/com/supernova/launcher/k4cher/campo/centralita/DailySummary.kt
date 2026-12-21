package com.supernova.launcher.k4cher.campo.centralita

import java.time.LocalDate
import java.time.LocalDateTime

// k4cher CAMPO: the day's summary for the Centralita's diary note, only if
// the user turned it on, and only totals (diseno/centralita-api.md): time
// on screen, time reading, and the apps that took the most time with how
// often they were opened. Never when each was opened, never what was typed
// at the gate. Sent once a day, the first time the home shows after 21:00.
object DailySummary {

    const val FROM_HOUR = 21
    const val TOP_APPS = 10
    private const val MINUTE_MS = 60_000L
    private const val DAY_MINUTES = 1440

    fun isDue(now: LocalDateTime, enabled: Boolean, lastSent: String?): Boolean =
        enabled && now.hour >= FROM_HOUR && lastSent != now.toLocalDate().toString()

    // What the phone knows of today.
    class Day(
        val date: LocalDate,
        // Each app's time on screen today, by package.
        val foreground: Map<String, Long>,
        // Time in k4cher's own reader.
        val ownReadingMs: Long,
        val isReadingApp: (String) -> Boolean,
        val labelOf: (String) -> String,
        val opensOf: (String) -> Int
    )

    fun build(day: Day): CentralitaWire.Summary {
        val screenMs = day.foreground.values.sum() + day.ownReadingMs
        val readingMs = day.ownReadingMs + day.foreground.filterKeys(day.isReadingApp).values.sum()
        // Ranked first, so only the apps sent are looked up by name.
        val apps = day.foreground.map { (pkg, ms) -> Triple(pkg, minutes(ms), day.opensOf(pkg)) }
            .filter { (_, minutes, opens) -> minutes > 0 || opens > 0 }
            .sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third })
            .take(TOP_APPS)
            .map { (pkg, minutes, opens) -> CentralitaWire.AppUse(day.labelOf(pkg), minutes, opens) }
        return CentralitaWire.Summary(day.date.toString(), minutes(screenMs), minutes(readingMs), apps)
    }

    private fun minutes(ms: Long): Int = (ms / MINUTE_MS).coerceIn(0L, DAY_MINUTES.toLong()).toInt()
}
