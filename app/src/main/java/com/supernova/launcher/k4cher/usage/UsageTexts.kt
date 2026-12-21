package com.supernova.launcher.k4cher.usage

import android.content.Context
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.UsageReader
import com.supernova.launcher.k4cher.UsageTime
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.reading.ReadingStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

// k4cher "uso": amounts of time and days as its screens say them, and the
// week they read: "1 h 12 min", "1 h 05" over a bar, "hoy" or "lun" under it.
internal object UsageTexts {

    const val WEEK = 7

    // The last WEEK days (today last), the drawer's apps by package and
    // today's time in k4cher's own reader; null without usage access.
    class Week(val days: List<UsageDays.Day>, val apps: Map<String, LaunchableApp>, val ownReadingToday: Long) {
        val today: UsageDays.Day get() = days.last()
    }

    suspend fun week(context: Context): Week? = withContext(Dispatchers.IO) {
        val apps = UsageReader.launchableApps(context)
        val days = UsageReader.days(context, apps.keys, WEEK) ?: return@withContext null
        Week(days, apps, ReadingStore.get(context).read().day.on(LocalDate.now()))
    }

    fun duration(context: Context, ms: Long): String {
        val (hours, minutes) = UsageTime.hoursAndMinutes(ms)
        return when {
            hours > 0 && minutes == 0L -> context.getString(R.string.k4cher_duration_h, hours)
            hours > 0 -> context.getString(R.string.k4cher_duration_hm, hours, minutes)
            minutes > 0 -> context.getString(R.string.k4cher_duration_m, minutes)
            else -> context.getString(R.string.k4cher_duration_under)
        }
    }

    // Over a bar: short, and nothing for nothing.
    fun short(context: Context, ms: Long): String {
        val (hours, minutes) = UsageTime.hoursAndMinutes(ms)
        return when {
            hours > 0 -> context.getString(R.string.k4cher_usage_short_hm, hours, minutes)
            minutes > 0 -> context.getString(R.string.k4cher_duration_m, minutes)
            else -> ""
        }
    }

    // Under a bar: "hoy", else the weekday's short name.
    fun weekday(context: Context, day: LocalDate, today: LocalDate): String =
        if (day == today) {
            context.getString(R.string.k4cher_campo_today)
        } else {
            AppFormat.date(context, CampoDates.millis(day), AppFormat.WEEKDAY).trimEnd('.')
        }

    fun opens(context: Context, count: Int): String =
        context.resources.getQuantityString(R.plurals.k4cher_usage_opens, count, AppFormat.number(context, count))
}
