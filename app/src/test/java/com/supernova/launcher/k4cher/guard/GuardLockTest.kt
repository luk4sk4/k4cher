package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.CensorLevel.CENSORED
import com.supernova.launcher.k4cher.CensorLevel.FREE
import com.supernova.launcher.k4cher.CensorLevel.HALF
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardLockTest {

    @Test
    fun `only a freer level is looser`() {
        assertTrue(GuardLock.isLooser(CENSORED, FREE))
        assertTrue(GuardLock.isLooser(CENSORED, HALF))
        assertTrue(GuardLock.isLooser(HALF, FREE))
        assertFalse(GuardLock.isLooser(FREE, CENSORED))
        assertFalse(GuardLock.isLooser(HALF, HALF))
    }

    @Test
    fun `only the schedule that runs is kept, never the others`() {
        val blocks = listOf(Block(1L, null, ""), Block(2L, "night", "noche"))
        assertTrue(GuardLock.runs(blocks, "night"))
        assertFalse(GuardLock.runs(blocks, "class"))
        assertFalse(GuardLock.runs(emptyList(), "night"))
    }
}
