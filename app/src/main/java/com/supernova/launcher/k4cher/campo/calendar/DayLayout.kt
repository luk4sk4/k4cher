package com.supernova.launcher.k4cher.campo.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min

// One calendar instance as the CAMPO calendar shows it. An all-day event's
// times are local midnights here (CalendarQuery turns them from UTC).
data class DayEvent(
    val id: Long,
    val title: String,
    val location: String,
    val beginMs: Long,
    val endMs: Long,
    val allDay: Boolean
)

// k4cher CAMPO: the calendar page's day as a vertical field of hours, kept
// free of Android so it is tested off the device. Minutes count from the
// day's local midnight.
object DayLayout {

    const val MINUTES_PER_DAY = 24 * 60
    private const val MINUTES_PER_HOUR = 60
    private const val SECONDS_PER_MINUTE = 60
    private const val DAYS_PER_WEEK = 7
    private const val DEFAULT_START_HOUR = 8
    private const val DEFAULT_END_HOUR = 24

    // The days the week strip offers: today and the six after it, so the
    // days ahead are always a tap away, whatever day of the week it is.
    fun strip(today: LocalDate): List<LocalDate> = List(DAYS_PER_WEEK) { today.plusDays(it.toLong()) }

    // An event's stretch within the day, in minutes.
    data class Span(val start: Int, val end: Int)

    // Where a timed event goes: its column among the events it overlaps,
    // and how many columns that group needs.
    data class Placed(val event: DayEvent, val span: Span, val column: Int, val columns: Int)

    // The events that touch [day]: all-day ones covering it, timed ones
    // overlapping it, in start order.
    fun on(events: List<DayEvent>, day: LocalDate, zone: ZoneId): List<DayEvent> {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // A zero-length event counts on the day it falls on.
        fun touches(event: DayEvent) = event.beginMs < end &&
            (event.endMs > start || (event.endMs == event.beginMs && event.beginMs >= start))
        return events.filter(::touches)
            .sortedWith(compareBy({ it.beginMs }, { it.endMs }))
    }

    fun span(event: DayEvent, day: LocalDate, zone: ZoneId): Span {
        val midnight = day.atStartOfDay(zone).toInstant()
        fun minutes(ms: Long): Int =
            ((Instant.ofEpochMilli(ms).epochSecond - midnight.epochSecond) / SECONDS_PER_MINUTE)
                .coerceIn(0L, MINUTES_PER_DAY.toLong()).toInt()
        return Span(minutes(event.beginMs), max(minutes(event.endMs), minutes(event.beginMs)))
    }

    // The hours the field shows: 08 to 24 unless an event falls outside.
    fun hours(spans: List<Span>): IntRange {
        val first = spans.minOfOrNull { it.start }?.let { it / MINUTES_PER_HOUR } ?: DEFAULT_START_HOUR
        val last = spans.maxOfOrNull { it.end }?.let { (it + MINUTES_PER_HOUR - 1) / MINUTES_PER_HOUR }
            ?: DEFAULT_END_HOUR
        return min(first, DEFAULT_START_HOUR)..max(last, DEFAULT_END_HOUR)
    }

    // [minute] down a field of [height] showing [hours].
    fun y(minute: Int, hours: IntRange, height: Float): Float {
        val first = hours.first * MINUTES_PER_HOUR
        val total = (hours.last - hours.first) * MINUTES_PER_HOUR
        return if (total <= 0) 0f else (minute - first).toFloat() / total * height
    }

    // Overlapping events side by side, as calendars lay out a day: each
    // takes the first column free at its start, and a group of events that
    // overlap one another shares its widest column count.
    fun place(timed: List<Pair<DayEvent, Span>>): List<Placed> {
        val sorted = timed.sortedWith(compareBy({ it.second.start }, { -it.second.end }))
        val placed = ArrayList<Placed>(sorted.size)
        var group = ArrayList<Placed>()
        var groupEnd = -1
        val columnEnds = ArrayList<Int>()
        sorted.forEach { (event, span) ->
            if (span.start >= groupEnd && group.isNotEmpty()) {
                placed += close(group, columnEnds.size)
                group = ArrayList()
                columnEnds.clear()
            }
            val free = columnEnds.indexOfFirst { it <= span.start }
            val column = if (free >= 0) free else columnEnds.size
            if (free >= 0) columnEnds[free] = visibleEnd(span) else columnEnds += visibleEnd(span)
            group += Placed(event, span, column, 0)
            groupEnd = max(groupEnd, visibleEnd(span))
        }
        if (group.isNotEmpty()) placed += close(group, columnEnds.size)
        return placed
    }

    // A zero-length event still takes a sliver of the field.
    private fun visibleEnd(span: Span): Int = max(span.end, span.start + 1)

    private fun close(group: List<Placed>, columns: Int) = group.map { it.copy(columns = columns) }
}
