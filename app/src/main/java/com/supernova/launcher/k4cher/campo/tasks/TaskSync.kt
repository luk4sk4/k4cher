package com.supernova.launcher.k4cher.campo.tasks

import java.time.LocalDate
import java.time.LocalTime

// k4cher CAMPO: how "para hoy" and the Centralita's tasks meet
// (diseno/centralita-api.md), free of Android and of the network so it is
// tested off the device. A local change marks its task dirty until the
// Centralita takes it; when both sides changed, the later updatedAt wins.
object TaskSync {

    // A task as the Centralita has it, its id the vault's.
    data class Remote(
        val id: String,
        val title: String,
        val date: LocalDate,
        val time: LocalTime?,
        val done: Boolean,
        val updatedAt: Long
    )

    // What a sync has to send: new tasks, changed ones and removed ones.
    data class Outbox(val create: List<Task>, val patch: List<Task>, val delete: List<Task>) {
        val isEmpty: Boolean get() = create.isEmpty() && patch.isEmpty() && delete.isEmpty()
    }

    // After a local edit: every task the edit added or changed is dirty.
    fun markDirty(before: List<Task>, after: List<Task>): List<Task> {
        val old = before.associateBy { it.id }
        return after.map { task ->
            val was = old[task.id]
            if (was == null || content(was) != content(task)) task.copy(dirty = true) else task
        }
    }

    // New tasks go whether marked or not: one made before pairing (or
    // before the sync existed) is new to the Centralita too, unless it was
    // long done. Changes and removals go only when marked.
    fun outbox(tasks: List<Task>): Outbox {
        val dirty = tasks.filter { it.dirty }
        return Outbox(
            create = tasks.filter { !it.deleted && it.remoteId == null && (it.dirty || !it.done) },
            patch = dirty.filter { !it.deleted && it.remoteId != null },
            delete = dirty.filter { it.deleted && it.remoteId != null }
        )
    }

    // Removed before the Centralita ever had them: nothing to tell it.
    fun purgeUnsent(tasks: List<Task>): List<Task> = tasks.filterNot { it.deleted && it.remoteId == null }

    // The Centralita's answer to a POST or PATCH of the task as it was at
    // [sentAt]. Changed here since, it stays dirty for the next round; the
    // vault's id is kept either way, and a copy the merge made of the same
    // task (the answer to an earlier POST lost on the way) goes.
    fun confirmed(tasks: List<Task>, localId: String, sentAt: Long, remote: Remote): List<Task> {
        val local = tasks.firstOrNull { it.id == localId } ?: return tasks
        val next = when {
            local.updatedAt != sentAt -> local.copy(remoteId = remote.id)
            remote.updatedAt > local.updatedAt -> adopt(local, remote)
            else -> local.copy(remoteId = remote.id, dirty = false)
        }
        return tasks.mapNotNull {
            when {
                it.id == localId -> next
                it.remoteId == remote.id && !it.dirty -> null
                else -> it
            }
        }
    }

    // Gone from the Centralita (deleted there, or here and confirmed).
    fun removed(tasks: List<Task>, localId: String): List<Task> = tasks.filterNot { it.id == localId }

    // The Centralita's tasks of today into the local list, by the vault's id.
    // A task new to this phone is added with an id from [newId]; one known
    // takes the Centralita's version unless it changed here later.
    fun merge(tasks: List<Task>, remote: List<Remote>, newId: () -> String): List<Task> {
        val known = tasks.filter { it.remoteId != null }.associateBy { it.remoteId }
        val updated = remote.mapNotNull { r -> known[r.id]?.let { local -> r.id to pick(local, r) } }.toMap()
        val merged = tasks.map { task -> task.remoteId?.let(updated::get) ?: task }
        val added = remote.filter { it.id !in known }
            .map { adopt(Task(newId(), it.title, it.date, updatedAt = 0L), it) }
        return merged + added
    }

    // Synced tasks that should have come with today's list and did not:
    // deleted or moved on the Centralita's side. The sync asks for each.
    fun missing(tasks: List<Task>, remote: List<Remote>, today: LocalDate): List<Task> {
        val ids = remote.mapTo(mutableSetOf()) { it.id }
        return tasks.filter { task ->
            val inWindow = task.date == today || (task.date < today && !task.done)
            task.remoteId != null && task.remoteId !in ids && !task.dirty && !task.deleted && inWindow
        }
    }

    private fun pick(local: Task, remote: Remote): Task = when {
        local.deleted -> local
        local.dirty && local.updatedAt >= remote.updatedAt -> local
        else -> adopt(local, remote)
    }

    private fun adopt(local: Task, remote: Remote): Task = local.copy(
        title = remote.title, date = remote.date, time = remote.time, done = remote.done,
        updatedAt = remote.updatedAt, remoteId = remote.id, dirty = false, deleted = false
    )

    // What a person changes; not the sync's own marks.
    private fun content(task: Task) = task.copy(updatedAt = 0L, remoteId = null, dirty = false)
}
