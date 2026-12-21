package com.supernova.launcher.k4cher.campo.habits

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.supernova.launcher.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

// k4cher's own file for the habits, apart from the tasks and Supernova's.
private val Context.habitStore by preferencesDataStore(
    name = "k4cher_habits",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The habit book as one JSON value, one per process. Never written yet, it
// reads as the automatic habit alone, named in the launcher's language.
class HabitStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.habitStore
    private val first = Habits.first(AUTO_ID, context.getString(R.string.k4cher_habit_auto))

    // Null until read.
    val book: StateFlow<HabitBook?> = store.data
        .map { decode(it[BOOK]) ?: first }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // [change] applied to the book as stored at that moment.
    fun update(change: (HabitBook) -> HabitBook) {
        scope.launch {
            store.edit { prefs ->
                val before = decode(prefs[BOOK]) ?: first
                val after = change(before)
                if (after != before || prefs[BOOK] == null) {
                    prefs[BOOK] = json.encodeToString(HabitBook.serializer(), after)
                }
            }
        }
    }

    companion object {
        const val AUTO_ID = "auto"
        private val BOOK: Preferences.Key<String> = stringPreferencesKey("book")
        private val json = Json { ignoreUnknownKeys = true }

        // An unreadable book reads as none rather than taking the page down.
        internal fun decode(raw: String?): HabitBook? =
            raw?.let { runCatching { json.decodeFromString(HabitBook.serializer(), it) }.getOrNull() }

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: HabitStore? = null

        fun get(context: Context): HabitStore =
            instance ?: synchronized(this) { instance ?: HabitStore(context).also { instance = it } }
    }
}
