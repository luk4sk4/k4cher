package com.supernova.launcher.k4cher.notify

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
    fun `an essential app's codes and messages never wait`() {
        val sms = note(pkg = "com.google.android.apps.messaging", category = Notification.CATEGORY_MESSAGE)
        assertTrue(Batching.holds(sms, own, at(9), times))
        assertFalse(Batching.holds(sms.copy(essential = true), own, at(9), times))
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

    @Test
    fun `times are added, changed and taken away, never the last one`() {
        val nine = LocalTime.of(9, 0)
        assertEquals(listOf(nine, LocalTime.NOON, LocalTime.of(18, 0)), Batching.withTime(times, null, nine))
        assertEquals(listOf(nine, LocalTime.of(18, 0)), Batching.withTime(times, LocalTime.NOON, nine))
        assertEquals(times, Batching.withTime(times, null, LocalTime.NOON))
        assertEquals(listOf(LocalTime.of(18, 0)), Batching.without(times, LocalTime.NOON))
        assertEquals(listOf(nine), Batching.without(listOf(nine), nine))
    }

    @Test
    fun `what waits is counted per app, most first`() {
        assertEquals(
            listOf("b" to 3, "a" to 1, "c" to 1),
            Batching.tally(listOf("a", "b", "c", "b", "b"))
        )
        assertEquals(emptyList<Pair<String, Int>>(), Batching.tally(emptyList()))
    }
}
