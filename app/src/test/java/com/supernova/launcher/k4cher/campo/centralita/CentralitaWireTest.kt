package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.k4cher.usage.UsageDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class CentralitaWireTest {

    private val json = CentralitaWire.json
    private val day = LocalDate.of(2026, 12, 21)

    @Test
    fun `a new task goes with its local id and the contract's names`() {
        val task = Task("local-1", "Comprar servos", day, LocalTime.of(8, 5), updatedAt = 7L)
        val text = json.encodeToString(CentralitaWire.WireTask.serializer(), CentralitaWire.create(task))
        val expected = """{"id":"local-1","title":"Comprar servos","date":"2026-12-21",""" +
            """"time":"08:05","done":false,"updated_at":7}"""
        assertEquals(expected, text)
    }

    @Test
    fun `the probe carries only its time`() {
        val text = json.encodeToString(CentralitaWire.TaskPatch.serializer(), CentralitaWire.probe)
        assertEquals("""{"updated_at":0}""", text)
    }

    @Test
    fun `today reads with unknown fields and a missing card`() {
        val text = """{"tasks":[{"id":"t1","title":"x","date":"2026-12-21","time":null,"done":true,"updated_at":5,""" +
            """"extra":1}],"plan":[{"time":"18:30","title":"sensores"}],"card":null}"""
        val today = json.decodeFromString(CentralitaWire.Today.serializer(), text)
        val remote = CentralitaWire.remote(today.tasks.single())!!
        assertEquals("t1", remote.id)
        assertEquals(true, remote.done)
        assertNull(remote.time)
        assertNull(today.card)
        assertEquals(LocalTime.of(18, 30), CentralitaWire.planTime(today.plan.single()))
    }

    @Test
    fun `a task without id or with a broken date is left out`() {
        assertNull(CentralitaWire.remote(CentralitaWire.WireTask(title = "x", date = "2026-12-21")))
        assertNull(CentralitaWire.remote(CentralitaWire.WireTask(id = "t", title = "x", date = "21/12")))
    }

    @Test
    fun `ids in a path are percent-encoded beyond the safe characters`() {
        assertEquals("abc-_.~9", CentralitaClient.segment("abc-_.~9"))
        assertEquals("a%2Fb%20c%C3%B1", CentralitaClient.segment("a/b cñ"))
    }

    @Test
    fun `the summary is due once a day from nine at night, when on`() {
        val evening = LocalDateTime.of(2026, 12, 21, 21, 5)
        assertEquals(true, DailySummary.isDue(evening, enabled = true, lastSent = "2026-12-20"))
        assertEquals(false, DailySummary.isDue(evening, enabled = true, lastSent = "2026-12-21"))
        assertEquals(false, DailySummary.isDue(evening, enabled = false, lastSent = null))
        assertEquals(false, DailySummary.isDue(evening.withHour(20), enabled = true, lastSent = null))
    }

    @Test
    fun `the summary holds totals and the top apps only`() {
        val minute = 60_000L
        val usage = UsageDays.Day(
            date = day,
            millis = mapOf("ig" to 72 * minute, "kindle" to 30 * minute, "calc" to 10_000L),
            opens = mapOf("ig" to 7),
            unlocks = 12,
            recorded = true
        )
        val day = DailySummary.Day(
            usage = usage,
            ownReadingMs = 15 * minute,
            isReadingApp = { it == "kindle" },
            labelOf = { mapOf("ig" to "Instagram", "kindle" to "Kindle").getValue(it) }
        )
        val summary = DailySummary.build(day)
        assertEquals("2026-12-21", summary.date)
        assertEquals(117, summary.screenMinutes)
        assertEquals(45, summary.readingMinutes)
        assertEquals(
            listOf(CentralitaWire.AppUse("Instagram", 72, 7), CentralitaWire.AppUse("Kindle", 30, 0)),
            summary.apps
        )
    }
}
