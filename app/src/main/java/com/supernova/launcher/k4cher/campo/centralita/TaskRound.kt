package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.campo.centralita.CentralitaClient.Reply
import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.k4cher.campo.tasks.TaskStore
import com.supernova.launcher.k4cher.campo.tasks.TaskSync
import java.net.HttpURLConnection
import java.time.LocalDate
import java.util.UUID

// k4cher CAMPO: one round of the tasks with the Centralita. First what
// changed here goes (new tasks, changes, removals, in that order), then
// today's list comes back and is merged, then each synced task of today the
// list left out is asked for, to learn whether it moved or went. A refusal
// or a lost connection ends the round; what was not sent stays dirty for
// the next one. Blocking: run it off the main thread.
internal class TaskRound(private val client: CentralitaClient, private val tasks: TaskStore) {

    suspend fun run(today: LocalDate): Reply<CentralitaWire.Today> {
        tasks.applySync(TaskSync::purgeUnsent)
        return push(TaskSync.outbox(tasks.read())) ?: pull(today)
    }

    // Null when every request was answered.
    private suspend fun push(out: TaskSync.Outbox): Reply<Nothing>? {
        val sends: List<suspend () -> Reply<*>> = out.create.map { suspend { create(it) } } +
            out.patch.map { suspend { patch(it) } } + out.delete.map { suspend { delete(it) } }
        for (send in sends) {
            val stop = send().blocking()
            if (stop != null) return stop
        }
        return null
    }

    private suspend fun create(task: Task): Reply<*> {
        val reply = client.create(CentralitaWire.create(task))
        if (reply is Reply.Ok) confirm(task, reply.value)
        return reply
    }

    // A 404: the vault lost the task (deleted in Obsidian, say), so it goes here too.
    private suspend fun patch(task: Task): Reply<*> {
        val reply = client.patch(task.remoteId.orEmpty(), CentralitaWire.patch(task))
        when {
            reply is Reply.Ok -> confirm(task, reply.value)
            reply.isGone() -> tasks.applySync { TaskSync.removed(it, task.id) }
        }
        return reply
    }

    // A repeated DELETE answers 204 and one already gone 404: both done.
    private suspend fun delete(task: Task): Reply<*> {
        val reply = client.delete(task.remoteId.orEmpty())
        if (reply is Reply.Ok || reply.isGone()) tasks.applySync { TaskSync.removed(it, task.id) }
        return reply
    }

    private suspend fun confirm(task: Task, wire: CentralitaWire.WireTask) {
        val remote = CentralitaWire.remote(wire) ?: return
        tasks.applySync { TaskSync.confirmed(it, task.id, task.updatedAt, remote) }
    }

    private suspend fun pull(today: LocalDate): Reply<CentralitaWire.Today> {
        val reply = client.today()
        if (reply is Reply.Ok) {
            val remote = reply.value.tasks.mapNotNull(CentralitaWire::remote)
            tasks.applySync { list -> TaskSync.merge(list, remote) { UUID.randomUUID().toString() } }
            for (task in TaskSync.missing(tasks.read(), remote, today)) {
                if (probe(task).blocking() != null) break
            }
        }
        return reply
    }

    private suspend fun probe(task: Task): Reply<*> {
        val reply = client.patch(task.remoteId.orEmpty(), CentralitaWire.probe)
        val remote = (reply as? Reply.Ok)?.value?.let(CentralitaWire::remote)
        when {
            remote != null -> tasks.applySync { list -> TaskSync.merge(list, listOf(remote)) { task.id } }
            reply.isGone() -> tasks.applySync { TaskSync.removed(it, task.id) }
        }
        return reply
    }

    private fun Reply<*>.blocking(): Reply<Nothing>? = when (this) {
        Reply.Unauthorized -> Reply.Unauthorized
        Reply.Network -> Reply.Network
        else -> null
    }

    private fun Reply<*>.isGone(): Boolean = this is Reply.Http && code == HttpURLConnection.HTTP_NOT_FOUND
}
