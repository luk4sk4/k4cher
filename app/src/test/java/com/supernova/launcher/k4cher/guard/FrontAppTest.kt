package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.UsageTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrontAppTest {

    private fun resumed(at: Long, screen: String = "A") = UsageTime.Event(UsageTime.RESUMED, at, screen)
    private fun paused(at: Long, screen: String = "A") = UsageTime.Event(UsageTime.PAUSED, at, screen)
    private fun left(vararg events: UsageTime.Event) = FrontApp.paused(events.toList(), 10_000, 1_000)

    @Test
    fun `an app paused and not back was left`() {
        assertTrue(left(resumed(2_000), paused(5_000)))
        assertTrue(left(paused(5_000)))
        // What follows a pause (its stop) changes nothing.
        assertTrue(left(paused(5_000), UsageTime.Event(23, 5_500, "A")))
    }

    @Test
    fun `an app in use, or with nothing said lately, was not`() {
        assertFalse(left())
        assertFalse(left(resumed(2_000)))
        assertFalse(left(paused(5_000), resumed(5_200, "B")))
    }

    @Test
    fun `a pause just now may be one screen giving way to the next`() {
        assertFalse(left(resumed(2_000), paused(9_500)))
    }
}
