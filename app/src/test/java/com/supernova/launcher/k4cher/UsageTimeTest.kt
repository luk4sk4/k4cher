package com.supernova.launcher.k4cher

import com.supernova.launcher.k4cher.UsageTime.Event
import com.supernova.launcher.k4cher.UsageTime.PAUSED
import com.supernova.launcher.k4cher.UsageTime.RESUMED
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTimeTest {

    @Test
    fun `sums each stretch on screen`() {
        val events = listOf(Event(RESUMED, 100), Event(PAUSED, 400), Event(RESUMED, 1_000), Event(PAUSED, 1_500))
        assertEquals(800L, UsageTime.foregroundMillis(events, start = 0, now = 2_000))
    }

    @Test
    fun `switching between its own activities is one stretch`() {
        // A resumes, B resumes over it before A's pause arrives, B leaves at 600.
        val events = listOf(
            Event(RESUMED, 100, "A"), Event(RESUMED, 200, "B"), Event(PAUSED, 250, "A"), Event(PAUSED, 600, "B")
        )
        assertEquals(500L, UsageTime.foregroundMillis(events, start = 0, now = 1_000))
        // The usual order: A pauses, then B resumes a moment later.
        val usual = listOf(
            Event(RESUMED, 100, "A"), Event(PAUSED, 200, "A"), Event(RESUMED, 210, "B"), Event(PAUSED, 600, "B")
        )
        assertEquals(490L, UsageTime.foregroundMillis(usual, start = 0, now = 1_000))
    }

    @Test
    fun `on screen since before midnight counts from midnight`() {
        val events = listOf(Event(PAUSED, 300), Event(RESUMED, 500), Event(PAUSED, 600))
        assertEquals(400L, UsageTime.foregroundMillis(events, start = 0, now = 1_000))
    }

    @Test
    fun `still on screen counts up to now`() {
        assertEquals(700L, UsageTime.foregroundMillis(listOf(Event(RESUMED, 300)), start = 0, now = 1_000))
    }

    @Test
    fun `other event types are ignored`() {
        val events = listOf(Event(7, 50), Event(RESUMED, 100), Event(23, 150), Event(PAUSED, 200))
        assertEquals(100L, UsageTime.foregroundMillis(events, start = 0, now = 1_000))
    }

    @Test
    fun `no events is no time`() {
        assertEquals(0L, UsageTime.foregroundMillis(emptyList(), start = 0, now = 1_000))
    }

    @Test
    fun `hours and minutes round down`() {
        assertEquals(1L to 12L, UsageTime.hoursAndMinutes((72 * 60 + 59) * 1_000L))
        assertEquals(0L to 0L, UsageTime.hoursAndMinutes(59_000))
    }

    @Test
    fun `each package is summed apart from one stream`() {
        val events = listOf(
            "a" to Event(RESUMED, 100, "A"), "a" to Event(PAUSED, 300, "A"),
            "b" to Event(RESUMED, 300, "B"), "b" to Event(PAUSED, 1_000, "B"),
            "a" to Event(RESUMED, 1_000, "A")
        )
        assertEquals(mapOf("a" to 1_200L, "b" to 700L), UsageTime.foregroundByPackage(events, start = 0, now = 2_000))
        assertEquals(emptyMap<String, Long>(), UsageTime.foregroundByPackage(emptyList(), start = 0, now = 1))
    }
}
