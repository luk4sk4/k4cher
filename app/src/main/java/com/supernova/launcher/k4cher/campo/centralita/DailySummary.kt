package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.usage.UsageDays
import com.supernova.launcher.k4cher.usage.UsageFigures
import java.time.LocalDateTime

// k4cher CAMPO: the day's summary for the Centralita's diary note, only if
// the user turned it on, and only totals (diseno/centralita-api.md): time
// on screen, time reading, and the apps that took the most time with how
// often they were opened. Never when each was opened, never what was typed
// at the gate. Sent once a day, the first time the home shows after 21:00.
object DailySummary {

    const val FROM_HOUR = 21
    const val TOP_APPS = 10

    fun isDue(now: LocalDateTime, enabled: Boolean, lastSent: String?): Boolean =
        enabled && now.hour >= FROM_HOUR && lastSent != now.toLocalDate().toString()

    // What the phone knows of today: its use (UsageDays, the same day the
    // "uso" screen shows), k4cher's own reading time, and the apps'
    // names and which of them are reading apps.
    class Day(
        val usage: UsageDays.Day,
        val ownReadingMs: Long,
        val isReadingApp: (String) -> Boolean,
        val labelOf: (String) -> String
    )

    fun build(day: Day): CentralitaWire.Summary {
        val totals = UsageFigures.totals(day.usage, day.ownReadingMs, day.isReadingApp) { CensorLevel.FREE }
        // Ranked first, so only the apps sent are looked up by name.
        val apps = UsageFigures.top(day.usage, TOP_APPS)
            .map { CentralitaWire.AppUse(day.labelOf(it.packageName), it.minutes, it.opens) }
        return CentralitaWire.Summary(
            day.usage.date.toString(),
            UsageFigures.minutes(totals.screenMs),
            UsageFigures.minutes(totals.readingMs),
            apps
        )
    }
}
