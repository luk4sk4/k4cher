package com.supernova.launcher.k4cher.campo.search

import com.supernova.launcher.search.SearchProvider
import com.supernova.launcher.search.SearchResult

// k4cher CAMPO: k4cher's own screens, found by name or by a word for them
// ("uso", "estadísticas", "desbloqueos" all find uso del móvil).
data class Place(val id: String, val title: String, val words: List<String>)

class PlaceSearchProvider(private val places: () -> List<Place>) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> =
        places()
            .mapNotNull { place ->
                (listOf(place.title) + place.words).mapNotNull { CampoMatch.tier(it, query) }.minOrNull()
                    ?.let { place to it }
            }
            .sortedBy { it.second }
            .map { (place, _) -> SearchResult.Extra(SECTION, "place/${place.id}", place.title, place) }

    companion object {
        const val ID = "campo_places"
        const val SECTION = "places"
        const val USAGE = "usage"
    }
}
