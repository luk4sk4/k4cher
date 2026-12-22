package com.supernova.launcher.k4cher.guard

import com.supernova.launcher.k4cher.CensorLevel
import java.time.ZonedDateTime

// k4cher: the guard's decisions and its state's moves, with no Android in
// them. The service, the gate and the launcher all ask decide(), so an app
// opened from a notification meets what a tap in the drawer meets.
object GuardPolicy {

    private const val MINUTE_MS = 60_000L

    // In order: essentials are never touched; a running focus or schedule
    // keeps out what it doesn't carry; free apps and apps inside a session
    // open; an app resting after its session waits it out; the rest meet
    // the gate.
    fun decide(
        packageName: String,
        level: CensorLevel,
        essential: Boolean,
        state: GuardState,
        now: ZonedDateTime
    ): Verdict {
        val nowMs = now.toInstant().toEpochMilli()
        val block = if (essential) null else blockFor(packageName, level, state, now)
        val cooldown = state.cooldowns[packageName]?.takeIf { it > nowMs }
        return when {
            essential -> Verdict.Allow
            block != null -> Verdict.Blocked(block)
            level == CensorLevel.FREE || inSession(state, packageName, nowMs) -> Verdict.Allow
            cooldown != null -> Verdict.Cooldown(cooldown)
            else -> Verdict.Gate
        }
    }

    fun inSession(state: GuardState, packageName: String, nowMs: Long): Boolean =
        (state.sessions[packageName] ?: 0L) > nowMs

    // The first running block that doesn't let [packageName] through: a focus
    // carries its maleta, a schedule the free apps.
    private fun blockFor(packageName: String, level: CensorLevel, state: GuardState, now: ZonedDateTime): Block? =
        activeBlocks(state, now).firstOrNull { block ->
            if (block.isFocus) packageName !in state.focus?.maleta.orEmpty() else level != CensorLevel.FREE
        }

    // The focus first, then each schedule running now that no paracaídas lifted.
    fun activeBlocks(state: GuardState, now: ZonedDateTime): List<Block> {
        val nowMs = now.toInstant().toEpochMilli()
        val focus = state.focus?.takeIf { it.untilMs > nowMs }?.let { Block(it.untilMs, null, "") }
        val schedules = state.schedules.mapNotNull { s ->
            val end = s.occurrenceEnd(now)?.toInstant()?.toEpochMilli()
            if (end == null || (state.skipped[s.id] ?: 0L) >= end) null else Block(end, s.id, s.name)
        }
        return listOfNotNull(focus) + schedules
    }

    // Spent sessions turn into rests counted from their end; spent rests,
    // focus and paracaídas lifts are dropped. Safe to run at any time.
    fun settle(state: GuardState, nowMs: Long): GuardState {
        val (live, spent) = state.sessions.entries.partition { it.value > nowMs }
        val rest = state.cooldownMinutes * MINUTE_MS
        val rests = state.cooldowns + spent.associate { it.key to it.value + rest }
        return state.copy(
            sessions = live.associate { it.key to it.value },
            cooldowns = rests.filterValues { it > nowMs },
            focus = state.focus?.takeIf { it.untilMs > nowMs },
            skipped = state.skipped.filterValues { it > nowMs }
        )
    }

    // [reason]: what the app was opened for; blank (a half-censored app is
    // not asked) keeps none.
    fun startSession(
        state: GuardState,
        packageName: String,
        minutes: Int,
        nowMs: Long,
        reason: String = ""
    ): GuardState = state.copy(
        sessions = state.sessions + (packageName to nowMs + minutes.coerceAtLeast(1) * MINUTE_MS),
        cooldowns = state.cooldowns - packageName,
        reasons = if (reason.isBlank()) state.reasons - packageName else state.reasons + (packageName to reason.trim())
    )

    // Leaving the end card: the session is over now, and the rest starts.
    fun endSession(state: GuardState, packageName: String, nowMs: Long): GuardState {
        val ended = state.sessions[packageName]?.coerceAtMost(nowMs) ?: nowMs
        val over = state.copy(
            sessions = state.sessions + (packageName to ended),
            reasons = state.reasons - packageName
        )
        return settle(over, nowMs)
    }

    fun canExtend(state: GuardState, packageName: String, day: String): Boolean =
        !(state.extendedDay == day && packageName in state.extended)

    // A few more minutes, once a day per app; refused (unchanged) after that.
    fun extend(state: GuardState, packageName: String, nowMs: Long, day: String): GuardState {
        if (!canExtend(state, packageName, day)) return state
        val used = if (state.extendedDay == day) state.extended else emptySet()
        return startSession(state, packageName, GuardState.EXTEND_MINUTES, nowMs, state.reasons[packageName].orEmpty())
            .copy(extendedDay = day, extended = used + packageName)
    }

    // A paracaídas ends the focus, or lifts the schedule's stretch, and is
    // gone for the day. Unchanged when none are left.
    fun useParachute(state: GuardState, block: Block, day: String): GuardState {
        if (state.parachutesLeft(day) <= 0) return state
        val used = (if (state.parachutesDay == day) state.parachutesUsed else 0) + 1
        val spent = state.copy(parachutesDay = day, parachutesUsed = used)
        return if (block.scheduleId == null) {
            spent.copy(focus = null)
        } else {
            spent.copy(skipped = spent.skipped + (block.scheduleId to block.untilMs))
        }
    }
}
