package com.supernova.launcher.k4cher.campo

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.supernova.launcher.k4cher.campo.panel.Batching
import java.time.LocalTime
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

// Whether CAMPO stands in for Supernova's home (on unless turned off), the
// apps pinned to it, the widgets on its widgets page (their host ids, in
// order), the apps whose time counts as reading (by package), and whether
// censored apps' notifications wait for the delivery times (off unless
// turned on). One per process.
class CampoStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.campoStore

    class Snapshot(
        val enabled: Boolean,
        val pins: List<String>?,
        val widgets: List<Int>,
        val readingApps: Set<String>,
        val holdCensored: Boolean = false,
        val deliveries: List<LocalTime> = Batching.DEFAULT_TIMES
    )

    val snapshot: StateFlow<Snapshot?> = store.data
        .map {
            Snapshot(
                it[ENABLED] ?: true, CampoPins.decode(it[PINS]), decodeWidgets(it[WIDGETS]),
                it[READING_APPS].orEmpty(), it[HOLD_CENSORED] ?: false, Batching.decode(it[DELIVERIES])
            )
        }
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

    // As stored, for the launcher's sweep of unused widget ids.
    suspend fun widgetIds(): List<Int> = decodeWidgets(store.data.first()[WIDGETS])

    fun addWidget(appWidgetId: Int) = editWidgets { (it - appWidgetId) + appWidgetId }

    fun removeWidget(appWidgetId: Int) = editWidgets { it - appWidgetId }

    fun isReadingApp(packageName: String): Boolean = snapshot.value?.readingApps?.contains(packageName) == true

    // An app read in (a Kindle, an EPUB reader): its time today cools the
    // clock field instead of warming it.
    fun setReadingApp(packageName: String, reading: Boolean) {
        scope.launch {
            store.edit {
                val apps = it[READING_APPS].orEmpty()
                it[READING_APPS] = if (reading) apps + packageName else apps - packageName
            }
        }
    }

    // The panel's "retener notificaciones de apps censuradas". The times
    // are written with it the first time, so they are there to change.
    fun setHoldCensored(hold: Boolean) {
        scope.launch {
            store.edit {
                it[HOLD_CENSORED] = hold
                if (it[DELIVERIES] == null) it[DELIVERIES] = Batching.encode(Batching.DEFAULT_TIMES)
            }
        }
    }

    private fun editWidgets(change: (List<Int>) -> List<Int>) {
        scope.launch {
            store.edit { it[WIDGETS] = change(decodeWidgets(it[WIDGETS])).joinToString(",") }
        }
    }

    companion object {
        private val WIDGETS: Preferences.Key<String> = stringPreferencesKey("widgets")
        private val ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("enabled")
        private val PINS: Preferences.Key<String> = stringPreferencesKey("pins")
        private val READING_APPS: Preferences.Key<Set<String>> = stringSetPreferencesKey("readingApps")
        private val HOLD_CENSORED: Preferences.Key<Boolean> = booleanPreferencesKey("holdCensored")
        private val DELIVERIES: Preferences.Key<String> = stringPreferencesKey("deliveries")

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: CampoStore? = null

        private fun decodeWidgets(raw: String?): List<Int> =
            raw?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()

        fun get(context: Context): CampoStore =
            instance ?: synchronized(this) { instance ?: CampoStore(context).also { instance = it } }
    }
}
