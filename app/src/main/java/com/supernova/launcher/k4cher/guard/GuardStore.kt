package com.supernova.launcher.k4cher.guard

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

// k4cher's file for the system-wide guard, apart from FocusStore's levels.
private val Context.guardStore by preferencesDataStore(
    name = "k4cher_guard",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The guard's state, one per process, shared by the accessibility service,
// the gate and CAMPO. Changes land in memory at once (the service asks
// about an app a few ms after the gate let it through) and are written to
// the file behind, so a focus outlives a reboot or the process.
class GuardStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.guardStore
    private val writes = Mutex()

    // A small local file: read once, before the first question.
    private val mutable = MutableStateFlow(runBlocking { decode(store.data.first()) })
    val state: StateFlow<GuardState> = mutable.asStateFlow()

    fun current(): GuardState = mutable.value

    // Applies [change] to the state as it is now (spent sessions settled
    // first) and saves the result.
    fun update(change: (GuardState) -> GuardState): GuardState {
        val next = synchronized(this) {
            val now = System.currentTimeMillis()
            change(GuardPolicy.settle(mutable.value, now)).also { mutable.value = it }
        }
        // Whatever is newest when the write runs, so writes can't land out of order.
        scope.launch { writes.withLock { store.edit { encode(mutable.value, it) } } }
        return next
    }

    // Settles without a change, saving only when something moved.
    fun settle() {
        val before = mutable.value
        if (GuardPolicy.settle(before, System.currentTimeMillis()) != before) update { it }
    }

    private fun decode(p: Preferences) = GuardState(
        sessions = GuardCodec.decodeTimes(p[SESSIONS]),
        cooldowns = GuardCodec.decodeTimes(p[COOLDOWNS]),
        extendedDay = p[EXTENDED_DAY].orEmpty(),
        extended = p[EXTENDED].orEmpty(),
        focus = GuardCodec.decodeFocus(p[FOCUS_UNTIL], p[FOCUS_MALETA]),
        schedules = GuardCodec.decodeSchedules(p[SCHEDULES]),
        skipped = GuardCodec.decodeTimes(p[SKIPPED]),
        sessionMinutes = p[SESSION_MINUTES] ?: GuardState.DEFAULT_SESSION_MINUTES,
        cooldownMinutes = p[COOLDOWN_MINUTES] ?: GuardState.DEFAULT_COOLDOWN_MINUTES,
        parachutesPerDay = p[PARACHUTES] ?: GuardState.DEFAULT_PARACHUTES,
        parachutesDay = p[PARACHUTES_DAY].orEmpty(),
        parachutesUsed = p[PARACHUTES_USED] ?: 0,
        reasons = GuardCodec.decodeTexts(p[REASONS])
    )

    private fun encode(s: GuardState, p: MutablePreferences) {
        p[SESSIONS] = GuardCodec.encodeTimes(s.sessions)
        p[COOLDOWNS] = GuardCodec.encodeTimes(s.cooldowns)
        p[EXTENDED_DAY] = s.extendedDay
        p[EXTENDED] = s.extended
        p[FOCUS_UNTIL] = s.focus?.untilMs ?: 0L
        p[FOCUS_MALETA] = s.focus?.maleta.orEmpty()
        p[SCHEDULES] = GuardCodec.encodeSchedules(s.schedules)
        p[SKIPPED] = GuardCodec.encodeTimes(s.skipped)
        p[SESSION_MINUTES] = s.sessionMinutes
        p[COOLDOWN_MINUTES] = s.cooldownMinutes
        p[PARACHUTES] = s.parachutesPerDay
        p[PARACHUTES_DAY] = s.parachutesDay
        p[PARACHUTES_USED] = s.parachutesUsed
        p[REASONS] = GuardCodec.encodeTexts(s.reasons)
    }

    companion object {
        private val SESSIONS = stringSetPreferencesKey("sessions")
        private val COOLDOWNS = stringSetPreferencesKey("cooldowns")
        private val EXTENDED_DAY = stringPreferencesKey("extendedDay")
        private val EXTENDED = stringSetPreferencesKey("extended")
        private val FOCUS_UNTIL = longPreferencesKey("focusUntil")
        private val FOCUS_MALETA = stringSetPreferencesKey("focusMaleta")
        private val SCHEDULES = stringPreferencesKey("schedules")
        private val SKIPPED = stringSetPreferencesKey("skipped")
        private val SESSION_MINUTES = intPreferencesKey("sessionMinutes")
        private val COOLDOWN_MINUTES = intPreferencesKey("cooldownMinutes")
        private val PARACHUTES = intPreferencesKey("parachutesPerDay")
        private val PARACHUTES_DAY = stringPreferencesKey("parachutesDay")
        private val PARACHUTES_USED = intPreferencesKey("parachutesUsed")
        private val REASONS = stringSetPreferencesKey("reasons")

        fun today(): String = LocalDate.now().toString()

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: GuardStore? = null

        fun get(context: Context): GuardStore =
            instance ?: synchronized(this) { instance ?: GuardStore(context).also { instance = it } }
    }
}
