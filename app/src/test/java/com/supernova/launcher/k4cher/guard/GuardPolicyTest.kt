package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.CensorLevel.CENSORED
import com.supernova.launcher.k4cher.CensorLevel.FREE
import com.supernova.launcher.k4cher.CensorLevel.HALF
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardPolicyTest {

    private val zone = ZoneId.of("Europe/Madrid")
    private val now: ZonedDateTime = LocalDateTime.of(2026, 12, 21, 18, 0).atZone(zone)
    private val nowMs = now.toInstant().toEpochMilli()
    private val min = 60_000L
    private val day = "2026-12-21"

    private fun decide(pkg: String, level: CensorLevel, state: GuardState, essential: Boolean = false) =
        GuardPolicy.decide(pkg, level, essential, state, now)

    @Test
    fun `censored and half apps meet the gate and free apps open`() {
        assertEquals(Verdict.Gate, decide("insta", CENSORED, GuardState()))
        assertEquals(Verdict.Gate, decide("chrome", HALF, GuardState()))
        assertEquals(Verdict.Allow, decide("notes", FREE, GuardState()))
    }

    @Test
    fun `a running session lets the app through until it ends`() {
        val state = GuardPolicy.startSession(GuardState(), "insta", 15, nowMs - 14 * min)
        assertEquals(Verdict.Allow, decide("insta", CENSORED, state))
        assertTrue(GuardPolicy.inSession(state, "insta", nowMs))
        val later = GuardPolicy.startSession(GuardState(), "insta", 15, nowMs - 15 * min)
        assertEquals("ended exactly now", Verdict.Gate, decide("insta", CENSORED, later))
    }

    @Test
    fun `a spent session becomes a rest counted from its end`() {
        val started = GuardPolicy.startSession(GuardState(cooldownMinutes = 10), "insta", 5, nowMs - 8 * min)
        val settled = GuardPolicy.settle(started, nowMs)
        assertTrue(settled.sessions.isEmpty())
        assertEquals(nowMs + 7 * min, settled.cooldowns["insta"])
        assertEquals(Verdict.Cooldown(nowMs + 7 * min), decide("insta", CENSORED, settled))
        assertEquals("rest over", Verdict.Gate, decide("insta", CENSORED, GuardPolicy.settle(started, nowMs + 7 * min)))
    }

    @Test
    fun `no rest when cooldown is zero and spent rests are dropped`() {
        val started = GuardPolicy.startSession(GuardState(cooldownMinutes = 0), "insta", 5, nowMs - 6 * min)
        assertTrue(GuardPolicy.settle(started, nowMs).cooldowns.isEmpty())
        val old = GuardState(cooldowns = mapOf("a" to nowMs - 1, "b" to nowMs + 1))
        assertEquals(setOf("b"), GuardPolicy.settle(old, nowMs).cooldowns.keys)
    }

    @Test
    fun `leaving the end card ends the session now and starts the rest`() {
        val running = GuardPolicy.startSession(GuardState(cooldownMinutes = 10), "insta", 15, nowMs)
        val ended = GuardPolicy.endSession(running, "insta", nowMs + 2 * min)
        assertTrue(ended.sessions.isEmpty())
        assertEquals(nowMs + 12 * min, ended.cooldowns["insta"])
    }

    @Test
    fun `a new session clears the app's rest`() {
        val resting = GuardState(cooldowns = mapOf("insta" to nowMs + min))
        assertFalse("insta" in GuardPolicy.startSession(resting, "insta", 5, nowMs).cooldowns)
    }

    @Test
    fun `extending works once per app per day`() {
        val first = GuardPolicy.extend(GuardState(), "insta", nowMs, day)
        assertEquals(nowMs + GuardState.EXTEND_MINUTES * min, first.sessions["insta"])
        assertFalse(GuardPolicy.canExtend(first, "insta", day))
        assertSame(first, GuardPolicy.extend(first, "insta", nowMs, day))
        assertTrue("another app", GuardPolicy.canExtend(first, "tiktok", day))
        assertTrue("next day", GuardPolicy.canExtend(first, "insta", "2026-12-22"))
        val tomorrow = GuardPolicy.extend(first, "insta", nowMs, "2026-12-22")
        assertEquals(setOf("insta"), tomorrow.extended)
    }

    @Test
    fun `focus blocks everything outside its maleta, censored maleta apps still meet the gate`() {
        val state = GuardState(focus = Focus(nowMs + 30 * min, setOf("maps", "insta")))
        val blocked = decide("tiktok", FREE, state)
        assertEquals(Verdict.Blocked(Block(nowMs + 30 * min, null, "")), blocked)
        assertEquals(Verdict.Allow, decide("maps", FREE, state))
        assertEquals(Verdict.Gate, decide("insta", CENSORED, state))
        assertEquals("ended focus", Verdict.Allow, decide("tiktok", FREE, state.copy(focus = Focus(nowMs, emptySet()))))
    }

    @Test
    fun `essentials are never blocked, gated or resting`() {
        val state = GuardState(
            focus = Focus(nowMs + min, emptySet()), cooldowns = mapOf("dialer" to nowMs + min)
        )
        assertEquals(Verdict.Allow, decide("dialer", CENSORED, state, essential = true))
    }

    @Test
    fun `a schedule running now blocks all but free apps until its end`() {
        val night = Schedule("n", "noche", 17 * 60, 7 * 60, setOf(DayOfWeek.MONDAY))
        val state = GuardState(schedules = listOf(night))
        val end = LocalDateTime.of(2026, 12, 22, 7, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(Verdict.Blocked(Block(end, "n", "noche")), decide("insta", CENSORED, state))
        assertEquals(Verdict.Blocked(Block(end, "n", "noche")), decide("chrome", HALF, state))
        assertEquals(Verdict.Allow, decide("notes", FREE, state))
        assertEquals(Verdict.Gate, decide("insta", CENSORED, state.copy(schedules = listOf(night.copy(on = false)))))
    }

    @Test
    fun `focus is reported before a schedule`() {
        val night = Schedule("n", "noche", 17 * 60, 7 * 60, setOf(DayOfWeek.MONDAY))
        val state = GuardState(schedules = listOf(night), focus = Focus(nowMs + min, emptySet()))
        assertEquals(listOf(null, "n"), GuardPolicy.activeBlocks(state, now).map { it.scheduleId })
    }

    @Test
    fun `a paracaidas ends focus and is spent for the day`() {
        val focus = GuardState(focus = Focus(nowMs + min, emptySet()), parachutesPerDay = 2)
        val block = GuardPolicy.activeBlocks(focus, now).single()
        val used = GuardPolicy.useParachute(focus, block, day)
        assertNull(used.focus)
        assertEquals(1, used.parachutesLeft(day))
        assertEquals("a new day refills", 2, used.parachutesLeft("2026-12-22"))
        val none = used.copy(focus = focus.focus, parachutesUsed = 2)
        assertSame(none, GuardPolicy.useParachute(none, block, day))
        assertEquals(0, none.parachutesLeft(day))
    }

    @Test
    fun `a paracaidas lifts only the schedule's current stretch`() {
        val night = Schedule("n", "noche", 17 * 60, 7 * 60, setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY))
        val state = GuardState(schedules = listOf(night))
        val block = GuardPolicy.activeBlocks(state, now).single()
        val lifted = GuardPolicy.useParachute(state, block, day)
        assertEquals(Verdict.Gate, decide("insta", CENSORED, lifted))
        val tomorrowNight = LocalDateTime.of(2026, 12, 22, 18, 0).atZone(zone)
        val settled = GuardPolicy.settle(lifted, tomorrowNight.toInstant().toEpochMilli())
        assertTrue("lift dropped once spent", settled.skipped.isEmpty())
        val verdict = GuardPolicy.decide("insta", CENSORED, false, lifted, tomorrowNight)
        assertTrue("tuesday's stretch blocks again", verdict is Verdict.Blocked)
    }

    @Test
    fun `settle drops a spent focus`() {
        assertNull(GuardPolicy.settle(GuardState(focus = Focus(nowMs, emptySet())), nowMs).focus)
    }

    @Test
    fun `times and focus round trip and bad entries are dropped`() {
        val times = mapOf("a.b" to 5L, "x=y" to 7L)
        assertEquals(times, GuardCodec.decodeTimes(GuardCodec.encodeTimes(times) + setOf("bad", "=3", "c=")))
        assertNull(GuardCodec.decodeFocus(null, setOf("a")))
        assertNull(GuardCodec.decodeFocus(0, null))
        assertEquals(Focus(9, setOf("a")), GuardCodec.decodeFocus(9, setOf("a")))
    }

    @Test
    fun `foreground events are classified like Defang does`() {
        val homes = setOf("com.android.launcher3")
        val ime = setOf("com.google.android.inputmethod.latin")
        fun kind(pkg: String, cls: String? = null) = Foreground.classify(pkg, cls, "dev.k4cher", ime, homes)
        assertEquals(Foreground.Kind.NONE, kind("dev.k4cher", "x.GateActivity"))
        assertEquals(Foreground.Kind.IGNORE, kind("com.android.systemui"))
        assertEquals(Foreground.Kind.IGNORE, kind("com.google.android.inputmethod.latin"))
        assertEquals(Foreground.Kind.IGNORE, kind("com.android.launcher3", "com.android.quickstep.RecentsActivity"))
        assertEquals(Foreground.Kind.NONE, kind("com.android.launcher3", "Launcher"))
        assertEquals(Foreground.Kind.APP, kind("com.instagram.android", "MainActivity"))
    }

    @Test
    fun `a gate goes up once per app per window`() {
        assertTrue(Foreground.shouldShow("a", null, 0, 1_000, 2_000))
        assertFalse(Foreground.shouldShow("a", "a", 1_000, 2_500, 2_000))
        assertTrue(Foreground.shouldShow("a", "a", 1_000, 3_000, 2_000))
        assertTrue(Foreground.shouldShow("b", "a", 1_000, 1_001, 2_000))
    }

    @Test
    fun `what an app was opened for lasts its session, extended too, and goes with it`() {
        val started = GuardPolicy.startSession(GuardState(), "insta", 5, nowMs, " ver a=b ")
        assertEquals("ver a=b", started.reasons["insta"])
        // Still there once the time is up, for the end card.
        assertEquals("ver a=b", GuardPolicy.settle(started, nowMs + 6 * min).reasons["insta"])
        assertEquals("ver a=b", GuardPolicy.extend(started, "insta", nowMs + 6 * min, day).reasons["insta"])
        assertNull(GuardPolicy.endSession(started, "insta", nowMs + 6 * min).reasons["insta"])
        // Opened again without one, the old one is not shown.
        assertNull(GuardPolicy.startSession(started, "insta", 5, nowMs).reasons["insta"])
        assertEquals(started.reasons, GuardCodec.decodeTexts(GuardCodec.encodeTexts(started.reasons)))
    }
}
