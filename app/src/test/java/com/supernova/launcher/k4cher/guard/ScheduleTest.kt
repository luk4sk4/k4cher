package com.supernova.launcher.k4cher.guard

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTest {

    // 2026-12-21 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)
    private val zone = ZoneId.of("Europe/Madrid")
    private fun zoned(day: Int, hour: Int, minute: Int = 0): ZonedDateTime = at(day, hour, minute).atZone(zone)

    private val night = Schedule("n", "noche", 23 * 60, 7 * 60, setOf(MONDAY, TUESDAY))
    private val work = Schedule("w", "trabajo", 9 * 60, 13 * 60 + 30, setOf(MONDAY))

    @Test
    fun `daytime range runs from start up to but not including end on its days`() {
        assertFalse(work.isActive(at(21, 8, 59)))
        assertTrue(work.isActive(at(21, 9, 0)))
        assertTrue(work.isActive(at(21, 13, 29)))
        assertFalse(work.isActive(at(21, 13, 30)))
        assertFalse("not on tuesday", work.isActive(at(22, 10)))
    }

    @Test
    fun `overnight range belongs to the day it starts on`() {
        assertTrue("monday night", night.isActive(at(21, 23, 30)))
        assertTrue("small hours of tuesday, started monday", night.isActive(at(22, 3)))
        assertTrue("tuesday night", night.isActive(at(22, 23)))
        assertTrue("small hours of wednesday, started tuesday", night.isActive(at(23, 6, 59)))
        assertFalse("ends at seven", night.isActive(at(23, 7)))
        assertFalse("wednesday night is not ticked", night.isActive(at(23, 23, 30)))
        assertFalse("monday small hours belong to sunday, not ticked", night.isActive(at(21, 2)))
        assertFalse("monday afternoon", night.isActive(at(21, 15)))
    }

    @Test
    fun `sunday night runs into monday`() {
        val weekend = night.copy(days = setOf(SATURDAY, SUNDAY))
        assertTrue(weekend.isActive(at(21, 1)))
        assertFalse(weekend.isActive(at(22, 1)))
    }

    @Test
    fun `start equal to end is the whole day and off or dayless never runs`() {
        val allDay = Schedule("a", "", 0, 0, setOf(FRIDAY))
        assertTrue(allDay.isActive(at(25, 0)))
        assertTrue(allDay.isActive(at(25, 23, 59)))
        assertFalse(allDay.isActive(at(26, 0)))
        assertFalse(work.copy(on = false).isActive(at(21, 10)))
        assertFalse(work.copy(days = emptySet()).isActive(at(21, 10)))
    }

    @Test
    fun `occurrence end is the next end time for overnight and daytime ranges`() {
        assertEquals(zoned(22, 7), night.occurrenceEnd(zoned(21, 23, 15)))
        assertEquals(zoned(22, 7), night.occurrenceEnd(zoned(22, 2)))
        assertEquals(zoned(21, 13, 30), work.occurrenceEnd(zoned(21, 10)))
        assertEquals(zoned(26, 0), Schedule("a", "", 0, 0, setOf(FRIDAY)).occurrenceEnd(zoned(25, 12)))
        assertNull(work.occurrenceEnd(zoned(21, 14)))
    }

    @Test
    fun `schedules round trip and bad lines are dropped`() {
        val named = night.copy(name = "a|b", on = false)
        val back = Schedule.decode(Schedule.encode(named))
        assertEquals(named.copy(name = "a b"), back)
        assertNull(Schedule.decode("x|y|1500|0|1|1"))
        assertNull(Schedule.decode("|y|10|0|1|1"))
        assertNull(Schedule.decode("x|y|10"))
        assertEquals(setOf(MONDAY), Schedule.decode("x|y|10|20|1,9,z|1")?.days)
        val list = listOf(night, work)
        assertEquals(list, GuardCodec.decodeSchedules(GuardCodec.encodeSchedules(list) + "\nbroken\n"))
    }
}
