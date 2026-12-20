package com.supernova.launcher.k4cher.campo.panel

import android.app.Notification
import com.supernova.launcher.k4cher.CensorLevel
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchingTest {

    private val times = Batching.DEFAULT_TIMES
    private val own = "dev.k4cher"
    private fun at(hour: Int, minute: Int = 0, day: Int = 21) = LocalDateTime.of(2026, 12, day, hour, minute)
    private fun note(
        pkg: String = "com.instagram.android",
        level: CensorLevel = CensorLevel.CENSORED,
        ongoing: Boolean = false,
        category: String? = Notification.CATEGORY_SOCIAL
    ) = Batching.Incoming(pkg, level, ongoing, category)

    @Test
    fun `a censored app's notification waits`() {
        assertTrue(Batching.holds(note(), own, at(9, 30), times))
    }

    @Test
    fun `free and half apps, ongoing ones and k4cher's own never wait`() {
        assertFalse(Batching.holds(note(level = CensorLevel.FREE), own, at(9), times))
        assertFalse(Batching.holds(note(level = CensorLevel.HALF), own, at(9), times))
        assertFalse(Batching.holds(note(ongoing = true), own, at(9), times))
        assertFalse(Batching.holds(note(pkg = own), own, at(9), times))
        assertFalse(Batching.holds(note(pkg = "android"), own, at(9), times))
    }

    @Test
    fun `calls, alarms, reminders, events, directions and rides never wait`() {
        listOf(
            Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_REMINDER,
            Notification.CATEGORY_EVENT, Notification.CATEGORY_NAVIGATION, Notification.CATEGORY_TRANSPORT
        ).forEach { assertFalse(it, Batching.holds(note(category = it), own, at(9), times)) }
    }

    @Test
    fun `nothing waits within ten minutes of a delivery`() {
        assertFalse(Batching.holds(note(), own, at(11, 51), times))
        assertFalse(Batching.holds(note(), own, at(18, 10), times))
        assertTrue(Batching.holds(note(), own, at(18, 11), times))
        // Across midnight too.
        assertTrue(Batching.nearDelivery(at(23, 55), listOf(LocalTime.of(0, 5))))
    }

    @Test
    fun `the next delivery is later today, or tomorrow's first`() {
        assertEquals(at(12), Batching.nextDelivery(at(9, 30), times))
        assertEquals(at(18), Batching.nextDelivery(at(12, 0), times))
        assertEquals(at(12, day = 22), Batching.nextDelivery(at(20), times))
        assertEquals(150 * 60_000L, Batching.millisUntilNext(at(9, 30), times))
    }

    @Test
    fun `times round-trip, sorted, with the defaults when none are readable`() {
        assertEquals("12:00,18:00", Batching.encode(times))
        assertEquals(listOf(LocalTime.of(9, 0), LocalTime.of(21, 30)), Batching.decode("21:30, 09:00"))
        assertEquals(times, Batching.decode("nonsense"))
        assertEquals(times, Batching.decode(null))
    }
}
