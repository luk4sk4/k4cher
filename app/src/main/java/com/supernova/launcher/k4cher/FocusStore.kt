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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

// k4cher's own file, apart from Supernova's store, so upstream changes to
// that store never touch it (and its backups leave it out).
private val Context.k4cherStore by preferencesDataStore(
    name = "k4cher_focus",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// Censor levels and today's opens, one per process. Until the file is read
// every app reads as CENSORED, which errs on the side of friction.
class FocusStore private constructor(context: Context) {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = app.k4cherStore

    val levels: StateFlow<Map<String, CensorLevel>> = store.data
        .map { GatePolicy.decodeLevels(it[LEVELS]) }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val opens: StateFlow<GatePolicy.Opens> = store.data
        .map { GatePolicy.decodeOpens(it[OPENS_DAY], it[OPENS]) }
        .stateIn(scope, SharingStarted.Eagerly, GatePolicy.Opens("", emptyMap()))

    fun levelOf(packageName: String): CensorLevel = GatePolicy.levelOf(packageName, levels.value, app.packageName)

    fun opensToday(packageName: String): Int = opens.value.today(today()).of(packageName)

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
