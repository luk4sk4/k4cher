package com.supernova.launcher.k4cher.campo.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TaskListTest {

    private val today = LocalDate.of(2026, 12, 20)

    private fun task(
        id: String,
        date: LocalDate = today,
        time: LocalTime? = null,
        done: Boolean = false,
        deleted: Boolean = false
    ) = Task(id = id, title = id, date = date, time = time, done = done, updatedAt = 0L, deleted = deleted)

    @Test
    fun `today shows today's tasks and undone overdue ones`() {
        val tasks = listOf(
            task("today"),
            task("late", date = today.minusDays(2)),
            task("lateDone", date = today.minusDays(1), done = true),
            task("gone", deleted = true),
            task("tomorrow", date = today.plusDays(1)),
            task("later", date = today.plusDays(2))
        )
        val sections = TaskList.sections(tasks, today)
        assertEquals(listOf("late", "today"), sections.today.map { it.id })
        assertEquals(listOf("tomorrow"), sections.tomorrow.map { it.id })
    }

    @Test
    fun `done today stays, under the undone`() {
        val tasks = listOf(task("a", done = true), task("b"))
        assertEquals(listOf("b", "a"), TaskList.sections(tasks, today).today.map { it.id })
    }

    @Test
    fun `timed tasks come in time order before untimed ones, ties keep their order`() {
        val tasks = listOf(
            task("untimed1"),
            task("late", time = LocalTime.of(18, 30)),
            task("untimed2"),
            task("early", time = LocalTime.of(9, 0))
        )
        assertEquals(listOf("early", "late", "untimed1", "untimed2"), TaskList.ordered(tasks).map { it.id })
    }

    @Test
    fun `overdue is undone and from before today`() {
        assertTrue(TaskList.isOverdue(task("a", date = today.minusDays(1)), today))
        assertFalse(TaskList.isOverdue(task("b", date = today.minusDays(1), done = true), today))
        assertFalse(TaskList.isOverdue(task("c"), today))
    }

    @Test
    fun `add trims the title and refuses a blank one`() {
        val added = TaskList.add(emptyList(), "  Leer  ", today, id = "x", now = 5L)
        assertEquals(listOf(Task("x", "Leer", today, null, false, 5L, false)), added)
        assertNull(TaskList.add(emptyList(), "   ", today, id = "y", now = 5L))
    }

    @Test
    fun `changes stamp only the task they touch`() {
        val tasks = listOf(task("a"), task("b"))
        val toggled = TaskList.toggle(tasks, "a", now = 9L)
        assertEquals(true to 9L, toggled[0].done to toggled[0].updatedAt)
        assertEquals(task("b"), toggled[1])
        val edited = TaskList.edit(tasks, "b", TaskList.Draft(" ", today.plusDays(1), LocalTime.NOON), now = 10L)
        assertEquals(Task("b", "b", today.plusDays(1), LocalTime.NOON, false, 10L, false), edited[1])
        val deleted = TaskList.delete(tasks, "a", now = 11L)
        assertEquals(true to 11L, deleted[0].deleted to deleted[0].updatedAt)
    }

    @Test
    fun `the store's json keeps every field`() {
        val tasks = listOf(Task("x", "Leer", today, LocalTime.of(7, 5), true, 3L, true), task("y"))
        assertEquals(tasks, TaskStore.decode(TaskStore.encode(tasks)))
        assertEquals(emptyList<Task>(), TaskStore.decode("not json"))
        assertEquals(emptyList<Task>(), TaskStore.decode(null))
    }
}
