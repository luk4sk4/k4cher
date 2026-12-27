package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.UsageTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun `moving inside an app, whichever screen speaks first, does not leave it`() {
        assertFalse(left(resumed(2_000), resumed(5_000, "B"), paused(5_100)))
        assertTrue(left(resumed(2_000), resumed(5_000, "B"), paused(5_100), paused(6_000, "B")))
    }

    @Test
    fun `a pause just now may be one screen giving way to the next`() {
        assertFalse(left(resumed(2_000), paused(9_500)))
    }

    @Test
    fun `a panel over an app leaves that app in front`() {
        val events = listOf("home" to resumed(1_000), "home" to paused(2_000), "lichess" to resumed(2_100))
        assertEquals("lichess", FrontApp.resumed(events, "gamebar"))
        assertEquals("lichess", FrontApp.resumed(events, "lichess"))
        val asking = events + ("com.android.permissioncontroller" to resumed(2_500))
        assertEquals("lichess", FrontApp.resumed(asking, "gamebar"))
        // Nothing opened lately: the caller keeps the app it knew.
        assertNull(FrontApp.resumed(emptyList(), "gamebar"))
    }

    @Test
    fun `an app back from recents is in front, and the one it left is not`() {
        val events = listOf("youtube" to resumed(1_000), "youtube" to paused(3_000), "lichess" to resumed(3_100))
        assertEquals("lichess", FrontApp.resumed(events, "lichess"))
        // A last window of the app being left.
        assertEquals("lichess", FrontApp.resumed(events, "youtube"))
    }

    @Test
    fun `beside another app, each is in front when it says so`() {
        val events = listOf("youtube" to resumed(1_000), "lichess" to resumed(3_100))
        assertEquals("youtube", FrontApp.resumed(events, "youtube"))
        assertEquals("lichess", FrontApp.resumed(events, "lichess"))
    }
}
