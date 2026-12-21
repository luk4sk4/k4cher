package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import com.supernova.launcher.k4cher.FocusStore
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.campo.CampoStore
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import java.time.LocalDate

// k4cher CAMPO: what the phone knows of today, for DailySummary. Time on
// screen per app from usage access (none without it), k4cher's own reading
// time, the apps marked as reading apps, and the opens the gate counted.
// Only the apps of the home screen's list, by their labels.
internal object SummarySource {

    suspend fun today(context: Context): DailySummary.Day {
        val apps = context.getSystemService(LauncherApps::class.java)
            ?.getActivityList(null, Process.myUserHandle()).orEmpty()
            .filter { it.applicationInfo.packageName != context.packageName }
            .associate { it.applicationInfo.packageName to it.label.toString() }
        val today = LocalDate.now()
        val focus = FocusStore.get(context)
        val campo = CampoStore.get(context)
        return DailySummary.Day(
            date = today,
            foreground = UsageReader.todayMillisByPackage(context, apps.keys).orEmpty(),
            ownReadingMs = ReadingStore.get(context).read().day.on(today),
            isReadingApp = campo::isReadingApp,
            labelOf = { apps[it] ?: it },
            opensOf = focus::opensToday
        )
    }
}
