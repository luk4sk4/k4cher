package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.CampoStore
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import com.supernova.launcher.k4cher.usage.UsageDays
import java.time.LocalDate

// k4cher CAMPO: what the phone knows of today, for DailySummary. Today's
// use as UsageReader reads it for the "uso" screen (nothing without usage
// access), k4cher's own reading time, and the apps marked as reading apps.
// Only the apps of the home screen's list, by their labels.
internal object SummarySource {

    suspend fun today(context: Context): DailySummary.Day {
        val apps = UsageReader.launchableApps(context)
        val today = LocalDate.now()
        val campo = CampoStore.get(context)
        val usage = UsageReader.days(context, apps.keys, 1)?.lastOrNull()
            ?: UsageDays.Day(today, emptyMap(), emptyMap(), unlocks = 0, recorded = false)
        return DailySummary.Day(
            usage = usage,
            ownReadingMs = ReadingStore.get(context).read().day.on(today),
            isReadingApp = campo::isReadingApp,
            labelOf = { apps[it]?.label ?: it }
        )
    }
}
