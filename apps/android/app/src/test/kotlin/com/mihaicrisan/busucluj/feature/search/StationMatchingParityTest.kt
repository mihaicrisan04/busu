package com.mihaicrisan.busucluj.feature.search

import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.feature.search.StationMatching.fold
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The index lists exactly what matching each name afresh does, in the same
 * order, over Cluj's stop list of 25 December 2026 (`stations.tsv`: id, name,
 * lines).
 */
class StationMatchingParityTest {
    private val rows = javaClass.getResource("/stations.tsv")!!.readText().trimEnd('\n').split('\n').map { it.split('\t') }
    private val stops = rows.map { (id, name) -> PlainStop(id = id, stopId = id.toInt(), stopName = name, stopLat = 0.0, stopLon = 0.0) }
    private val lines: Map<Int, List<ConnectingRoute>> = rows.associate { (id, _, served) ->
        id.toInt() to served.split(',').filter { it.isNotEmpty() }.map {
            val (routeId, name) = it.split(':')
            ConnectingRoute(routeId = routeId.toInt(), routeShortName = name, routeType = 3)
        }
    }

    /** The spec: match and rank every name from scratch, then make results. */
    private object Afresh {
        fun filter(stops: List<PlainStop>, query: String): List<PlainStop> {
            val words = fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
            val first = words.firstOrNull() ?: return emptyList()
            return stops
                .map { it to fold(it.stopName) }
                .filter { (_, name) -> words.all { it in name } }
                .sortedWith(compareBy<Pair<PlainStop, String>> { (_, name) -> relevance(name, first) }.thenBy(NaturalOrder) { it.second })
                .map { it.first }
        }

        fun sortedByName(stops: List<PlainStop>) = stops.sortedWith(compareBy(NaturalOrder) { fold(it.stopName) })

        fun results(stops: List<PlainStop>, lines: Map<Int, List<ConnectingRoute>>): List<Pair<PlainStop, List<ConnectingRoute>>> {
            val seen = mutableSetOf<String>()
            return stops.mapNotNull { stop ->
                val served = lines[stop.stopId]
                if (served?.isEmpty() == true) return@mapNotNull null
                val routeIds = served?.map { it.routeId }?.sorted()?.joinToString(",") ?: "?"
                if (!seen.add("${fold(stop.stopName)}|$routeIds")) return@mapNotNull null
                stop to served.orEmpty().sortedWith(compareBy(NaturalOrder) { it.routeShortName })
            }
        }

        private fun relevance(name: String, word: String): Int = when {
            name.startsWith(word) -> 0
            name.split(Regex("[^\\p{L}\\p{N}]+")).any { it.startsWith(word) } -> 1
            else -> 2
        }
    }

    private fun queries(): Set<String> {
        val random = Random(25)
        val names = stops.map { it.stopName }
        val nameWords = names.flatMap { it.split(' ') }.filter { it.isNotEmpty() }.distinct()
        val typed = (('a'..'z') + ('0'..'9')).map { "$it" } + ('a'..'z').flatMap { a -> "aeiourstn".map { "$a$it" } }
        val edges = listOf(
            "", " ", "\t\n", "\u00A0", ".", "-", "(", ")", "\"", "_", "'", "/", "\\", "*", "[a", "\\p{L}", "p-", "p-t", "p-ța", "-ta", "a-", ". ", "disp.",
            "ș", "ş", "s\u0326", "\u0326", "ț", "ţ", "Ă", "â", "î", "ȘTEFAN", "Ştefan", "  piata   mihai ", "piața\tmihai", "mihai\u00A0viteazul",
            "mihai piata", "viteazul mihai est", "nord nord", "1 mai", "mai 1", "01", "10", "p-ta 1", "xyz", "mihai xyz", "zzz 1", "🚌", "İ", "ß",
        )
        val sampled = names.shuffled(random).take(250).flatMap { listOf(it, it.uppercase(), it.take(4), fold(it).drop(2).take(5)) }
        val several = List(400) { nameWords.random(random).take(random.nextInt(1, 6)) + " " + nameWords.random(random).take(random.nextInt(1, 6)) }
        return (typed + edges + nameWords + sampled + several).toSet()
    }

    private fun assertSame(stops: List<PlainStop>, lines: Map<Int, List<ConnectingRoute>>) {
        val all = StationMatching.results(StationMatching.index(stops), lines)
        fun List<StationResult>.pairs() = map { it.stop to it.lines }
        assertEquals(Afresh.results(Afresh.sortedByName(stops), lines), all.pairs())
        val counts = queries().map { query ->
            val expected = Afresh.results(Afresh.filter(stops, query), lines)
            assertEquals("query \"$query\"", expected, StationMatching.filter(all, query).pairs())
            expected.size
        }
        assertTrue("queries that match and ones that don't", counts.any { it == 0 } && counts.count { it > 0 } > 1000)
    }

    @Test
    fun `every query lists the same stations in the same order`() = assertSame(stops, lines)

    @Test
    fun `and before the lines load`() = assertSame(stops, emptyMap())

    @Test
    fun `and with the feed in another order and some lines missing`() =
        assertSame(stops.shuffled(Random(7)), lines.filterKeys { it % 3 != 0 })
}
