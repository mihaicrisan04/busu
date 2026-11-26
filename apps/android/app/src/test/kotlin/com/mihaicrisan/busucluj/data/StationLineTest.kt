package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.station.StationTimes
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

    /** A bus on [trip], `{routeId}_{directionId}` as in Cluj. */
    private fun bus(vehicleId: String, trip: String, eta: Int, seen: Double = 0.0, headsign: String = "Str. Unirii"): StopArrival {
        val routeId = trip.substringBefore("_").toInt()
        return StopArrival(
            vehicleId = vehicleId, routeId = routeId, routeShortName = "$routeId", routeType = 3,
            tripId = trip, headsign = headsign, etaMinutes = eta, stopsAway = 1,
            positionAt = at(seen).toEpochMilli().toDouble(),
        )
    }

    /** A pass of [trip], `{routeId}_{directionId}` as in Cluj. */
    private fun pass(trip: String, inMinutes: Double, exact: Boolean = false): StopPass {
        val (routeId, directionId) = trip.split("_").map(String::toInt)
        return StopPass(
            routeId = routeId, routeShortName = "$routeId", routeType = 3, tripId = trip, directionId = directionId,
            headsign = "Zorilor", at = at(inMinutes).toEpochMilli().toDouble(), exact = exact,
        )
    }

    private fun merge(
        live: List<StopArrival>,
        timetable: List<StopPass> = emptyList(),
        after: Double = 0.0,
        starred: Set<Int> = emptySet(),
    ) = StationLine.merge(StationArrivals(live, fetchedAt = now), timetable, at(after), starred)

    @Test
    fun groupsBusesPerLineAndDirection() {
        val lines = merge(listOf(bus("b", "25_0", 9), bus("a", "25_0", 3), bus("c", "25_1", 5)))
        assertEquals(listOf("25_0", "25_1"), lines.map { it.tripId })
        assertEquals("a", lines[0].arrival?.vehicleId)
        assertEquals(listOf(StationTimes.Later(at(9.0), approximate = false)), lines[0].later)
        assertTrue(lines[1].later.isEmpty())
    }

    @Test
    fun aLiveBusHidesItsScheduledPass() {
        val lines = merge(listOf(bus("a", "25_0", 12)), listOf(pass("25_0", 2.0), pass("35_0", 4.0)))
        assertEquals(listOf("25_0", "35_0"), lines.map { it.tripId })
        assertTrue(lines[0].time is Time.Minutes)
        assertNull(lines[1].arrival)
    }

    /** The order itself is [StationTimes.lines]' ([com.mihaicrisan.busucluj.station.StationTimesTest]); here a starred route id lifts its trips. */
    @Test
    fun starredRouteIdsLead() {
        val lines = merge(
            live = listOf(bus("a", "9_0", 3), bus("b", "42_0", 12)),
            timetable = listOf(pass("30_0", 1.0), pass("35_1", 6.0)),
            starred = setOf(42, 35),
        )
        assertEquals(listOf("42_0", "35_1", "9_0", "30_0"), lines.map { it.tripId })
        assertEquals(listOf(42, 35, 9, 30), lines.map { it.routeId })
    }

    @Test
    fun theDaysPassesTakeTheirLineIdsFromTheNextPass() {
        val next = listOf(pass("30_1", 4.0))
        val day = listOf(
            StopDayLine("30", routeType = 3, directionId = 1, headsign = "Zorilor", passes = listOf(4.0, 19.0).map { at(it).toEpochMilli().toDouble() }, exact = true),
            StopDayLine("30", routeType = 3, directionId = 0, headsign = "Gară", passes = listOf(0.0), exact = true),
        )
        val passes = StopPass.day(day, next)
        assertEquals(listOf("30_1", "30_1"), passes.map { it.tripId })
        assertEquals(listOf(at(4.0), at(19.0)).map { it.toEpochMilli().toDouble() }, passes.map { it.at })
        assertEquals(listOf(true, true), passes.map { it.exact })
        assertEquals(next, StopPass.day(emptyList(), next))
    }

    @Test
    fun destinationsAreTheMostServedAtMostThreeInTheFeedsCasing() {
        val lines = merge(
            listOf(
                bus("a", "25_0", 1, headsign = "Disp. Clăbucet"),
                bus("b", "24_0", 2, headsign = "VIVO"),
                bus("g", "24_1", 7, headsign = "VIVO"),
                bus("c", "9_0", 3, headsign = "Disp. Bucium"),
                bus("d", "1_0", 4, headsign = "Disp. Bucium"),
                bus("e", "6_0", 5, headsign = "Disp. Clăbucet"),
                bus("f", "30_0", 6, headsign = "Disp. Grigorescu"),
            ),
        )
        assertEquals(listOf("Clăbucet", "VIVO", "Bucium"), StationLine.destinations(lines))
        assertTrue(StationLine.destinations(emptyList()).isEmpty())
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
        assertEquals(listOf(StationTimes.Later(at(9.0), approximate = true)), lines.single().later)
    }

    @Test
    fun aBusTooOldOrPastItsTimeFallsBackToTheTimetable() {
        val timetable = listOf(pass("25_0", 14.0))
        val tooOld = merge(listOf(bus("a", "25_0", 12, seen = -5.0)), timetable, after = 5.1).single()
        assertNull(tooOld.arrival)
        assertEquals(Time.Scheduled(at(14.0), exact = false), tooOld.time)
        val gone = merge(listOf(bus("a", "25_0", 1)), timetable, after = 1.6).single()
        assertNull(gone.arrival)
    }

    @Test
    fun aPassIsApproximateUnlessItsThePublishedDeparture() {
        val lines = merge(emptyList(), listOf(pass("35_0", 4.0), pass("9_0", 6.0, exact = true)))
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
    fun tiesGoLiveFirstThenByLineAndDestination() {
        val lines = merge(listOf(bus("a", "25_1", 4, headsign = "Zorilor"), bus("b", "25_0", 4)), listOf(pass("35_0", 4.0)))
        assertEquals(listOf("25_0", "25_1", "35_0"), lines.map { it.tripId })
    }
}
