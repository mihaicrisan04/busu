package com.mihaicrisan.busucluj.feature.search

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import java.text.Normalizer
import java.util.Locale

/** A stop with its name folded, whole and as words, ready to match. */
@Immutable
class FoldedStop(val stop: PlainStop, val name: String, val words: List<String>)

/** A station as Search lists it: the stop it opens and the lines serving it. */
@Immutable
data class StationResult(val folded: FoldedStop, val lines: List<ConnectingRoute>) {
    val stop: PlainStop get() = folded.stop
}

/**
 * Station search by name, case and diacritics aside: "cipa" finds "P-ța Cipariu
 * Sud", "mihai" finds "Piața Mihai Viteazul". Android's regexes are slow, so
 * names go through them once, in [index]; a keystroke only folds the query.
 * Twin of iOS `StationMatching`.
 */
object StationMatching {
    private val Marks = Regex("\\p{Mn}+")
    private val Spaces = Regex("\\s+")
    private val WordBreaks = Regex("[^\\p{L}\\p{N}]+")

    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Marks, "").lowercase(Locale.ROOT)

    /** Every stop A to Z, folded once. */
    fun index(stops: List<PlainStop>): List<FoldedStop> = stops
        .map { stop -> fold(stop.stopName).let { FoldedStop(stop, it, it.split(WordBreaks)) } }
        .sortedWith(compareBy(NaturalOrder) { it.name })

    /**
     * The [stations] whose name holds every word of the query; names with a word
     * starting with the query's first word come first, ties keep their A to Z order.
     */
    fun filter(stations: List<StationResult>, query: String): List<StationResult> {
        val words = fold(query).split(Spaces).filter { it.isNotEmpty() }
        val first = words.firstOrNull() ?: return emptyList()
        return stations
            .filter { station -> words.all { it in station.folded.name } }
            .sortedBy { relevance(it.folded, first) }
    }

    /** Lower is better: the name starts with the word, then one of its words does, then it's somewhere inside. */
    private fun relevance(stop: FoldedStop, word: String): Int = when {
        stop.name.startsWith(word) -> 0
        stop.words.any { it.startsWith(word) } -> 1
        else -> 2
    }

    /**
     * The [index] as results. The feed lists a few places twice under one name
     * (case or diacritics apart): stops sharing a name and the same lines become
     * one result, the first one; same-named stops serving different lines stay
     * apart, their chips tell them apart. Stops known to serve no line are
     * dropped; stops whose lines haven't loaded yet stay.
     */
    fun results(index: List<FoldedStop>, lines: Map<Int, List<ConnectingRoute>>): List<StationResult> {
        val seen = mutableSetOf<String>()
        return index.mapNotNull { folded ->
            val served = lines[folded.stop.stopId]
            if (served?.isEmpty() == true) return@mapNotNull null
            val routeIds = served?.map { it.routeId }?.sorted()?.joinToString(",") ?: "?"
            if (!seen.add("${folded.name}|$routeIds")) return@mapNotNull null
            StationResult(folded, served.orEmpty().sortedWith(compareBy(NaturalOrder) { it.routeShortName }))
        }
    }
}
