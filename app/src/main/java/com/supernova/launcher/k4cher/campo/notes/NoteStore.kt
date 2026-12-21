package com.supernova.launcher.k4cher.campo.notes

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

// k4cher's own file for the quick notes.
private val Context.noteStore by preferencesDataStore(
    name = "k4cher_notes",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The notes as one JSON list, one per process; changes are applied to
// what is stored at that moment.
class NoteStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.noteStore

    // Null until read.
    val notes: StateFlow<List<Note>?> = store.data
        .map { decode(it[NOTES]) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    // [change] returns null for no change.
    fun update(change: (List<Note>) -> List<Note>?) {
        scope.launch {
            store.edit { prefs ->
                change(decode(prefs[NOTES]))?.let { prefs[NOTES] = json.encodeToString(serializer, it) }
            }
        }
    }

    companion object {
        private val NOTES: Preferences.Key<String> = stringPreferencesKey("notes")
        private val json = Json { ignoreUnknownKeys = true }
        private val serializer = ListSerializer(Note.serializer())

        internal fun decode(raw: String?): List<Note> =
            raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: NoteStore? = null

        fun get(context: Context): NoteStore =
            instance ?: synchronized(this) { instance ?: NoteStore(context).also { instance = it } }
    }
}
