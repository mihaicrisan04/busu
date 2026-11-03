package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.widget.StationBoard.Time
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The station widget's honest overlay; the same cases as iOS `StationBoardTests`. */
class StationBoardTest {
    private val fetched = Instant.parse("2026-11-03T20:50:00Z")
    private val utc = ZoneId.of("UTC")

    private fun at(minutes: Double): Instant = fetched.plusMillis((minutes * 60_000).toLong())

    private fun bus(line: String, arrivesIn: Double, observedAt: Instant = fetched) = StationBoard.Live(
        line = line,
        routeType = 3,
        vehicleId = "v$line$arrivesIn",
        arrivalMillis = at(arrivesIn).toEpochMilli(),
        observedAtMillis = observedAt.toEpochMilli(),
    )

    private fun scheduled(line: String, vararg inMinutes: Double) =
        StationBoard.Scheduled(line, routeType = 3, passesMillis = inMinutes.map { at(it).toEpochMilli() })

    private fun rows(live: List<StationBoard.Live>, timetable: List<StationBoard.Scheduled> = emptyList(), after: Double) =
        StationBoard.rows(live, timetable, at(after)).map { row ->
            when (val time = row.time) {
                is Time.Minutes -> "${row.line} ${time.minutes} min"
                is Time.Estimated -> "${row.line} ~${StationBoard.clockTime(time.at, utc)}"
                is Time.Scheduled -> "${row.line} ${StationBoard.clockTime(time.at, utc)}"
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
        assertEquals(listOf("25 21:02"), rows(live, timetable, after = 10.1))
    }

    @Test
    fun aLiveBusWinsOverTheTimetableForItsLine() {
        val timetable = listOf(scheduled("25", 3.0), scheduled("35", 8.0))
        assertEquals(listOf("25 5 min", "35 20:58"), rows(listOf(bus("25", 5.0)), timetable, after = 0.0))
    }

    @Test
    fun oneRowPerLineSoonestFirstAndThreeAtMost() {
        val live = listOf(bus("25", 9.0), bus("25", 2.0), bus("35", 6.0))
        val timetable = listOf(scheduled("9", 4.0), scheduled("101", 1.0))
        assertEquals(listOf("101 20:51", "25 2 min", "9 20:54"), rows(live, timetable, after = 0.0))
    }

    @Test
    fun aScheduledPassDropsHalfAMinuteAfterItsTimeLikeABus() {
        val timetable = listOf(scheduled("25", 2.0, 14.0))
        assertEquals(listOf("25 20:52"), rows(emptyList(), timetable, after = 2.4))
        assertEquals(listOf("25 21:04"), rows(emptyList(), timetable, after = 2.5))
    }

    @Test
    fun ageCountsFromThePositionWhenItIsOlderThanTheFetch() {
        val arrival = StopArrival(
            vehicleId = "v1", routeId = 25, routeShortName = "25", routeType = 3, tripId = "25_0",
            headsign = "Unirii", etaMinutes = 4, stopsAway = 2, positionAt = at(-1.5).toEpochMilli().toDouble(),
        )
        val live = StationBoard.Live.of(arrival, fetched)
        assertEquals(at(2.5), live.arrival)
        assertEquals(at(-1.5), live.observedAt)
        assertTrue(StationBoard.liveTime(live, at(0.4)) is Time.Minutes)
        assertTrue(StationBoard.liveTime(live, at(0.6)) is Time.Estimated)
    }

    @Test
    fun withoutAPositionTheFetchIsTheAnchor() {
        val arrival = StopArrival(
            vehicleId = "v1", routeId = 25, routeShortName = "25", routeType = 3, tripId = "25_0",
            headsign = "Unirii", etaMinutes = 4, stopsAway = 2,
        )
        val live = StationBoard.Live.of(arrival, fetched)
        assertEquals(at(4.0), live.arrival)
        assertEquals(fetched, live.observedAt)
    }

    @Test
    fun nextChangeIsTheSoonestMinuteOrThreshold() {
        val live = listOf(bus("25", 6.0))
        // 6 min reads 5 once under 5.5 min to go
        assertEquals(at(0.5).plusMillis(1), StationBoard.nextChange(live, emptyList(), at(0.0)))
        // between 2 and 10 min old, the estimate holds until the 10-minute mark or its drop
        assertEquals(at(6.5), StationBoard.nextChange(live, emptyList(), at(3.0)))
        assertEquals(at(2.5), StationBoard.nextChange(emptyList(), listOf(scheduled("25", 2.0)), at(2.0)))
        assertNull(StationBoard.nextChange(emptyList(), emptyList(), at(0.0)))
    }

    @Test
    fun theTimetableIsSavedOncePerCityDayOrWhenALineRunsOut() {
        val zone = ZoneId.of("Europe/Bucharest")
        val saved = StationBoard.Timetable(listOf(scheduled("25", 30.0, 60.0)), fetched.toEpochMilli())
        assertTrue(StationBoard.isTimetableDue(null, fetched, zone))
        assertFalse(StationBoard.isTimetableDue(saved, at(45.0), zone))
        // 22:50 in Cluj; past midnight it's a new day
        assertTrue(StationBoard.isTimetableDue(saved, at(75.0), zone))
        // the last pass went by: fetched again, but not more often than every 5 minutes
        val nextOnly = StationBoard.Timetable(listOf(scheduled("25", 2.0)), fetched.toEpochMilli())
        assertFalse(StationBoard.isTimetableDue(nextOnly, at(4.0), zone))
        assertTrue(StationBoard.isTimetableDue(nextOnly, at(5.0), zone))
    }

    @Test
    fun halfMinutesRoundAwayFromZero() {
        assertEquals(3, StationBoard.minutes(until = fetched.plusSeconds(150), from = fetched))
        assertEquals(-1, StationBoard.minutes(until = fetched, from = fetched.plusSeconds(30)))
    }
}
