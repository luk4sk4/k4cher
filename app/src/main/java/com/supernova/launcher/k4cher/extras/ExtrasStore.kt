package com.supernova.launcher.k4cher.extras

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.supernova.launcher.k4cher.notify.Batching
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
import java.time.LocalTime

// k4cher's file for the extras, apart from CAMPO's and the guard's.
private val Context.extrasStore by preferencesDataStore(
    name = "k4cher_extras",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The extras' settings: notification deliveries and their times, grey for
// censored apps (and for half ones too), and the grey the user had before
// k4cher turned it on (kept until it is given back, so a crash can't lose
// it). All off unless turned on. Uninstall protection is no setting: it is
// on while k4cher is an active device admin (K4cherAdmin).
data class Extras(
    val deliveriesOn: Boolean = false,
    val deliveries: List<LocalTime> = Batching.DEFAULT_TIMES,
    val grayOn: Boolean = false,
    val grayHalf: Boolean = false,
    val graySaved: GrayRules.Saved? = null
)

// One per process, shared by the launcher, the notification listener and
// the accessibility service. Changes land in memory at once and are
// written behind, as GuardStore's are.
class ExtrasStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.extrasStore
    private val writes = Mutex()

    // A small local file: read once, before the first question.
    private val mutable = MutableStateFlow(runBlocking { decode(store.data.first()) })
    val state: StateFlow<Extras> = mutable.asStateFlow()

    fun current(): Extras = mutable.value

    fun update(change: (Extras) -> Extras) {
        synchronized(this) { mutable.value = change(mutable.value) }
        scope.launch { writes.withLock { store.edit { encode(mutable.value, it) } } }
    }

    companion object {
        private val DELIVERIES_ON = booleanPreferencesKey("deliveriesOn")
        private val DELIVERIES = stringPreferencesKey("deliveries")
        private val GRAY_ON = booleanPreferencesKey("grayOn")
        private val GRAY_HALF = booleanPreferencesKey("grayHalf")
        private val GRAY_SAVED = stringPreferencesKey("graySaved")

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: ExtrasStore? = null

        fun get(context: Context): ExtrasStore =
            instance ?: synchronized(this) { instance ?: ExtrasStore(context).also { instance = it } }

        private fun decode(prefs: Preferences) = Extras(
            deliveriesOn = prefs[DELIVERIES_ON] ?: false,
            deliveries = Batching.decode(prefs[DELIVERIES]),
            grayOn = prefs[GRAY_ON] ?: false,
            grayHalf = prefs[GRAY_HALF] ?: false,
            graySaved = GrayRules.Saved.decode(prefs[GRAY_SAVED])
        )

        private fun encode(extras: Extras, prefs: MutablePreferences) {
            prefs[DELIVERIES_ON] = extras.deliveriesOn
            prefs[DELIVERIES] = Batching.encode(extras.deliveries)
            prefs[GRAY_ON] = extras.grayOn
            prefs[GRAY_HALF] = extras.grayHalf
            val saved = extras.graySaved
            if (saved == null) prefs.remove(GRAY_SAVED) else prefs[GRAY_SAVED] = saved.encode()
        }
    }
}
