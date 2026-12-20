package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

// k4cher's own file for the reading page, apart from Supernova's store and
// from CAMPO's settings.
private val Context.readingStore by preferencesDataStore(
    name = "k4cher_reading",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

// The library, the feeds and their posts, and today's reading time, each
// as one JSON value. One per process; changes apply to what is stored at
// that moment, so two screens editing at once never lose each other's.
class ReadingStore private constructor(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = context.applicationContext.readingStore

    class Snapshot(
        val items: List<ReadingItem>,
        val feeds: List<Feed>,
        val posts: List<Post>,
        val day: ReadingDay,
        val fetchedAt: Long
    )

    // Null until read.
    val snapshot: StateFlow<Snapshot?> = store.data
        .map {
            Snapshot(
                decode(it[ITEMS], items), decode(it[FEEDS], feeds), decode(it[POSTS], posts),
                decodeOne(it[DAY], ReadingDay.serializer()) ?: ReadingDay(), it[FETCHED] ?: 0L
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun read(): Snapshot = snapshot.value ?: snapshot.filterNotNull().first()

    fun editItems(change: (List<ReadingItem>) -> List<ReadingItem>) = edit { prefs ->
        prefs[ITEMS] = json.encodeToString(items, change(decode(prefs[ITEMS], items)))
    }

    fun editItem(id: String, change: (ReadingItem) -> ReadingItem) =
        editItems { list -> list.map { if (it.id == id) change(it) else it } }

    fun editFeeds(change: (List<Feed>) -> List<Feed>) = edit { prefs ->
        prefs[FEEDS] = json.encodeToString(feeds, change(decode(prefs[FEEDS], feeds)))
    }

    fun editPosts(change: (List<Post>) -> List<Post>) = edit { prefs ->
        prefs[POSTS] = json.encodeToString(posts, change(decode(prefs[POSTS], posts)))
    }

    // After a fetch: the posts as merged, and when it ran.
    suspend fun savePosts(change: (List<Post>) -> List<Post>, at: Long) {
        store.edit { prefs ->
            prefs[POSTS] = json.encodeToString(posts, change(decode(prefs[POSTS], posts)))
            prefs[FETCHED] = at
        }
    }

    fun addReading(millis: Long) {
        if (millis <= 0) return
        edit { prefs ->
            val day = decodeOne(prefs[DAY], ReadingDay.serializer()) ?: ReadingDay()
            prefs[DAY] = json.encodeToString(ReadingDay.serializer(), day.plus(millis, LocalDate.now()))
        }
    }

    private fun edit(change: (MutablePreferences) -> Unit) {
        scope.launch { store.edit(change) }
    }

    companion object {
        private val ITEMS: Preferences.Key<String> = stringPreferencesKey("items")
        private val FEEDS: Preferences.Key<String> = stringPreferencesKey("feeds")
        private val POSTS: Preferences.Key<String> = stringPreferencesKey("posts")
        private val DAY: Preferences.Key<String> = stringPreferencesKey("day")
        private val FETCHED: Preferences.Key<Long> = longPreferencesKey("fetchedAt")

        private val json = Json { ignoreUnknownKeys = true }
        private val items = ListSerializer(ReadingItem.serializer())
        private val feeds = ListSerializer(Feed.serializer())
        private val posts = ListSerializer(Post.serializer())

        // An unreadable value reads as none rather than taking the page down.
        private fun <T> decode(raw: String?, serializer: KSerializer<List<T>>): List<T> =
            decodeOne(raw, serializer).orEmpty()

        private fun <T> decodeOne(raw: String?, serializer: KSerializer<T>): T? =
            raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

        // Holds the application context only, which lives as long as the process.
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: ReadingStore? = null

        fun get(context: Context): ReadingStore =
            instance ?: synchronized(this) { instance ?: ReadingStore(context).also { instance = it } }
    }
}
