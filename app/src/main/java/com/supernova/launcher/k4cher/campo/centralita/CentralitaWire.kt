package com.supernova.launcher.k4cher.campo.centralita

import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.k4cher.campo.tasks.TaskSync
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

// k4cher CAMPO: the Centralita's JSON, field for field as in
// diseno/centralita-api.md, and the turns between it and "para hoy".
object CentralitaWire {

    // Unknown fields are let through; a null field is left out, so a PATCH
    // carries only what it changes.
    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Serializable
    data class PairRequest(
        @SerialName("device_name") val deviceName: String,
        @SerialName("public_key") val publicKey: String
    )

    @Serializable
    data class PairReply(
        @SerialName("device_id") val deviceId: String,
        val fingerprint: String = "",
        val status: String = "pending"
    )

    @Serializable
    data class PairStatus(val status: String)

    @Serializable
    data class WireTask(
        val id: String? = null,
        val title: String,
        val date: String,
        val time: String? = null,
        val done: Boolean = false,
        @SerialName("updated_at") val updatedAt: Long? = null
    )

    // A PATCH: the fields it sets and the time of the change.
    @Serializable
    data class TaskPatch(
        val title: String? = null,
        val date: String? = null,
        val time: String? = null,
        val done: Boolean? = null,
        @SerialName("updated_at") val updatedAt: Long
    )

    @Serializable
    data class PlanBlock(val time: String, val title: String)

    @Serializable
    data class Card(val id: String, val front: String, val back: String)

    @Serializable
    data class Today(
        val tasks: List<WireTask> = emptyList(),
        val plan: List<PlanBlock> = emptyList(),
        val card: Card? = null
    )

    @Serializable
    data class Answer(val grade: String)

    @Serializable
    data class AppUse(val name: String, val minutes: Int, val opens: Int)

    @Serializable
    data class Summary(
        val date: String,
        @SerialName("screen_minutes") val screenMinutes: Int,
        @SerialName("reading_minutes") val readingMinutes: Int,
        val apps: List<AppUse>
    )

    // The answers a review card takes, as the contract names them.
    enum class Grade(val wire: String) { AGAIN("again"), HARD("hard"), GOOD("good"), EASY("easy") }

    // A new task, sent with its local id so a retried POST finds the same one.
    fun create(task: Task): WireTask = WireTask(
        id = task.id, title = task.title, date = task.date.toString(), time = task.time?.let(::hhmm),
        done = task.done, updatedAt = task.updatedAt
    )

    fun patch(task: Task): TaskPatch = TaskPatch(
        title = task.title, date = task.date.toString(), time = task.time?.let(::hhmm),
        done = task.done, updatedAt = task.updatedAt
    )

    // A PATCH older than anything changes nothing and answers the task as
    // the Centralita has it: the way to ask for one task.
    val probe = TaskPatch(updatedAt = 0L)

    // Null for a task the Centralita sent without an id or with a date or
    // time that doesn't read: it is left out rather than guessed.
    fun remote(task: WireTask): TaskSync.Remote? {
        val id = task.id?.takeIf { it.isNotBlank() } ?: return null
        return try {
            TaskSync.Remote(
                id = id, title = task.title, date = LocalDate.parse(task.date),
                time = task.time?.let(LocalTime::parse), done = task.done, updatedAt = task.updatedAt ?: 0L
            )
        } catch (_: DateTimeParseException) {
            null
        }
    }

    // "HH:MM", always in ASCII digits whatever the phone's language.
    fun hhmm(time: LocalTime): String =
        time.hour.toString().padStart(2, '0') + ":" + time.minute.toString().padStart(2, '0')

    // The plan's blocks in order of time; a block whose time doesn't read
    // goes last.
    fun planTime(block: PlanBlock): LocalTime? = try {
        LocalTime.parse(block.time)
    } catch (_: DateTimeParseException) {
        null
    }
}
