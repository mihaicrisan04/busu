package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The station widget's honest overlay; the same cases as iOS `StationBoardTests`. */
class StationTimesTest {
    private val fetched = Instant.parse("2026-11-03T20:50:00Z")
    private val utc = ZoneId.of("UTC")

    private fun at(minutes: Double): Instant = fetched.plusMillis((minutes * 60_000).toLong())

    private fun bus(line: String, arrivesIn: Double, observedAt: Instant = fetched) = StationTimes.Live(
        line = line,
        routeType = 3,
        vehicleId = "v$line$arrivesIn",
        arrivalMillis = at(arrivesIn).toEpochMilli(),
        observedAtMillis = observedAt.toEpochMilli(),
    )

    private fun scheduled(line: String, vararg inMinutes: Double, exact: Boolean = false) =
        StationTimes.Scheduled(line, routeType = 3, passesMillis = inMinutes.map { at(it).toEpochMilli() }, exact = exact)

    private fun rows(live: List<StationTimes.Live>, timetable: List<StationTimes.Scheduled> = emptyList(), after: Double) =
        StationTimes.rows(live, timetable, at(after)).map { row ->
            when (val time = row.time) {
                is Time.Minutes -> "${row.line} ${time.minutes} min"
                is Time.Estimated -> "${row.line} ~${StationTimes.clockTime(time.at, utc)}"
                is Time.Scheduled -> "${row.line} ${if (time.exact) "" else "~"}${StationTimes.clockTime(time.at, utc)} timetable"
            }
        }

    @Test
    fun freshLiveDataShowsMinutes() {
        assertEquals(listOf("25 6 min"), rows(listOf(bus("25", 6.0)), after = 0.0))
        assertEquals(listOf("25 4 min"), rows(listOf(bus("25", 6.0)), after = 2.0))
    }

    @Test
    fun pastTwoMinutesTheBusShowsItsEstimatedClockTime() {
        assertEquals(listOf("25 ~20:56"), rows(listOf(bus("25", 6.0)), after = 2.1))
        assertEquals(listOf("25 ~20:56"), rows(listOf(bus("25", 6.0)), after = 5.5))
    }

    @Test
    fun aBusWhoseTimeHasPassedDrops() {
        assertEquals(listOf("25 0 min"), rows(listOf(bus("25", 1.0)), after = 1.4))
        assertEquals(emptyList<String>(), rows(listOf(bus("25", 1.0)), after = 1.6))
        assertEquals(emptyList<String>(), rows(listOf(bus("25", 4.0)), after = 4.6))
    }

    @Test
    fun pastTenMinutesTheLineIsScheduledOnly() {
        val live = listOf(bus("25", 15.0))
        val timetable = listOf(scheduled("25", 12.0, 30.0))
        assertEquals(listOf("25 ~21:05"), rows(live, timetable, after = 10.0))
        assertEquals(listOf("25 ~21:02 timetable"), rows(live, timetable, after = 10.1))
    }

    @Test
    fun aLiveBusWinsOverTheTimetableForItsLine() {
        val timetable = listOf(scheduled("25", 3.0), scheduled("35", 8.0))
        assertEquals(listOf("25 5 min", "35 ~20:58 timetable"), rows(listOf(bus("25", 5.0)), timetable, after = 0.0))
    }

    @Test
    fun oneRowPerLineSoonestFirstAndThreeAtMost() {
        val live = listOf(bus("25", 9.0), bus("25", 2.0), bus("35", 6.0))
        val timetable = listOf(scheduled("9", 4.0), scheduled("101", 1.0))
        assertEquals(listOf("101 ~20:51 timetable", "25 2 min", "9 ~20:54 timetable"), rows(live, timetable, after = 0.0))
    }

    @Test
    fun aScheduledPassDropsHalfAMinuteAfterItsTimeLikeABus() {
        val timetable = listOf(scheduled("25", 2.0, 14.0))
        assertEquals(listOf("25 ~20:52 timetable"), rows(emptyList(), timetable, after = 2.4))
        assertEquals(listOf("25 ~21:04 timetable"), rows(emptyList(), timetable, after = 2.5))
    }

    @Test
    fun aScheduledTimeIsExactOnlyAtTheLinesFirstStop() {
        val timetable = listOf(scheduled("25", 4.0), scheduled("35", 6.0, exact = true))
        assertEquals(listOf("25 ~20:54 timetable", "35 20:56 timetable"), rows(emptyList(), timetable, after = 0.0))
    }

    @Test
    fun aTimetableSavedBeforeExactExistedStillLoadsAsApproximate() {
        val old = """{"lines":[{"line":"25","routeType":3,"passesMillis":[${at(4.0).toEpochMilli()}]}],"savedAtMillis":0}"""
        val saved = Json.decodeFromString<StationTimes.Timetable>(old)
        assertEquals(listOf("25 ~20:54 timetable"), rows(emptyList(), saved.lines, after = 0.0))
        val exact = StationTimes.Timetable(listOf(scheduled("35", 6.0, exact = true)), 0)
        assertEquals(exact, Json.decodeFromString<StationTimes.Timetable>(Json.encodeToString(exact)))
    }

