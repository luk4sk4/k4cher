package com.supernova.launcher.k4cher.campo.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.supernova.launcher.runLogged
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

// k4cher CAMPO: the calendar's instances over a range of days, as the feed's
// CalendarCardSource reads them (CalendarContract.Instances), but for any
// days the page shows rather than the next week from now. Call off the main
// thread.
internal class CalendarQuery(private val context: Context) {

    fun granted(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    // Every instance touching [from] to [until] (exclusive); empty without
    // the permission or a calendar provider.
    fun read(from: LocalDate, until: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<DayEvent> {
        if (!granted()) return emptyList()
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = until.atStartOfDay(zone).toInstant().toEpochMilli()
        return runLogged("read calendar days") {
            // A day wider at both ends: an all-day event is stored as its UTC
            // day, which is a different stretch of time here.
            CalendarContract.Instances.query(context.contentResolver, PROJECTION, start - DAY_MS, end + DAY_MS)
                ?.use { cursor ->
                    val events = ArrayList<DayEvent>()
                    while (cursor.moveToNext()) {
                        val allDay = cursor.getInt(COL_ALL_DAY) != 0
                        val begin = cursor.getLong(COL_BEGIN).let { if (allDay) utcDayToLocal(it, zone) else it }
                        val finish = cursor.getLong(COL_END).let { if (allDay) utcDayToLocal(it, zone) else it }
                        if (finish < start || begin >= end) continue
                        events += DayEvent(
                            id = cursor.getLong(COL_ID),
                            title = cursor.getString(COL_TITLE).orEmpty(),
                            location = cursor.getString(COL_LOCATION).orEmpty(),
                            beginMs = begin,
                            endMs = finish,
                            allDay = allDay
                        )
                    }
                    events
                }
        }.getOrNull().orEmpty()
    }

    // An all-day event's midnight UTC as the same date's midnight here.
    private fun utcDayToLocal(utcMs: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(utcMs).atZone(ZoneOffset.UTC).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        val PROJECTION = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION
        )
        const val COL_ID = 0
        const val COL_TITLE = 1
        const val COL_BEGIN = 2
        const val COL_END = 3
        const val COL_ALL_DAY = 4
        const val COL_LOCATION = 5
    }
}
