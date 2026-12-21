package com.supernova.launcher.k4cher.extras

import com.supernova.launcher.k4cher.CensorLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrayRulesTest {

    private val on = Extras(grayOn = true)
    private val user = GrayRules.Saved("0", "12")

    @Test
    fun `grey only for a censored app the guard looks after, and only when on`() {
        assertTrue(GrayRules.wanted(on, CensorLevel.CENSORED, guarded = true))
        assertFalse(GrayRules.wanted(Extras(), CensorLevel.CENSORED, guarded = true))
        assertFalse(GrayRules.wanted(on, CensorLevel.CENSORED, guarded = false))
        assertFalse(GrayRules.wanted(on, null, guarded = false))
        assertFalse(GrayRules.wanted(on, CensorLevel.FREE, guarded = true))
    }

    @Test
    fun `half apps turn grey only when asked`() {
        assertFalse(GrayRules.wanted(on, CensorLevel.HALF, guarded = true))
        assertTrue(GrayRules.wanted(on.copy(grayHalf = true), CensorLevel.HALF, guarded = true))
        assertFalse(GrayRules.wanted(on.copy(grayHalf = true), CensorLevel.FREE, guarded = true))
    }

    @Test
    fun `the user's values are saved before the grey and given back after`() {
        assertEquals(GrayRules.Step.Apply(user), GrayRules.step(want = true, saved = null, current = user))
        val grey = GrayRules.Saved("1", "0")
        assertEquals(GrayRules.Step.Keep, GrayRules.step(want = true, saved = user, current = grey))
        assertEquals(GrayRules.Step.Restore(user), GrayRules.step(want = false, saved = user, current = user))
        assertEquals(GrayRules.Step.Keep, GrayRules.step(want = false, saved = null, current = user))
    }

    @Test
    fun `saved values round-trip, never-set ones included`() {
        assertEquals(user, GrayRules.Saved.decode(user.encode()))
        val unset = GrayRules.Saved(null, null)
        assertEquals(unset, GrayRules.Saved.decode(unset.encode()))
        assertNull(GrayRules.Saved.decode(null))
        assertNull(GrayRules.Saved.decode("nonsense"))
    }
}
