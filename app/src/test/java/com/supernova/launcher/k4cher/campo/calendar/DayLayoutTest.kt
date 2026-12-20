package com.supernova.launcher.k4cher.campo.calendar

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class DayLayoutTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val day = LocalDate.of(2026, 12, 20)

    private fun at(time: String, on: LocalDate = day) =
        on.atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()

    private fun event(id: Long, from: String, to: String, on: LocalDate = day, allDay: Boolean = false) =
        DayEvent(id, "e$id", "", at(from, on), at(to, on), allDay)

    @Test
    fun `on keeps events touching the day in start order`() {
        val events = listOf(
            event(1, "10:00", "11:00"),
            event(2, "08:00", "09:00"),
            event(3, "23:00", "23:30", on = day.minusDays(1)),
            DayEvent(4, "night", "", at("23:00", day.minusDays(1)), at("01:00"), false),
            event(5, "00:00", "00:00", on = day.plusDays(1)),
            DayEvent(6, "all day", "", at("00:00"), at("00:00", day.plusDays(1)), true)
        )
        assertEquals(listOf(4L, 6L, 2L, 1L), DayLayout.on(events, day, zone).map { it.id })
    }

    @Test
    fun `span clips to the day in minutes`() {
        val night = DayEvent(1, "", "", at("22:00", day.minusDays(1)), at("01:30"), false)
        assertEquals(DayLayout.Span(0, 90), DayLayout.span(night, day, zone))
        val late = DayEvent(2, "", "", at("23:00"), at("02:00", day.plusDays(1)), false)
        assertEquals(DayLayout.Span(23 * 60, 24 * 60), DayLayout.span(late, day, zone))
    }

    @Test
    fun `hours default to 8 to 24 and stretch for early events`() {
        assertEquals(8..24, DayLayout.hours(emptyList()))
        assertEquals(8..24, DayLayout.hours(listOf(DayLayout.Span(9 * 60, 10 * 60))))
        assertEquals(6..24, DayLayout.hours(listOf(DayLayout.Span(6 * 60 + 30, 7 * 60))))
        assertEquals(0..24, DayLayout.hours(listOf(DayLayout.Span(0, 30))))
    }

    @Test
    fun `y maps minutes onto the field`() {
        assertEquals(0f, DayLayout.y(8 * 60, 8..24, 160f))
        assertEquals(10f, DayLayout.y(9 * 60, 8..24, 160f))
        assertEquals(160f, DayLayout.y(24 * 60, 8..24, 160f))
    }

    @Test
    fun `overlapping events share columns, separate ones get the full width`() {
        val a = event(1, "09:00", "11:00")
        val b = event(2, "10:00", "12:00")
        val c = event(3, "11:00", "12:00")
        val d = event(4, "13:00", "14:00")
        val placed = DayLayout.place(listOf(a, b, c, d).map { it to DayLayout.span(it, day, zone) })
        val byId = placed.associate { it.event.id to (it.column to it.columns) }
        assertEquals(0 to 2, byId[1])
        assertEquals(1 to 2, byId[2])
        // c starts as a ends: it takes a's column back.
        assertEquals(0 to 2, byId[3])
        assertEquals(0 to 1, byId[4])
    }

    @Test
    fun `the strip runs from today for a week`() {
        val strip = DayLayout.strip(day)
        assertEquals(7, strip.size)
        assertEquals(day, strip.first())
        assertEquals(LocalDate.of(2026, 12, 26), strip.last())
    }
}
