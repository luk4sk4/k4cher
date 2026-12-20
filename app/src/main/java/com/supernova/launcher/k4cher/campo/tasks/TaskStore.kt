package com.supernova.launcher.k4cher.campo.tasks

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

// k4cher's own file for the tasks, apart from Supernova's store and from
// CAMPO's settings.
private val Context.taskStore by preferencesDataStore(
    name = "k4cher_tasks",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The tasks of "para hoy", tombstones included, as one JSON list. One per
// process; changes are applied to what is stored at that moment.
class TaskStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.taskStore

    // Null until read.
    val tasks: StateFlow<List<Task>?> = store.data
        .map { decode(it[TASKS]) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    fun update(change: (List<Task>) -> List<Task>?) {
        scope.launch {
            store.edit { prefs ->
                change(decode(prefs[TASKS]))?.let { prefs[TASKS] = encode(it) }
            }
        }
    }

    companion object {
        private val TASKS: Preferences.Key<String> = stringPreferencesKey("tasks")
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(Task.serializer())

        // An unreadable list reads as none rather than taking the page down.
        internal fun decode(raw: String?): List<Task> =
            raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

        internal fun encode(tasks: List<Task>): String = json.encodeToString(serializer, tasks)

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: TaskStore? = null

        fun get(context: Context): TaskStore =
            instance ?: synchronized(this) { instance ?: TaskStore(context).also { instance = it } }
    }
}
