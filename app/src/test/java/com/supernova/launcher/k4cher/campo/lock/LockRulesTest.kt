package com.supernova.launcher.k4cher.campo.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockRulesTest {

    @Test
    fun `it comes up only with CAMPO and the setting on, and never in a call`() {
        assertTrue(LockRules.showAtScreenOff(campoOn = true, settingOn = true, inCall = false))
        assertFalse(LockRules.showAtScreenOff(campoOn = true, settingOn = false, inCall = false))
        assertFalse(LockRules.showAtScreenOff(campoOn = false, settingOn = true, inCall = false))
        assertFalse(LockRules.showAtScreenOff(campoOn = true, settingOn = true, inCall = true))
    }

    @Test
    fun `with the screen on it stays only over a locked keyguard`() {
        assertTrue(LockRules.mayStay(screenOn = true, keyguardLocked = true))
        assertFalse(LockRules.mayStay(screenOn = true, keyguardLocked = false))
    }

    @Test
    fun `with the screen off nothing is decided yet`() {
        // The keyguard may lock a moment after the screen goes off.
        assertTrue(LockRules.mayStay(screenOn = false, keyguardLocked = false))
        assertTrue(LockRules.mayStay(screenOn = false, keyguardLocked = true))
    }

    @Test
    fun `a long swipe up or a quick flick unlocks, a short drag does not`() {
        val distance = 300f
        val fling = 1000f
        assertTrue(LockRules.isUnlockSwipe(-320f, 0f, distance, fling))
        assertTrue(LockRules.isUnlockSwipe(-120f, -2000f, distance, fling))
        assertFalse(LockRules.isUnlockSwipe(-120f, -200f, distance, fling))
        assertFalse(LockRules.isUnlockSwipe(-60f, -3000f, distance, fling))
        assertFalse(LockRules.isUnlockSwipe(400f, 3000f, distance, fling))
    }
}
