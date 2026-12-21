package com.supernova.launcher.k4cher.guard

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime

// k4cher: a block that comes back on its own, "noche 23:00–07:00" on the
// days ticked. It acts as a focus whose maleta is the free apps. Minutes
// count from midnight; a start after its end runs over midnight, into the
// next day, and belongs to the day it starts on. Start equal to end is the
// whole day.
data class Schedule(
    val id: String,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val days: Set<DayOfWeek>,
    val on: Boolean = true
) {
    val overnight: Boolean get() = startMinute > endMinute

    fun isActive(at: LocalDateTime): Boolean {
        if (!on || days.isEmpty()) return false
        val minute = at.hour * MINUTES_PER_HOUR + at.minute
        val day = at.dayOfWeek
        return when {
            startMinute == endMinute -> day in days
            overnight -> (day in days && minute >= startMinute) || (day.minus(1) in days && minute < endMinute)
            else -> day in days && minute >= startMinute && minute < endMinute
        }
    }

    // When the stretch running at [at] ends; null when none runs then.
    fun occurrenceEnd(at: ZonedDateTime): ZonedDateTime? {
        if (!isActive(at.toLocalDateTime())) return null
        val minute = at.hour * MINUTES_PER_HOUR + at.minute
        val endDay: LocalDate = when {
            startMinute == endMinute -> at.toLocalDate().plusDays(1)
            overnight && minute >= startMinute -> at.toLocalDate().plusDays(1)
            else -> at.toLocalDate()
        }
        val endAt = if (startMinute == endMinute) 0 else endMinute
        return endDay.atStartOfDay(at.zone).plusMinutes(endAt.toLong())
    }

    companion object {
        const val MINUTES_PER_HOUR = 60
        const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
        val EVERY_DAY: Set<DayOfWeek> = DayOfWeek.entries.toSet()

        // "id|name|start|end|1,2,3|1": the days as ISO numbers (1 = Monday).
        // The name loses any "|" so the line always splits back the same.
        fun encode(s: Schedule): String = listOf(
            s.id, s.name.replace("|", " "), s.startMinute, s.endMinute,
            s.days.map { it.value }.sorted().joinToString(","), if (s.on) 1 else 0
        ).joinToString("|")

        fun decode(raw: String): Schedule? {
            val parts = raw.split("|").takeIf { it.size == FIELDS && it.first().isNotEmpty() }
            val times = parts?.drop(2)?.take(2)?.map { t -> t.toIntOrNull()?.takeIf { it in 0 until MINUTES_PER_DAY } }
            val start = times?.first()
            val end = times?.last()
            if (parts == null || start == null || end == null) return null
            val days = parts[parts.size - 2].split(",").mapNotNull { n -> n.toIntOrNull()?.takeIf { it in 1..DAYS } }
                .mapTo(mutableSetOf()) { DayOfWeek.of(it) }
            return Schedule(parts.first(), parts[1], start, end, days, parts.last() == "1")
        }

        private const val FIELDS = 6
        private const val DAYS = 7
    }
}
