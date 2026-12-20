package com.supernova.launcher.k4cher

import org.junit.Assert.assertEquals
import org.junit.Test

class GatePolicyTest {

    @Test
    fun `censored wait doubles per open today and caps at sixty`() {
        val waits = (0..6).map { GatePolicy.waitSeconds(CensorLevel.CENSORED, it) }
        assertEquals(listOf(5, 10, 20, 40, 60, 60, 60), waits)
        assertEquals(60, GatePolicy.waitSeconds(CensorLevel.CENSORED, 1_000))
    }

    @Test
    fun `half wait is the same every time and free has none`() {
        assertEquals(3, GatePolicy.waitSeconds(CensorLevel.HALF, 0))
        assertEquals(3, GatePolicy.waitSeconds(CensorLevel.HALF, 50))
        assertEquals(0, GatePolicy.waitSeconds(CensorLevel.FREE, 50))
    }

    @Test
    fun `apps default to censored and the launcher itself is free`() {
        val levels = mapOf("com.android.chrome" to CensorLevel.HALF)
        assertEquals(CensorLevel.CENSORED, GatePolicy.levelOf("com.instagram.android", levels, "dev.k4cher"))
        assertEquals(CensorLevel.HALF, GatePolicy.levelOf("com.android.chrome", levels, "dev.k4cher"))
        assertEquals(CensorLevel.FREE, GatePolicy.levelOf("dev.k4cher", levels, "dev.k4cher"))
    }

    @Test
    fun `levels round trip and censored entries are not stored`() {
        val levels = mapOf("a.b" to CensorLevel.FREE, "c.d" to CensorLevel.HALF, "e.f" to CensorLevel.CENSORED)
        val raw = GatePolicy.encodeLevels(levels)
        assertEquals(setOf("a.b=FREE", "c.d=HALF"), raw)
        assertEquals(levels - "e.f", GatePolicy.decodeLevels(raw))
    }

    @Test
    fun `unreadable level entries are dropped`() {
        assertEquals(emptyMap<String, CensorLevel>(), GatePolicy.decodeLevels(setOf("x", "=FREE", "a.b=NOPE")))
        assertEquals(emptyMap<String, CensorLevel>(), GatePolicy.decodeLevels(null))
    }

    @Test
    fun `opens reset on a new day and count per app`() {
        val opens = GatePolicy.Opens("2026-12-20", mapOf("a.b" to 2)).today("2026-12-20").plus("a.b").plus("c.d")
        assertEquals(3, opens.of("a.b"))
        assertEquals(1, opens.of("c.d"))
        assertEquals(0, opens.today("2026-12-21").of("a.b"))
    }

    @Test
    fun `opens round trip`() {
        val opens = GatePolicy.Opens("2026-12-20", mapOf("a.b" to 2, "c.d" to 7))
        val back = GatePolicy.decodeOpens("2026-12-20", GatePolicy.encodeOpens(opens))
        assertEquals(opens, back)
        assertEquals(emptyMap<String, Int>(), GatePolicy.decodeOpens("d", setOf("a.b=x", "=3")).counts)
    }
}
