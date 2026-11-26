package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The in-app station rows: the sheet, the sideways board and starred stations, on the same rules as the widget. */
class StationLineTest {
    private val now = Instant.ofEpochSecond(1_800_000_000)

    private fun at(minutes: Double): Instant = now.plusMillis((minutes * 60_000).toLong())

    private fun bus(vehicleId: String, trip: String, eta: Int, seen: Double = 0.0) = StopArrival(
        vehicleId = vehicleId, routeId = 25, routeShortName = "25", routeType = 3,
        tripId = trip, headsign = "Str. Unirii", etaMinutes = eta, stopsAway = 1,
        positionAt = at(seen).toEpochMilli().toDouble(),
    )

    private fun pass(trip: String, inMinutes: Double, line: String = "35", exact: Boolean = false) = StopPass(
        routeId = 35, routeShortName = line, routeType = 3, tripId = trip, directionId = 0,
        headsign = "Zorilor", time = "08:41", at = at(inMinutes).toEpochMilli().toDouble(), exact = exact,
    )

    private fun merge(live: List<StopArrival>, timetable: List<StopPass> = emptyList(), after: Double = 0.0) =
        StationLine.merge(StationArrivals(live, fetchedAt = now), timetable, at(after))

    @Test
    fun groupsBusesPerLineAndDirection() {
        val lines = merge(listOf(bus("b", "25_0", 9), bus("a", "25_0", 3), bus("c", "25_1", 5)))
        assertEquals(listOf("25_0", "25_1"), lines.map { it.tripId })
        assertEquals("a", lines[0].arrival?.vehicleId)
        assertEquals(Time.Minutes(9, at(9.0)), lines[0].following)
        assertNull(lines[1].following)
    }

    @Test
    fun aLiveBusHidesItsScheduledPass() {
        val lines = merge(listOf(bus("a", "25_0", 12)), listOf(pass("25_0", 2.0), pass("35_0", 4.0)))
        assertEquals(listOf("35_0", "25_0"), lines.map { it.tripId })
        assertNull(lines[0].arrival)
        assertTrue(lines[1].time is Time.Minutes)
    }

    @Test
    fun freshMinutesTurnIntoAnEstimateOnceThePositionIsTwoMinutesOld() {
        val live = listOf(bus("a", "25_0", 8, seen = -1.5))
        assertEquals(Time.Minutes(8, at(8.0)), merge(live).single().time)
        // no new data: the same bus half a minute later
        assertEquals(Time.Minutes(8, at(8.0)), merge(live, after = 0.4).single().time)
        val aging = merge(live, after = 0.6).single()
        assertEquals(Time.Estimated(at(8.0)), aging.time)
        assertTrue(aging.time.isApproximate)
        assertEquals("a", aging.arrival?.vehicleId)
        assertEquals(7, aging.minutesAway)
    }

    @Test
    fun theBusAfterAgesByTheSameRule() {
        val lines = merge(listOf(bus("a", "25_0", 3), bus("b", "25_0", 9, seen = -2.5)))
        assertEquals(Time.Minutes(3, at(3.0)), lines.single().time)
        assertEquals(Time.Estimated(at(9.0)), lines.single().following)
    }

    @Test
    fun aBusTooOldOrPastItsTimeFallsBackToTheTimetable() {
        val timetable = listOf(pass("25_0", 14.0, line = "25"))
        val tooOld = merge(listOf(bus("a", "25_0", 12, seen = -5.0)), timetable, after = 5.1).single()
        assertNull(tooOld.arrival)
        assertEquals(Time.Scheduled(at(14.0), exact = false), tooOld.time)
        val gone = merge(listOf(bus("a", "25_0", 1)), timetable, after = 1.6).single()
        assertNull(gone.arrival)
    }

    @Test
    fun aPassIsApproximateUnlessItsThePublishedDeparture() {
        val lines = merge(emptyList(), listOf(pass("35_0", 4.0), pass("9_0", 6.0, line = "9", exact = true)))
        assertEquals(listOf(true, false), lines.map { it.time.isApproximate })
        assertFalse(merge(listOf(bus("a", "25_0", 3))).single().time.isApproximate)
    }

    @Test
    fun dropsPassesHalfAMinuteAfterTheyWentBy() {
        assertEquals(1, merge(emptyList(), listOf(pass("35_0", -0.4))).size)
        assertTrue(merge(emptyList(), listOf(pass("35_0", -0.6))).isEmpty())
    }

    @Test
    fun aPassCountsRoundedMinutesLikeTheWidget() {
        assertEquals(3, merge(emptyList(), listOf(pass("35_0", 2.5))).single().minutesAway)
        assertEquals(2, merge(emptyList(), listOf(pass("35_0", 2.4))).single().minutesAway)
    }

    @Test
    fun tiesGoLiveFirstThenByLineAndTrip() {
        val lines = merge(listOf(bus("a", "25_1", 4), bus("b", "25_0", 4)), listOf(pass("35_0", 4.0)))
        assertEquals(listOf("25_0", "25_1", "35_0"), lines.map { it.tripId })
    }
}
