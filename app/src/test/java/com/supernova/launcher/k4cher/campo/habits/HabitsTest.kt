package com.supernova.launcher.k4cher.campo.habits

import com.supernova.launcher.k4cher.campo.habits.Habits.Today
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HabitsTest {

    private val today = LocalDate.of(2026, 12, 21)
    private val minute = 60_000L
    private fun ago(days: Long) = today.minusDays(days)

    @Test
    fun `a streak counts the days in a row up to today`() {
        val done = setOf(today, ago(1), ago(2))
        assertEquals(3, Habits.streak(done, today, Today.DONE))
    }

    @Test
    fun `today not done yet keeps yesterday's streak until the day ends`() {
        val done = setOf(ago(1), ago(2))
        assertEquals(2, Habits.streak(done, today, Today.PENDING))
    }

    @Test
    fun `one missed day is forgiven and adds nothing`() {
        assertEquals(2, Habits.streak(setOf(ago(2), ago(3)), today, Today.PENDING))
        assertEquals(3, Habits.streak(setOf(ago(2), ago(3)), today, Today.DONE))
        assertEquals(2, Habits.streak(setOf(ago(1), ago(2)), today, Today.MISSED))
    }

    @Test
    fun `a second miss within the week breaks the streak`() {
        assertEquals(0, Habits.streak(setOf(ago(3), ago(4)), today, Today.PENDING))
        // Missed 2 and 5 days ago.
        assertEquals(3, Habits.streak(setOf(ago(1), ago(3), ago(4), ago(6)), today, Today.PENDING))
        // Lost today and yesterday.
        assertEquals(0, Habits.streak(setOf(ago(2)), today, Today.MISSED))
    }

    @Test
    fun `a miss a week apart is forgiven again`() {
        val done = (1L..20L).filter { it != 3L && it != 10L }.map(::ago).toSet()
        assertEquals(18, Habits.streak(done, today, Today.PENDING))
        val sooner = (1L..20L).filter { it != 3L && it != 9L }.map(::ago).toSet()
        assertEquals(7, Habits.streak(sooner, today, Today.PENDING))
    }

    @Test
    fun `nothing done is no streak`() {
        assertEquals(0, Habits.streak(emptySet(), today, Today.PENDING))
    }

    @Test
    fun `ticking twice takes the tick back, and only today's`() {
        val book = HabitBook(listOf(Habit("a", "leer", done = setOf(ago(1).toString()))))
        val ticked = Habits.toggle(book, "a", today)
        assertEquals(setOf(ago(1).toString(), today.toString()), ticked.habits[0].done)
        assertEquals(Today.DONE, Habits.manualToday(ticked.habits[0], today))
        val back = Habits.toggle(ticked, "a", today)
        assertEquals(setOf(ago(1).toString()), back.habits[0].done)
        assertEquals(Today.PENDING, Habits.manualToday(back.habits[0], today))
    }

    @Test
    fun `the automatic habit can't be ticked by hand`() {
        val book = Habits.first("auto", "día sin pasarte")
        assertEquals(book, Habits.toggle(book, "auto", today))
    }

    @Test
    fun `the automatic habit is lost today once over the limit`() {
        assertEquals(Today.PENDING, Habits.autoToday(120 * minute, 120))
        assertEquals(Today.MISSED, Habits.autoToday(120 * minute + 1, 120))
    }

    @Test
    fun `past days are settled from their use, today and settled days left alone`() {
        val book = Habits.first("auto", "día sin pasarte").copy(autoDays = mapOf(ago(3).toString() to false))
        val settled = Habits.settle(
            book,
            mapOf(ago(3) to 0L, ago(2) to 30 * minute, ago(1) to 150 * minute, today to 0L),
            today
        )
        assertEquals(
            mapOf(ago(3).toString() to false, ago(2).toString() to true, ago(1).toString() to false),
            settled.autoDays
        )
        val auto = settled.habits.single()
        assertEquals(setOf(ago(2)), Habits.doneDays(settled, auto))
    }

    @Test
    fun `the automatic streak runs over settled days and today's pending state`() {
        val book = Habits.first("auto", "día sin pasarte")
        val settled = Habits.settle(book, mapOf(ago(1) to 0L, ago(2) to 60 * minute, ago(3) to 200 * minute), today)
        val auto = settled.habits.single()
        assertEquals(2, Habits.streak(Habits.doneDays(settled, auto), today, Habits.autoToday(10 * minute, 120)))
        // Over the limit today: this week's forgiven day.
        assertEquals(2, Habits.streak(Habits.doneDays(settled, auto), today, Habits.autoToday(130 * minute, 120)))
    }

    @Test
    fun `a stricter limit later doesn't rewrite days already settled`() {
        val book = Habits.settle(Habits.first("auto", "x"), mapOf(ago(1) to 100 * minute), today)
        val stricter = book.copy(limitMinutes = 60)
        val next = Habits.settle(stricter, mapOf(ago(1) to 100 * minute, ago(2) to 100 * minute), today)
        assertTrue(next.autoDays.getValue(ago(1).toString()))
        assertFalse(next.autoDays.getValue(ago(2).toString()))
    }

    @Test
    fun `editing trims names, drops blank ones and keeps at most six`() {
        val book = Habits.first("auto", "día sin pasarte")
        val draft = listOf(Habit("a", "  leer "), Habit("b", " ")) + book.habits +
            (1..8).map { Habit("x$it", "hábito $it") }
        val edited = Habits.edited(book, draft, limitMinutes = 90)
        assertEquals(Habits.MAX, edited.habits.size)
        assertEquals(listOf("leer", "día sin pasarte"), edited.habits.take(2).map { it.title })
        assertEquals(90, edited.limitMinutes)
    }

    @Test
    fun `moving a habit up and down, never past the ends`() {
        val list = listOf(Habit("a", "a"), Habit("b", "b"), Habit("c", "c"))
        assertEquals(listOf("b", "a", "c"), Habits.move(list, "b", up = true).map { it.id })
        assertEquals(listOf("a", "c", "b"), Habits.move(list, "b", up = false).map { it.id })
        assertEquals(list, Habits.move(list, "a", up = true))
        assertEquals(list, Habits.move(list, "c", up = false))
    }
}
