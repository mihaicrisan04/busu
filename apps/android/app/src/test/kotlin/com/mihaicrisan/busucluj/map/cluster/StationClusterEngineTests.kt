package com.mihaicrisan.busucluj.map.cluster

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos

private const val ORIGIN_LAT = 46.7712
private const val ORIGIN_LON = 23.6236
private const val METERS_PER_DEGREE = 111_320.0
private const val SCREEN_WIDTH = 393.0

private data class Station(
    override val id: String,
    override val lat: Double,
    override val lon: Double,
) : ClusterItem

private val metersPerLonDegree = METERS_PER_DEGREE * cos(Math.toRadians(ORIGIN_LAT))

private fun station(id: Int, east: Double = 0.0, north: Double = 0.0) =
    Station("$id", ORIGIN_LAT + north / METERS_PER_DEGREE, ORIGIN_LON + east / metersPerLonDegree)

class StationClusterEngineTests {
    private val engine = StationClusterEngine(soloBelowMetersPerUnit = 0.8)

    /** Lays [stations] out on a phone-wide screen showing [metersAcross] of ground. */
    private fun ids(stations: List<Station>, metersAcross: Double, selectedId: Int? = null): List<String> {
        val metersPerUnit = metersAcross / SCREEN_WIDTH
        val projection = Projection { lat, lon ->
            ScreenPoint(
                SCREEN_WIDTH / 2 + (lon - ORIGIN_LON) * metersPerLonDegree / metersPerUnit,
                400.0 + (ORIGIN_LAT - lat) * METERS_PER_DEGREE / metersPerUnit,
            )
        }
        return engine.items(stations, projection, metersPerUnit, selectedId?.toString()).map { it.id }
    }

    @Test
    fun aPairAcrossTheStreetMergesZoomedOut() {
        assertEquals(listOf("sc-1-2"), ids(listOf(station(1), station(2, east = 30.0)), metersAcross = 1000.0))
    }

    @Test
    fun everyStationStandsAlonePastTheCutOff() {
        assertEquals(listOf("v-1", "v-2"), ids(listOf(station(1), station(2, east = 30.0)), metersAcross = 300.0))
    }

    @Test
    fun stationsAStreetApartStaySeparate() {
        assertEquals(listOf("v-1", "v-2"), ids(listOf(station(1), station(2, east = 200.0)), metersAcross = 1000.0))
    }

    @Test
    fun theOpenStationNeverJoinsAGroup() {
        assertEquals(listOf("v-1", "v-2"), ids(listOf(station(1), station(2, east = 30.0)), metersAcross = 1000.0, selectedId = 2))
    }

    @Test
    fun groupsWalkStationsInIdOrder() {
        val trio = listOf(station(10, east = 20.0), station(9), station(2, east = 40.0))
        assertEquals(listOf("sc-2-9-10"), ids(trio, metersAcross = 1000.0))
    }
}
