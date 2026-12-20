package com.supernova.launcher.k4cher.campo

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

// k4cher's own file for CAMPO, apart from Supernova's store as FocusStore is.
private val Context.campoStore by preferencesDataStore(
    name = "k4cher_campo",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// Whether CAMPO stands in for Supernova's home (on unless turned off), and
// the apps pinned to it. One per process.
class CampoStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.campoStore

    class Snapshot(val enabled: Boolean, val pins: List<String>?)

    val snapshot: StateFlow<Snapshot?> = store.data
        .map { Snapshot(it[ENABLED] ?: true, CampoPins.decode(it[PINS])) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // Read once at the launcher's start, before its first frame: a small
    // local file, a few ms at most.
    fun enabled(): Boolean = (snapshot.value ?: runBlocking { snapshot.first { it != null } })?.enabled ?: true

    fun setPins(keys: List<String>) {
        scope.launch { store.edit { it[PINS] = CampoPins.encode(keys.take(CampoPins.MAX)) } }
    }

    // Applies [change] to the pins as stored right now; never-set pins
    // start from [fallback]. False when the change refused (home full).
    suspend fun updatePins(fallback: List<String>, change: (List<String>) -> List<String>?): Boolean {
        var applied = true
        store.edit { prefs ->
            val next = change(CampoPins.decode(prefs[PINS]) ?: fallback)
            if (next == null) applied = false else prefs[PINS] = CampoPins.encode(next)
        }
        return applied
    }

    companion object {
        private val ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("enabled")
        private val PINS: Preferences.Key<String> = stringPreferencesKey("pins")

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: CampoStore? = null

        fun get(context: Context): CampoStore =
            instance ?: synchronized(this) { instance ?: CampoStore(context).also { instance = it } }
    }
}
