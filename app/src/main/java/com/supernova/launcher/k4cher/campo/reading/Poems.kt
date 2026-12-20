package com.supernova.launcher.k4cher.campo.reading

import android.content.Context
import com.supernova.launcher.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

// A poem bundled with the app (res/raw/poemas.json): public-domain Spanish
// poems, listed for proofreading in diseno/poemas-revisar.md. An empty line
// in [lines] parts two stanzas.
@Serializable
data class Poem(val title: String, val author: String, val year: Int? = null, val lines: List<String>) {
    val text: String get() = lines.joinToString("\n")
}

// k4cher CAMPO lecturas: the poem of the day, the same one all day long.
object Poems {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cached: List<Poem>? = null

    fun all(context: Context): List<Poem> = cached ?: context.resources.openRawResource(R.raw.poemas)
        .bufferedReader().use { json.decodeFromString(ListSerializer(Poem.serializer()), it.readText()) }
        .also { cached = it }

    fun ofDay(context: Context, day: LocalDate = LocalDate.now()): Poem? = pick(all(context), day)

    // A new poem each day, in a fixed order that comes round again.
    fun pick(poems: List<Poem>, day: LocalDate): Poem? =
        if (poems.isEmpty()) null else poems[Math.floorMod(day.toEpochDay(), poems.size.toLong()).toInt()]
}
