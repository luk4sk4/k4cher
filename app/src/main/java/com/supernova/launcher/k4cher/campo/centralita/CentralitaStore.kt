package com.supernova.launcher.k4cher.campo.centralita

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.SerializationException

// k4cher's own file for the Centralita, apart from CAMPO's settings.
private val Context.centralitaStore by preferencesDataStore(
    name = "k4cher_centralita",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The Centralita as this phone knows it: the address the user typed (never
// one built in), this phone's id there and the key's fingerprint, where the
// pairing stands, the last sync and what went wrong, today's plan and card
// as last fetched, and the daily summary switch. No secret: the private key
// stays in the Keystore. One per process.
class CentralitaStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.centralitaStore

    enum class Status { NONE, PENDING, PAIRED, REJECTED, EXPIRED }

    // What the last try met: not reached, or refused (401).
    enum class Problem { OFFLINE, REFUSED }

    // This phone as the Centralita knows it, and when it asked to pair.
    class Device(val id: String, val name: String, val fingerprint: String, val pairStartedAt: Long)

    // The last sync that reached the Centralita, and what the last try met.
    class Sync(val lastSync: Long, val problem: Problem?)

    // Today's plan and card as last fetched, for [planDate].
    class Today(val planDate: String?, val plan: List<CentralitaWire.PlanBlock>, val card: CentralitaWire.Card?)

    class State(
        val url: String?,
        val device: Device?,
        val status: Status,
        val sync: Sync,
        val summary: Pair<Boolean, String?>,
        val today: Today
    ) {
        val deviceId: String? get() = device?.id
        val deviceName: String? get() = device?.name
        val fingerprint: String? get() = device?.fingerprint
        val pairStartedAt: Long get() = device?.pairStartedAt ?: 0L
        val lastSync: Long get() = sync.lastSync
        val problem: Problem? get() = sync.problem
        val summaryOn: Boolean get() = summary.first
        val summaryDate: String? get() = summary.second
        val planDate: String? get() = today.planDate
        val plan: List<CentralitaWire.PlanBlock> get() = today.plan
        val card: CentralitaWire.Card? get() = today.card
        val paired: Boolean get() = status == Status.PAIRED && device != null && url != null
    }

    val state: StateFlow<State?> = store.data.map(::decode).stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun read(): State = state.value ?: state.filterNotNull().first()

    suspend fun startPairing(url: String, name: String, deviceId: String, fingerprint: String, now: Long) = edit {
        it[URL] = url
        it[NAME] = name
        it[DEVICE] = deviceId
        it[FINGERPRINT] = fingerprint
        it[STATUS] = Status.PENDING.name
        it[STARTED] = now
        it.remove(PROBLEM)
    }

    suspend fun setStatus(status: Status) = edit { it[STATUS] = status.name }

    // After a sync that reached the Centralita: its plan and card for [date].
    suspend fun synced(now: Long, date: String, today: CentralitaWire.Today) = edit {
        it[LAST_SYNC] = now
        it.remove(PROBLEM)
        it[PLAN_DATE] = date
        it[PLAN] = CentralitaWire.json.encodeToString(PLAN_LIST, today.plan)
        val card = today.card
        if (card == null) {
            it.remove(CARD)
        } else {
            it[CARD] = CentralitaWire.json.encodeToString(CentralitaWire.Card.serializer(), card)
        }
    }

    suspend fun setProblem(problem: Problem?) = edit {
        if (problem == null) it.remove(PROBLEM) else it[PROBLEM] = problem.name
    }

    // The card once answered: gone until the next sync brings another.
    suspend fun cardAnswered(id: String) = edit {
        if (decodeOne(it[CARD], CentralitaWire.Card.serializer())?.id == id) it.remove(CARD)
    }

    suspend fun setSummaryOn(on: Boolean) = edit { it[SUMMARY_ON] = on }

    suspend fun summarySent(date: String) = edit { it[SUMMARY_DATE] = date }

    // Disconnected: all but the address, kept to pair again.
    suspend fun forget() = edit { prefs ->
        val url = prefs[URL]
        prefs.clear()
        url?.let { prefs[URL] = it }
    }

    private suspend fun edit(change: (MutablePreferences) -> Unit) {
        store.edit(change)
    }

    companion object {
        private val URL: Preferences.Key<String> = stringPreferencesKey("url")
        private val NAME: Preferences.Key<String> = stringPreferencesKey("deviceName")
        private val DEVICE: Preferences.Key<String> = stringPreferencesKey("deviceId")
        private val FINGERPRINT: Preferences.Key<String> = stringPreferencesKey("fingerprint")
        private val STATUS: Preferences.Key<String> = stringPreferencesKey("status")
        private val STARTED: Preferences.Key<Long> = longPreferencesKey("pairStartedAt")
        private val LAST_SYNC: Preferences.Key<Long> = longPreferencesKey("lastSync")
        private val PROBLEM: Preferences.Key<String> = stringPreferencesKey("problem")
        private val SUMMARY_ON: Preferences.Key<Boolean> = booleanPreferencesKey("summaryOn")
        private val SUMMARY_DATE: Preferences.Key<String> = stringPreferencesKey("summaryDate")
        private val PLAN_DATE: Preferences.Key<String> = stringPreferencesKey("planDate")
        private val PLAN: Preferences.Key<String> = stringPreferencesKey("plan")
        private val CARD: Preferences.Key<String> = stringPreferencesKey("card")
        private val PLAN_LIST = ListSerializer(CentralitaWire.PlanBlock.serializer())

        private fun decode(prefs: Preferences): State {
            val id = prefs[DEVICE]
            return State(
                url = prefs[URL],
                device = id?.let {
                    Device(it, prefs[NAME].orEmpty(), prefs[FINGERPRINT].orEmpty(), prefs[STARTED] ?: 0L)
                },
                status = Status.entries.firstOrNull { it.name == prefs[STATUS] } ?: Status.NONE,
                sync = Sync(prefs[LAST_SYNC] ?: 0L, Problem.entries.firstOrNull { it.name == prefs[PROBLEM] }),
                summary = (prefs[SUMMARY_ON] ?: false) to prefs[SUMMARY_DATE],
                today = Today(
                    prefs[PLAN_DATE], decodeOne(prefs[PLAN], PLAN_LIST).orEmpty(),
                    decodeOne(prefs[CARD], CentralitaWire.Card.serializer())
                )
            )
        }

        // An unreadable value reads as none rather than taking a page down.
        private fun <T> decodeOne(raw: String?, serializer: KSerializer<T>): T? = raw?.let {
            try {
                CentralitaWire.json.decodeFromString(serializer, it)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: CentralitaStore? = null

        fun get(context: Context): CentralitaStore =
            instance ?: synchronized(this) { instance ?: CentralitaStore(context).also { instance = it } }
    }
}
