package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.model.StationLine
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationLineTest {
    private val now = Instant.ofEpochSecond(1_800_000_000)

    private fun bus(vehicleId: String, trip: String, eta: Int) = StopArrival(
        vehicleId = vehicleId, routeId = 25, routeShortName = "25", routeType = 3,
        tripId = trip, headsign = "Str. Unirii", etaMinutes = eta, stopsAway = 1,
        positionAt = 0.0,
    )

    private fun pass(trip: String, inMinutes: Double, line: String = "35") = StopPass(
        routeId = 35, routeShortName = line, routeType = 3, tripId = trip, directionId = 0,
        headsign = "Zorilor", time = "08:41", at = now.toEpochMilli() + inMinutes * 60_000,
    )

    @Test
    fun groupsBusesPerLineAndDirection() {
        val lines = StationLine.merge(
            live = listOf(bus("b", "25_0", 9), bus("a", "25_0", 3), bus("c", "25_1", 5)),
            timetable = emptyList(),
            now = now,
        )
        assertEquals(listOf("25_0", "25_1"), lines.map { it.tripId })
        assertEquals("a", lines[0].arrival?.vehicleId)
        assertEquals("b", lines[0].following?.vehicleId)
        assertNull(lines[1].following)
    }

    @Test
    fun aLiveBusHidesItsScheduledPass() {
        val lines = StationLine.merge(
            live = listOf(bus("a", "25_0", 12)),
            timetable = listOf(pass("25_0", 2.0), pass("35_0", 4.0)),
            now = now,
        )
        assertEquals(listOf("35_0", "25_0"), lines.map { it.tripId })
        assertNotNull(lines[0].scheduled)
        assertNull(lines[1].scheduled)
    }

    @Test
    fun dropsPassesThatAlreadyWentBy() {
        assertTrue(StationLine.merge(emptyList(), listOf(pass("35_0", -2.0)), now).isEmpty())
    }

    @Test
    fun aPassCountsWholeMinutesUp() {
        val line = StationLine.merge(emptyList(), listOf(pass("35_0", 2.5)), now).single()
        assertEquals(3, line.minutesAway)
    }

    @Test
    fun tiesGoLiveFirstThenByLineAndTrip() {
        val lines = StationLine.merge(
            live = listOf(bus("a", "25_1", 4), bus("b", "25_0", 4)),
            timetable = listOf(pass("35_0", 4.0)),
            now = now,
        )
        assertEquals(listOf("25_0", "25_1", "35_0"), lines.map { it.tripId })
    }
}
