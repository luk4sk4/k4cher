package com.supernova.launcher.k4cher.guard

// k4cher: everything the system-wide guard remembers, as plain values.
// Times are epoch milliseconds; days are ISO dates ("2026-12-21").
//
// sessions: app -> when its session ends. cooldowns: app -> until when it
// can't be opened again. extended: the apps whose session was already made
// longer on [extendedDay] (once per app per day). focus: the focus running,
// if any. skipped: schedule id -> the end of the stretch a paracaídas
// lifted. Paracaídas are a daily stock, as in BlockIt: [parachutesPerDay]
// each day, [parachutesUsed] of them spent on [parachutesDay]. reasons:
// app -> what the user wrote on its gate for the session, given back on the
// end card and dropped with it; it never leaves the phone.
data class GuardState(
    val sessions: Map<String, Long> = emptyMap(),
    val cooldowns: Map<String, Long> = emptyMap(),
    val extendedDay: String = "",
    val extended: Set<String> = emptySet(),
    val focus: Focus? = null,
    val schedules: List<Schedule> = emptyList(),
    val skipped: Map<String, Long> = emptyMap(),
    val sessionMinutes: Int = DEFAULT_SESSION_MINUTES,
    val cooldownMinutes: Int = DEFAULT_COOLDOWN_MINUTES,
    val parachutesPerDay: Int = DEFAULT_PARACHUTES,
    val parachutesDay: String = "",
    val parachutesUsed: Int = 0,
    val reasons: Map<String, String> = emptyMap()
) {
    fun parachutesLeft(day: String): Int =
        (parachutesPerDay - if (day == parachutesDay) parachutesUsed else 0).coerceAtLeast(0)

    companion object {
        const val DEFAULT_SESSION_MINUTES = 15
        const val DEFAULT_COOLDOWN_MINUTES = 10
        const val DEFAULT_PARACHUTES = 2
        const val MAX_PARACHUTES = 5
        const val EXTEND_MINUTES = 5
        val SESSION_CHOICES = listOf(5, 15, 30)
        val COOLDOWN_CHOICES = listOf(0, 5, 10, 30, 60)
    }
}

// A focus started by hand: until when, and the maleta, the apps it lets
// through (by package).
data class Focus(val untilMs: Long, val maleta: Set<String>)

// What stands in front of an app right now, from GuardPolicy.decide.
sealed interface Verdict {
    // Opens as it is: free, essential, or inside a session.
    data object Allow : Verdict

    // The gate, with its wait.
    data object Gate : Verdict

    // The gate without a way in: the app rests until [untilMs].
    data class Cooldown(val untilMs: Long) : Verdict

    // A focus or schedule keeps it out until [block] ends.
    data class Blocked(val block: Block) : Verdict
}

// A focus or a schedule's stretch, while it runs. [scheduleId] is null for a
// focus; [name] is the schedule's, empty for a focus.
data class Block(val untilMs: Long, val scheduleId: String?, val name: String) {
    val isFocus: Boolean get() = scheduleId == null
}
