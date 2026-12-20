package com.supernova.launcher.k4cher

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

// k4cher's own file, apart from Supernova's store, so upstream changes to
// that store never touch it (and its backups leave it out).
private val Context.k4cherStore by preferencesDataStore(
    name = "k4cher_focus",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// Censor levels and today's opens, one per process. Read eagerly once made;
// a read before the file is in waits for it, so a tap right after the
// launcher starts never sees free apps as censored.
class FocusStore private constructor(context: Context) {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = app.k4cherStore

    private class Snapshot(val levels: Map<String, CensorLevel>, val opens: GatePolicy.Opens)

    private val snapshot: StateFlow<Snapshot?> = store.data
        .map(::decode)
        .stateIn(scope, SharingStarted.Eagerly, null)

    // Every change to the levels, for screens that draw them (CAMPO's home).
    val levelChanges: Flow<Map<String, CensorLevel>> = snapshot.filterNotNull().map { it.levels }.distinctUntilChanged()

    private fun decode(prefs: Preferences) = Snapshot(
        GatePolicy.decodeLevels(prefs[LEVELS]),
        GatePolicy.decodeOpens(prefs[OPENS_DAY], prefs[OPENS])
    )

    // A small local file: the wait, once per process at most, is a few ms.
    private fun current(): Snapshot = snapshot.value ?: runBlocking { decode(store.data.first()) }

    fun levelOf(packageName: String): CensorLevel =
        GatePolicy.levelOf(packageName, current().levels, app.packageName)

    fun opensToday(packageName: String): Int = current().opens.today(today()).of(packageName)

    fun setLevel(packageNames: Collection<String>, level: CensorLevel) {
        scope.launch {
            store.edit { prefs ->
                val current = GatePolicy.decodeLevels(prefs[LEVELS])
                prefs[LEVELS] = GatePolicy.encodeLevels(current + packageNames.associateWith { level })
            }
        }
    }

    fun recordOpen(packageName: String) {
        scope.launch {
            store.edit { prefs ->
                val day = today()
                val next = GatePolicy.decodeOpens(prefs[OPENS_DAY], prefs[OPENS]).today(day).plus(packageName)
                prefs[OPENS_DAY] = day
                prefs[OPENS] = GatePolicy.encodeOpens(next)
            }
        }
    }

    companion object {
        private val LEVELS: Preferences.Key<Set<String>> = stringSetPreferencesKey("censor_levels")
        private val OPENS_DAY: Preferences.Key<String> = stringPreferencesKey("opens_day")
        private val OPENS: Preferences.Key<Set<String>> = stringSetPreferencesKey("opens")

        private fun today(): String = LocalDate.now().toString()

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: FocusStore? = null

        fun get(context: Context): FocusStore =
            instance ?: synchronized(this) { instance ?: FocusStore(context).also { instance = it } }
    }
}
