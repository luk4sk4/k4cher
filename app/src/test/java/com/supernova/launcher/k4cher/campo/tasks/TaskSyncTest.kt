package com.supernova.launcher.k4cher.campo.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TaskSyncTest {

    private val today = LocalDate.of(2026, 12, 21)

    // A task by its id, with what a test sets of it.
    private fun task(id: String, at: Long = 10L, remoteId: String? = null, dirty: Boolean = false) =
        Task(id, id, today, updatedAt = at, remoteId = remoteId, dirty = dirty)

    private fun remote(id: String, at: Long, title: String = id, done: Boolean = false, date: LocalDate = today) =
        TaskSync.Remote(id, title, date, LocalTime.of(9, 30), done, at)

    @Test
    fun `a local edit marks what it added or changed, nothing else`() {
        val before = listOf(task("a"), task("b"))
        val after = TaskList.toggle(before, "a", 20L) + task("c")
        val marked = TaskSync.markDirty(before, after).associateBy { it.id }
        assertTrue(marked.getValue("a").dirty)
        assertFalse(marked.getValue("b").dirty)
        assertTrue(marked.getValue("c").dirty)
    }

    @Test
    fun `saving a task unchanged does not mark it`() {
        val before = listOf(task("a", remoteId = "r"))
        val after = TaskList.edit(before, "a", TaskList.Draft("a", today, null), 99L)
        assertFalse(TaskSync.markDirty(before, after).single().dirty)
    }

    @Test
    fun `the outbox sorts dirty tasks into create, patch and delete`() {
        val tasks = listOf(
            task("new", dirty = true),
            task("changed", remoteId = "r1", dirty = true),
            task("gone", remoteId = "r2", dirty = true).copy(deleted = true),
            task("goneUnsent", dirty = true).copy(deleted = true),
            task("clean", remoteId = "r3"),
            task("beforePairing"),
            task("longDone").copy(done = true)
        )
        val out = TaskSync.outbox(tasks)
        assertEquals(listOf("new", "beforePairing"), out.create.map { it.id })
        assertEquals(listOf("changed"), out.patch.map { it.id })
        assertEquals(listOf("gone"), out.delete.map { it.id })
        assertEquals(
            listOf("new", "changed", "gone", "clean", "beforePairing", "longDone"),
            TaskSync.purgeUnsent(tasks).map { it.id }
        )
    }

    @Test
    fun `a confirmed create keeps the vault's id and is clean`() {
        val tasks = listOf(task("a", at = 10L, dirty = true))
        val next = TaskSync.confirmed(tasks, "a", 10L, remote("r1", 10L)).single()
        assertEquals("r1", next.remoteId)
        assertFalse(next.dirty)
    }

    @Test
    fun `a task changed while its request was out stays dirty`() {
        val tasks = listOf(task("a", at = 15L, dirty = true))
        val next = TaskSync.confirmed(tasks, "a", 10L, remote("r1", 10L)).single()
        assertEquals("r1", next.remoteId)
        assertTrue(next.dirty)
    }

    @Test
    fun `a PATCH the Centralita turned down brings its newer version`() {
        val tasks = listOf(task("a", at = 10L, remoteId = "r1", dirty = true))
        val next = TaskSync.confirmed(tasks, "a", 10L, remote("r1", 50L, title = "theirs")).single()
        assertEquals("theirs", next.title)
        assertEquals(50L, next.updatedAt)
        assertFalse(next.dirty)
    }

    @Test
    fun `a confirmed create drops the copy an earlier lost answer left`() {
        val tasks = listOf(task("a", dirty = true), task("copy", remoteId = "r1"))
        assertEquals(listOf("a"), TaskSync.confirmed(tasks, "a", 10L, remote("r1", 10L)).map { it.id })
    }

    @Test
    fun `merge adds new tasks, takes newer ones, keeps later local changes`() {
        val tasks = listOf(
            task("stale", at = 10L, remoteId = "r1"),
            task("mine", at = 90L, remoteId = "r2", dirty = true),
            task("removing", at = 90L, remoteId = "r3", dirty = true).copy(deleted = true)
        )
        val server = listOf(
            remote("r1", 20L, title = "renamed"),
            remote("r2", 30L, title = "older"),
            remote("r3", 95L),
            remote("r4", 40L, title = "from obsidian")
        )
        val merged = TaskSync.merge(tasks, server) { "new" }.associateBy { it.id }
        assertEquals("renamed", merged.getValue("stale").title)
        assertEquals("mine", merged.getValue("mine").title)
        assertTrue(merged.getValue("mine").dirty)
        assertTrue(merged.getValue("removing").deleted)
        val added = merged.getValue("new")
        assertEquals("r4", added.remoteId)
        assertEquals("from obsidian", added.title)
        assertEquals(LocalTime.of(9, 30), added.time)
        assertFalse(added.dirty)
    }

    @Test
    fun `a newer server change beats an older local one`() {
        val tasks = listOf(task("a", at = 10L, remoteId = "r1", dirty = true))
        val merged = TaskSync.merge(tasks, listOf(remote("r1", 20L, done = true))) { "x" }.single()
        assertTrue(merged.done)
        assertFalse(merged.dirty)
    }

    @Test
    fun `synced tasks of today missing from the list are asked for`() {
        val tasks = listOf(
            task("today", remoteId = "r1"),
            task("lateUndone", remoteId = "r2").copy(date = today.minusDays(3)),
            task("lateDone", remoteId = "r3").copy(date = today.minusDays(3), done = true),
            task("tomorrow", remoteId = "r4").copy(date = today.plusDays(1)),
            task("dirty", remoteId = "r5", dirty = true),
            task("local"),
            task("listed", remoteId = "r6")
        )
        val missing = TaskSync.missing(tasks, listOf(remote("r6", 1L)), today)
        assertEquals(listOf("today", "lateUndone"), missing.map { it.id })
    }

    @Test
    fun `removed drops the task`() {
        assertNull(TaskSync.removed(listOf(task("a")), "a").firstOrNull())
    }
}
