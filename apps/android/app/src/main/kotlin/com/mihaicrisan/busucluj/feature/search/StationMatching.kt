package com.mihaicrisan.busucluj.feature.search

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import java.text.Normalizer
import java.util.Locale

/** A station as Search lists it: the stop it opens and the lines serving it. */
@Immutable
data class StationResult(val stop: PlainStop, val lines: List<ConnectingRoute>)

/**
 * Station search by name, case and diacritics aside: "cipa" finds "P-ța Cipariu
 * Sud", "mihai" finds "Piața Mihai Viteazul". Twin of iOS `StationMatching`.
 */
object StationMatching {
    private val Marks = Regex("\\p{Mn}+")

    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Marks, "").lowercase(Locale.ROOT)

    /**
     * Stops whose name holds every word of the query; names with a word starting
     * with the query's first word come first, then natural order.
     */
    fun filter(stops: List<PlainStop>, query: String): List<PlainStop> {
        val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        val first = words.firstOrNull() ?: return emptyList()
        return stops
            .map { it to fold(it.stopName) }
            .filter { (_, name) -> words.all { it in name } }
            .sortedWith(compareBy<Pair<PlainStop, String>> { (_, name) -> relevance(name, first) }.thenBy(NaturalOrder) { it.second })
            .map { it.first }
    }

    /** Every stop, A to Z, for the list before a name is typed. */
    fun sortedByName(stops: List<PlainStop>): List<PlainStop> = stops.sortedWith(compareBy(NaturalOrder) { fold(it.stopName) })

    /** Lower is better: the name starts with the word, then one of its words does, then it's somewhere inside. */
    private fun relevance(name: String, word: String): Int = when {
        name.startsWith(word) -> 0
        name.split(Regex("[^\\p{L}\\p{N}]+")).any { it.startsWith(word) } -> 1
        else -> 2
    }

    /**
     * The matches as results. The feed lists a few places twice under one name
     * (case or diacritics apart): stops sharing a name and the same lines become
     * one result, the first one; same-named stops serving different lines stay
     * apart, their chips tell them apart. Stops known to serve no line are
     * dropped; stops whose lines haven't loaded yet stay.
     */
    fun results(stops: List<PlainStop>, lines: Map<Int, List<ConnectingRoute>>): List<StationResult> {
        val seen = mutableSetOf<String>()
        return stops.mapNotNull { stop ->
            val served = lines[stop.stopId]
            if (served?.isEmpty() == true) return@mapNotNull null
            val routeIds = served?.map { it.routeId }?.sorted()?.joinToString(",") ?: "?"
            if (!seen.add("${fold(stop.stopName)}|$routeIds")) return@mapNotNull null
            StationResult(stop, served.orEmpty().sortedWith(compareBy(NaturalOrder) { it.routeShortName }))
        }
    }
}