    @Test
    fun aLinesDirectionsStayApartAndTheSoonestPassSetsExact() {
        // the line starts here one way (exact) and passes through the other way
        val timetable = listOf(scheduled("25", 4.0, 20.0), scheduled("25", 2.0, 10.0, exact = true))
        assertEquals(listOf("25 20:52 timetable"), rows(emptyList(), timetable, after = 0.0))
        assertEquals(listOf("25 ~20:54 timetable"), rows(emptyList(), timetable, after = 2.5))
        assertEquals(listOf("25 21:00 timetable"), rows(emptyList(), timetable, after = 4.5))
    }

    @Test
    fun aDayTimetableKeepsEachDirectionWithItsOwnExact() {
        val directions = listOf(
            StopDayLine("25", routeType = 3, directionId = 0, headsign = "Unirii", passes = listOf(at(4.0).toEpochMilli().toDouble())),
            StopDayLine("25", routeType = 3, directionId = 1, headsign = "Mănăștur", passes = listOf(at(2.0).toEpochMilli().toDouble()), exact = true),
        )
        assertEquals(
            listOf(scheduled("25", 4.0), scheduled("25", 2.0, exact = true)),
            directions.map(StationTimes.Scheduled::of),
        )
    }

    @Test
    fun onlyAnAgingBusOrAnInexactPassReadsApproximate() {
        assertFalse(Time.Minutes(4, fetched).isApproximate)
        assertTrue(Time.Estimated(fetched).isApproximate)
        assertTrue(Time.Scheduled(fetched, exact = false).isApproximate)
        assertFalse(Time.Scheduled(fetched, exact = true).isApproximate)
    }

    private fun arrival(etaMinutes: Int, positionAt: Instant) = StopArrival(
        vehicleId = "v1", routeId = 25, routeShortName = "25", routeType = 3, tripId = "25_0",
        headsign = "Unirii", etaMinutes = etaMinutes, stopsAway = 2, positionAt = positionAt.toEpochMilli().toDouble(),
    )

    @Test
    fun theEtaCountsFromTheFetchAndThePositionOnlyAgesIt() {
        val live = StationTimes.Live.of(arrival(etaMinutes = 4, positionAt = at(-1.5)), fetched)
        assertEquals(at(4.0), live.arrival)
        assertEquals(at(-1.5), live.observedAt)
        assertEquals(listOf("25 4 min"), rows(listOf(live), after = 0.0))
        assertTrue(StationTimes.liveTime(live, at(0.4)) is Time.Minutes)
        assertTrue(StationTimes.liveTime(live, at(0.6)) is Time.Estimated)
    }

    @Test
    fun aPositionAheadOfTheFetchIsNoFresherThanTheFetch() {
        val live = StationTimes.Live.of(arrival(etaMinutes = 4, positionAt = at(0.5)), fetched)
        assertEquals(at(4.0), live.arrival)
        assertEquals(fetched, live.observedAt)
    }

    @Test
    fun nextChangeIsTheSoonestMinuteOrThreshold() {
        val live = listOf(bus("25", 6.0))
        // 6 min reads 5 once under 5.5 min to go
        assertEquals(at(0.5).plusMillis(1), StationTimes.nextChange(live, emptyList(), at(0.0)))
        // between 2 and 10 min old, the estimate holds until the 10-minute mark or its drop
        assertEquals(at(6.5), StationTimes.nextChange(live, emptyList(), at(3.0)))
        assertEquals(at(2.5), StationTimes.nextChange(emptyList(), listOf(scheduled("25", 2.0)), at(2.0)))
        assertNull(StationTimes.nextChange(emptyList(), emptyList(), at(0.0)))
    }

    @Test
    fun theTimetableIsSavedOncePerCityDayOrWhenALineRunsOut() {
        val zone = ZoneId.of("Europe/Bucharest")
        val saved = StationTimes.Timetable(listOf(scheduled("25", 30.0, 60.0)), fetched.toEpochMilli())
        assertTrue(StationTimes.isTimetableDue(null, fetched, zone))
        assertFalse(StationTimes.isTimetableDue(saved, at(45.0), zone))
        // 22:50 in Cluj; past midnight it's a new day
        assertTrue(StationTimes.isTimetableDue(saved, at(75.0), zone))
        // the last pass went by: fetched again, but not more often than every 5 minutes
        val nextOnly = StationTimes.Timetable(listOf(scheduled("25", 2.0)), fetched.toEpochMilli())
        assertFalse(StationTimes.isTimetableDue(nextOnly, at(4.0), zone))
        assertTrue(StationTimes.isTimetableDue(nextOnly, at(5.0), zone))
        // a line runs out only once every direction has
        val oneWayDone = StationTimes.Timetable(listOf(scheduled("25", 2.0), scheduled("25", 30.0)), fetched.toEpochMilli())
        assertFalse(StationTimes.isTimetableDue(oneWayDone, at(10.0), zone))
    }

    @Test
    fun halfMinutesRoundAwayFromZero() {
        assertEquals(3, StationTimes.minutes(until = fetched.plusSeconds(150), from = fetched))
        assertEquals(-1, StationTimes.minutes(until = fetched, from = fetched.plusSeconds(30)))
    }
}
