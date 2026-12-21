package com.supernova.launcher.k4cher

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Build
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import androidx.core.net.toUri
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.usage.UsageDays
import java.time.LocalDate
import java.time.ZoneId

// k4cher: the system side of UsageTime. Needs usage access, which only the
// user can grant, in Settings.
object UsageReader {

    private const val WEEK = 7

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
    fun todayMillis(context: Context, packageName: String): Long? =
        todayMillisByPackage(context, setOf(packageName))?.let { it[packageName] ?: 0L }

    // Each of [packages]' time on screen since midnight (apps not used today
    // are left out), or null without usage access.
    fun todayMillisByPackage(context: Context, packages: Set<String>): Map<String, Long>? =
        days(context, packages, 1)?.lastOrNull()?.millis

    // The last [count] days of use, today last, for [packages] (the apps the
    // drawer lists), with the unlocks; null without usage access. Every
    // screen that shows the phone's use reads it here, so they agree: always
    // over the same week at least, since a stretch left open the day before
    // can change what today counts.
    fun days(context: Context, packages: Set<String>, count: Int): List<UsageDays.Day>? {
        val stats = context.getSystemService(UsageStatsManager::class.java)
        if (!hasAccess(context) || stats == null || count < 1) return null
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val read = maxOf(count, WEEK)
        val dates = (read - 1 downTo 0).map { today.minusDays(it.toLong()) }
        val start = dates.first().atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = stats.queryEvents(start, now)
        val event = UsageEvents.Event()
        val apps = mutableListOf<Pair<String, UsageTime.Event>>()
        val system = mutableListOf<UsageTime.Event>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val mine = UsageTime.Event(event.eventType, event.timeStamp, event.className.orEmpty())
            when (event.eventType) {
                in UsageDays.SYSTEM_EVENTS -> system += mine
                UsageTime.RESUMED, UsageTime.PAUSED -> apps += event.packageName to mine
                else -> Unit
            }
        }
        return UsageDays.build(apps, system, dates, zone, now, counted = packages).takeLast(count)
    }

    // The apps the drawer lists for this user, by package; k4cher itself
    // left out.
    fun launchableApps(context: Context): Map<String, LaunchableApp> {
        val user = Process.myUserHandle()
        val serial = context.getSystemService(UserManager::class.java)?.getSerialNumberForUser(user) ?: 0L
        return context.getSystemService(LauncherApps::class.java)
            ?.getActivityList(null, user).orEmpty()
            .filter { it.applicationInfo.packageName != context.packageName }
            .associate {
                val pkg = it.applicationInfo.packageName
                pkg to LaunchableApp(pkg, it.componentName.className, it.label.toString(), serial)
            }
    }

    // Straight to k4cher's own switch where the system allows it.
    fun openAccessSettings(context: Context) {
        val own = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:${context.packageName}".toUri())
        val list = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        runCatching { context.startActivity(own) }.recoverCatching { context.startActivity(list) }
    }
}
