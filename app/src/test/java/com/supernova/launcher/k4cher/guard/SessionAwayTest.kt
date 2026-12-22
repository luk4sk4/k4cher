package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.UsageTime
import com.supernova.launcher.k4cher.guard.SessionAway.Seen
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionAwayTest {

    private fun event(type: Int, at: Long, screen: String = "A") = UsageTime.Event(type, at, screen)

    @Test
    fun `an app stopped, or never seen, is gone`() {
        assertEquals(Seen.GONE, SessionAway.seen(emptyList()))
        assertEquals(Seen.GONE, SessionAway.seen(listOf(event(1, 1), event(2, 2), event(23, 3))))
    }

    @Test
    fun `paused and not stopped floats over the rest`() {
        assertEquals(Seen.FLOATING, SessionAway.seen(listOf(event(1, 1), event(2, 2))))
        // Another of its screens stopped long before changes nothing.
        assertEquals(Seen.FLOATING, SessionAway.seen(listOf(event(23, 1, "B"), event(1, 2), event(2, 3))))
    }

    @Test
    fun `still resumed is beside another app`() {
        assertEquals(Seen.BESIDE, SessionAway.seen(listOf(event(2, 1), event(1, 2))))
    }
}
