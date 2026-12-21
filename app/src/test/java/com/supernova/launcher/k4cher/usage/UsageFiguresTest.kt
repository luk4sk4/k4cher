package com.supernova.launcher.k4cher.usage

import com.supernova.launcher.k4cher.CensorLevel
import com.supernova.launcher.k4cher.campo.centralita.CentralitaWire
import com.supernova.launcher.k4cher.campo.centralita.DailySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UsageFiguresTest {

    private val minute = 60_000L
    private val day = UsageDays.Day(
        date = LocalDate.of(2026, 12, 21),
        millis = mapOf("insta" to 72 * minute, "kindle" to 30 * minute, "maps" to 5 * minute, "clock" to 20_000L),
        opens = mapOf("insta" to 7, "kindle" to 1, "maps" to 2, "clock" to 1, "bank" to 1),
        unlocks = 23,
        recorded = true
    )
    private val levels = mapOf("insta" to CensorLevel.CENSORED, "maps" to CensorLevel.FREE)
    private val levelOf = { pkg: String -> levels[pkg] ?: CensorLevel.HALF }

    @Test
    fun `totals add k4cher's reader to the screen and the reading apps to reading`() {
        val totals = UsageFigures.totals(day, ownReadingMs = 10 * minute, isReadingApp = { it == "kindle" }, levelOf)
        assertEquals(117 * minute + 20_000L, totals.screenMs)
        assertEquals(40 * minute, totals.readingMs)
        assertEquals(72 * minute, totals.censoredMs)
    }

    @Test
    fun `top apps by minutes, then opens, leaving out what barely showed`() {
        val top = UsageFigures.top(day, limit = 10).map { it.packageName to it.minutes }
        assertEquals(listOf("insta" to 72, "kindle" to 30, "maps" to 5, "clock" to 0, "bank" to 0), top)
        assertEquals(2, UsageFigures.top(day, limit = 2).size)
    }

    @Test
    fun `the limit is inclusive`() {
        assertTrue(UsageFigures.underLimit(120 * minute, 120))
        assertFalse(UsageFigures.underLimit(120 * minute + 1, 120))
    }

    @Test
    fun `the Centralita's summary says the same numbers as the uso screen`() {
        val summary = DailySummary.build(
            DailySummary.Day(day, 10 * minute, isReadingApp = { it == "kindle" }, labelOf = String::uppercase)
        )
        assertEquals("2026-12-21", summary.date)
        assertEquals(117, summary.screenMinutes)
        assertEquals(40, summary.readingMinutes)
        assertEquals(CentralitaWire.AppUse("INSTA", 72, 7), summary.apps.first())
        assertEquals(UsageFigures.top(day, DailySummary.TOP_APPS).size, summary.apps.size)
    }
}
