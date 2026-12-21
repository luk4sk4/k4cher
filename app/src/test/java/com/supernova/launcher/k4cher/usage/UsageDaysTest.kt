package com.supernova.launcher.k4cher.usage

import com.supernova.launcher.k4cher.UsageTime.Event
import com.supernova.launcher.k4cher.UsageTime.PAUSED
import com.supernova.launcher.k4cher.UsageTime.RESUMED
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class UsageDaysTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val monday = LocalDate.of(2026, 12, 14)
    private val tuesday = monday.plusDays(1)
    private val days = listOf(monday, tuesday)

    private fun at(day: LocalDate, hour: Int, minute: Int = 0): Long =
        day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private val endOfTuesday = at(tuesday, 23, 59)
    private val minute = 60_000L

    private fun app(pkg: String, type: Int, time: Long, activity: String = "") = pkg to Event(type, time, activity)

    @Test
    fun `time is summed per app and per day`() {
        val events = listOf(
            app("a", RESUMED, at(monday, 10)), app("a", PAUSED, at(monday, 10, 30)),
            app("b", RESUMED, at(monday, 11)), app("b", PAUSED, at(monday, 11, 5)),
            app("a", RESUMED, at(tuesday, 9)), app("a", PAUSED, at(tuesday, 9, 20))
        )
        val (mon, tue) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(mapOf("a" to 30 * minute, "b" to 5 * minute), mon.millis)
        assertEquals(mapOf("a" to 20 * minute), tue.millis)
        assertEquals(35 * minute, mon.totalMillis)
    }

    @Test
    fun `a stretch across midnight is split between the days and opened on the first`() {
        val events = listOf(app("a", RESUMED, at(monday, 23, 50)), app("a", PAUSED, at(tuesday, 0, 15)))
        val (mon, tue) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(10 * minute, mon.millis["a"])
        assertEquals(15 * minute, tue.millis["a"])
        assertEquals(1, mon.opens["a"])
        assertEquals(null, tue.opens["a"])
    }

    @Test
    fun `on screen since before the first day counts from its midnight but is no open`() {
        val events = listOf(app("a", PAUSED, at(monday, 0, 40)))
        val (mon, _) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(40 * minute, mon.millis["a"])
        assertEquals(null, mon.opens["a"])
    }

    @Test
    fun `still on screen counts up to now and nothing after`() {
        val now = at(tuesday, 12)
        val events = listOf(app("a", RESUMED, at(tuesday, 11, 30)))
        val (_, tue) = UsageDays.build(events, emptyList(), days, zone, now)
        assertEquals(30 * minute, tue.millis["a"])
        assertEquals(1, tue.opens["a"])
    }

    @Test
    fun `opens count each return, but a moment away is the same open`() {
        val events = listOf(
            app("a", RESUMED, at(monday, 10)), app("a", PAUSED, at(monday, 10, 10)),
            // A permission dialog: gone two seconds, then back.
            app("a", RESUMED, at(monday, 10, 10) + 2_000), app("a", PAUSED, at(monday, 10, 20)),
            app("a", RESUMED, at(monday, 15)), app("a", PAUSED, at(monday, 15, 5))
        )
        val (mon, _) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(2, mon.opens["a"])
        assertEquals(25 * minute - 2_000, mon.millis["a"])
    }

    @Test
    fun `moving between an app's own screens is one open`() {
        val events = listOf(
            app("a", RESUMED, at(monday, 10), "Main"), app("a", PAUSED, at(monday, 10, 1), "Main"),
            app("a", RESUMED, at(monday, 10, 1) + 100, "Detail"), app("a", PAUSED, at(monday, 10, 6), "Detail")
        )
        val (mon, _) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(1, mon.opens["a"])
    }

    @Test
    fun `unlocks are the keyguard going away, per day`() {
        val system = listOf(
            Event(UsageDays.SCREEN_INTERACTIVE, at(monday, 8)),
            Event(UsageDays.KEYGUARD_HIDDEN, at(monday, 8, 1)),
            Event(UsageDays.KEYGUARD_SHOWN, at(monday, 9)),
            Event(UsageDays.SCREEN_INTERACTIVE, at(monday, 12)),
            Event(UsageDays.KEYGUARD_HIDDEN, at(monday, 12)),
            Event(UsageDays.KEYGUARD_HIDDEN, at(tuesday, 7))
        )
        val (mon, tue) = UsageDays.build(emptyList(), system, days, zone, endOfTuesday)
        assertEquals(2, mon.unlocks)
        assertEquals(1, tue.unlocks)
    }

    @Test
    fun `without a lock screen the screen coming on is the unlock`() {
        val system = listOf(
            Event(UsageDays.SCREEN_INTERACTIVE, at(monday, 8)),
            Event(UsageDays.SCREEN_INTERACTIVE, at(monday, 20))
        )
        val (mon, _) = UsageDays.build(emptyList(), system, days, zone, endOfTuesday)
        assertEquals(2, mon.unlocks)
    }

    @Test
    fun `a day with no events at all is not recorded`() {
        val events = listOf(app("a", RESUMED, at(tuesday, 9)), app("a", PAUSED, at(tuesday, 9, 1)))
        val (mon, tue) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertFalse(mon.recorded)
        assertTrue(tue.recorded)
    }

    @Test
    fun `a stretch over a whole day fills it and keeps the day recorded`() {
        val wednesday = tuesday.plusDays(1)
        val events = listOf(app("a", RESUMED, at(monday, 23)), app("a", PAUSED, at(wednesday, 1)))
        // The phone keeps recording meanwhile, so it was never asleep.
        val alive = (0..4).map { Event(UsageDays.KEYGUARD_HIDDEN, at(tuesday, 2 + it * 5)) }
        val result = UsageDays.build(events, alive, listOf(monday, tuesday, wednesday), zone, at(wednesday, 2))
        assertEquals(24 * 60 * minute, result[1].millis["a"])
        assertTrue(result[1].recorded)
        assertEquals(minute * 60, result[2].millis["a"])
    }

    @Test
    fun `a pause that never came ends when another app comes up`() {
        val events = listOf(
            app("a", RESUMED, at(monday, 10)),
            // The launcher, not counted itself, comes up: a was killed.
            app("home", RESUMED, at(monday, 10, 5)), app("home", PAUSED, at(monday, 10, 6)),
            app("b", RESUMED, at(monday, 10, 6)), app("b", PAUSED, at(monday, 10, 16))
        )
        val (mon, _) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday, counted = setOf("a", "b"))
        assertEquals(mapOf("a" to 5 * minute, "b" to 10 * minute), mon.millis)
        assertFalse("home" in mon.opens)
    }

    @Test
    fun `the screen going off or the phone restarting ends any stretch`() {
        val events = listOf(app("a", RESUMED, at(monday, 22)), app("b", RESUMED, at(tuesday, 8)))
        val system = listOf(
            Event(UsageDays.SCREEN_NON_INTERACTIVE, at(monday, 22, 30)),
            Event(UsageDays.DEVICE_STARTUP, at(tuesday, 8, 20))
        )
        val (mon, tue) = UsageDays.build(events, system, days, zone, endOfTuesday)
        assertEquals(30 * minute, mon.millis["a"])
        assertEquals(null, tue.millis["a"])
        assertEquals(20 * minute, tue.millis["b"])
    }

    @Test
    fun `a stretch left open over a long silence ends where the phone went quiet`() {
        // Resumed on Monday, then nothing at all until Tuesday's other app.
        val events = listOf(
            app("a", RESUMED, at(monday, 9)), app("a", RESUMED, at(monday, 9, 30), "Other"),
            app("b", RESUMED, at(tuesday, 12)), app("b", PAUSED, at(tuesday, 12, 10))
        )
        val (mon, tue) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(30 * minute, mon.millis["a"])
        assertEquals(null, tue.millis["a"])
        assertEquals(10 * minute, tue.millis["b"])
    }

    @Test
    fun `a stretch carried in from before the window ends if nothing follows for long`() {
        val events = listOf(app("a", PAUSED, at(tuesday, 10)))
        val (mon, tue) = UsageDays.build(events, emptyList(), days, zone, endOfTuesday)
        assertEquals(null, mon.millis["a"])
        assertEquals(null, tue.millis["a"])
    }

    @Test
    fun `no days is no result`() {
        assertEquals(emptyList<UsageDays.Day>(), UsageDays.build(emptyList(), emptyList(), emptyList(), zone, 0))
    }
}
