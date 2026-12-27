package com.mihaicrisan.busucluj.feature.search

import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import org.junit.Assert.assertEquals
import org.junit.Test

class StationMatchingTest {
    private fun stop(id: Int, name: String) = PlainStop(id = "$id", stopId = id, stopName = name, stopLat = 0.0, stopLon = 0.0)

    private fun line(id: Int, name: String) = ConnectingRoute(routeId = id, routeShortName = name, routeType = 3)

    private val stops = listOf(
        stop(1, "P-ța Cipariu Sud"),
        stop(2, "Piața Mihai Viteazul Est Sosire"),
        stop(3, "Mihai Eminescu"),
        stop(4, "Memorandumului Nord"),
        stop(5, "Ștefan cel Mare"),
        stop(6, "Bariera CFR Nord"),
        stop(7, "Barieră CFR Sud"),
    )

    private fun ids(query: String) = StationMatching.filter(results(stops), query).map { it.stop.stopId }

    private fun results(stops: List<PlainStop>, lines: Map<Int, List<ConnectingRoute>> = emptyMap()) =
        StationMatching.results(StationMatching.index(stops), lines)

    @Test
    fun matchesIgnoringCaseAndDiacritics() {
        assertEquals(listOf(1), ids("cipa"))
        assertEquals(listOf(1), ids("CIPARIU"))
        assertEquals(listOf(3, 2), ids("mihai"))
        assertEquals(listOf(5), ids("stefan"))
        assertEquals(listOf(5), ids("ștefan"))
        assertEquals(listOf(6, 7), ids("bariera"))
        assertEquals(listOf(2), ids("mihai est"))
        assertEquals(emptyList<Int>(), ids("  "))
        assertEquals(emptyList<Int>(), ids("xyz"))
    }

    @Test
    fun foldsCommaAndCedillaVariants() {
        assertEquals("piata", StationMatching.fold("Piața"))
        assertEquals("piata", StationMatching.fold("Piaţa"))
        assertEquals("stefan", StationMatching.fold("Ştefan"))
    }

    @Test
    fun collapsesSameNamedStopsServingTheSameLines() {
        val twins = listOf(stop(10, "VIVO"), stop(11, "Vivo"))
        val lines = mapOf(10 to listOf(line(1, "24B")), 11 to listOf(line(1, "24B")))
        assertEquals(listOf(10), results(twins, lines).map { it.stop.stopId })
    }

    @Test
    fun keepsSameNamedStopsServingDifferentLinesApart() {
        val twins = listOf(stop(10, "Ploiești"), stop(11, "Ploiesti"))
        val lines = mapOf(10 to listOf(line(1, "10")), 11 to listOf(line(2, "52")))
        assertEquals(listOf(10, 11), results(twins, lines).map { it.stop.stopId })
    }

    @Test
    fun dropsStopsServingNoLineAndKeepsUnloadedOnes() {
        val lines = mapOf(1 to emptyList(), 2 to listOf(line(1, "25")))
        val results = results(listOf(stop(1, "A"), stop(2, "B"), stop(3, "C")), lines)
        assertEquals(listOf(2, 3), results.map { it.stop.stopId })
    }

    @Test
    fun sortsChipsInNaturalOrder() {
        val lines = mapOf(1 to listOf(line(3, "M26"), line(1, "25"), line(2, "9")))
        val result = results(listOf(stop(1, "A")), lines)
        assertEquals(listOf("9", "25", "M26"), result.first().lines.map { it.routeShortName })
    }

    @Test
    fun listsEveryStationAToZ() {
        assertEquals(listOf(6, 7, 4, 3, 1, 2, 5), results(stops).map { it.stop.stopId })
    }
}
