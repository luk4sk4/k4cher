package com.supernova.launcher.k4cher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.net.toUri
import java.time.LocalDate
import java.time.ZoneId

// k4cher: the system side of UsageTime. Needs usage access, which only the
// user can grant, in Settings.
object UsageReader {

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    // Time on screen since midnight, or null without usage access.
    fun todayMillis(context: Context, packageName: String): Long? {
        val stats = context.getSystemService(UsageStatsManager::class.java)
        if (!hasAccess(context) || stats == null) return null
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = stats.queryEvents(start, now)
        val event = UsageEvents.Event()
        val mine = mutableListOf<UsageTime.Event>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName == packageName) {
                mine += UsageTime.Event(event.eventType, event.timeStamp, event.className.orEmpty())
            }
        }
        return UsageTime.foregroundMillis(mine, start, now)
    }

    // Straight to k4cher's own switch where the system allows it.
    fun openAccessSettings(context: Context) {
        val own = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:${context.packageName}".toUri())
        val list = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        runCatching { context.startActivity(own) }.recoverCatching { context.startActivity(list) }
    }
}
