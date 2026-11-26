package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.station.StationTimes.Time
import com.mihaicrisan.busucluj.widget.StationSnapshot
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The station widget's honest overlay; the same cases as iOS `StationCountdownTests` and `StationSnapshotTests`. */
class StationTimesTest {
    private val fetched = Instant.parse("2026-11-03T20:50:00Z")
    private val utc = ZoneId.of("UTC")

    private fun at(minutes: Double): Instant = fetched.plusMillis((minutes * 60_000).toLong())

    private fun bus(line: String, arrivesIn: Double, observedAt: Instant = fetched, to: String? = null) = StationTimes.Live(
        line = line,
        routeType = 3,
        vehicleId = "v$line$arrivesIn",
        arrivalMillis = at(arrivesIn).toEpochMilli(),
        observedAtMillis = observedAt.toEpochMilli(),
        headsign = to,
    )

    private fun scheduled(line: String, vararg inMinutes: Double, exact: Boolean = false, to: String? = null) = StationTimes.Scheduled(
        line,
        routeType = 3,
        passesMillis = inMinutes.map { at(it).toEpochMilli() },
        exact = exact,
        headsign = to,
    )

    private fun rows(
        live: List<StationTimes.Live>,
        timetable: List<StationTimes.Scheduled> = emptyList(),
        after: Double,
        limit: Int = 3,
        starred: Set<String> = emptySet(),
    ) = StationTimes.rows(live, timetable, at(after), limit, starred).map { row ->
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
    fun oneRowPerLineLiveFirstEachSoonestAndThreeAtMost() {
        val live = listOf(bus("25", 9.0), bus("25", 2.0), bus("35", 6.0))
        val timetable = listOf(scheduled("9", 4.0), scheduled("101", 1.0))
        assertEquals(listOf("25 2 min", "35 6 min", "101 ~20:51 timetable"), rows(live, timetable, after = 0.0))
    }

    /** The app's station rows order their lines the same way ([com.mihaicrisan.busucluj.data.StationLineTest]). */
    @Test
    fun starredLinesLeadThenLiveThenTheTimetable() {
        val live = listOf(bus("25", 9.0), bus("9", 3.0))
        val timetable = listOf(scheduled("30", 1.0), scheduled("35", 6.0), scheduled("101", 4.0))
        assertEquals(
            listOf("35 ~20:56 timetable", "9 3 min", "25 9 min", "30 ~20:51 timetable", "101 ~20:54 timetable"),
            rows(live, timetable, after = 0.0, limit = 7, starred = setOf("35")),
        )
    }

    @Test
    fun eachDirectionIsARowWithItsLaterBusesLiveFirstThenTheTimetable() {
        val live = listOf(bus("25", 2.0, to = "Clăbucet"), bus("25", 4.0, to = "Gară"), bus("25", 8.0, to = "Clăbucet"))
        val timetable = listOf(scheduled("25", 9.0, 17.0, 25.0, to = "Clăbucet"), scheduled("25", 12.0, to = "Gară"))
        val rows = StationTimes.rows(live, timetable, fetched)
        assertEquals(listOf("Clăbucet", "Gară"), rows.map { it.headsign })
        // 9 is taken for the 8's own run, so the timetable picks up at 17
        assertEquals(listOf(StationTimes.Later(at(8.0), false), StationTimes.Later(at(17.0), true)), rows[0].later)
        assertEquals(listOf(StationTimes.Later(at(12.0), true)), rows[1].later)
        val third = StationTimes.rows(live + bus("25", 14.0, to = "Clăbucet"), timetable, fetched)
        assertEquals(listOf(at(8.0), at(14.0)), third[0].later.map { it.at })
    }

    @Test
    fun aLaterBusAgesOnItsOwn() {
        val row = StationTimes.rows(listOf(bus("25", 3.0), bus("25", 9.0, observedAt = at(-3.0))), emptyList(), fetched).single()
        assertEquals(Time.Minutes(3, at(3.0)), row.time)
        assertEquals(listOf(StationTimes.Later(at(9.0), approximate = true)), row.later)
    }

    /** The backend pushes a watched station soonest first, a row per line, so the phone's own redraws keep that order. */
    @Test
    fun aWatchedStationIsSoonestFirstOneRowPerLine() {
        val live = listOf(bus("25", 9.0, to = "Clăbucet"), bus("25", 4.0, to = "Gară"), bus("9", 6.0))
        val rows = StationTimes.watchRows(live, listOf(scheduled("30", 2.0)), fetched)
        assertEquals(listOf("30", "25", "9"), rows.map { it.line })
        assertEquals(Time.Minutes(4, at(4.0)), rows[1].time)
    }

    @Test
    fun aScheduledRowShowsTheTwoPassesAfterIt() {
        val row = StationTimes.rows(emptyList(), listOf(scheduled("101", 3.0, 13.0, 23.0, 33.0, exact = true)), fetched).single()
        assertEquals(Time.Scheduled(at(3.0), exact = true), row.time)
        assertEquals(listOf(StationTimes.Later(at(13.0), false), StationTimes.Later(at(23.0), false)), row.later)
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
            listOf(scheduled("25", 4.0, to = "Unirii"), scheduled("25", 2.0, exact = true, to = "Mănăștur")),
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
    fun dayRowsCarryTheirDestinationIntoEveryPass() {
        val day = Json { ignoreUnknownKeys = true }.decodeFromString<List<StopDayLine>>(
            """[{"routeShortName":"25","routeType":3,"directionId":1,"headsign":"Disp. Clăbucet",""" +
                """"passes":[${at(0.0).toEpochMilli()},${at(10.0).toEpochMilli()}],"exact":false}]""",
        )
        val passes = StationTimes.Scheduled.of(day.single()).passes
        assertEquals(listOf("Disp. Clăbucet", "Disp. Clăbucet"), passes.map { it.headsign })
        assertEquals(listOf(at(0.0), at(10.0)), passes.map { it.at })
    }

    @Test
    fun aSnapshotSavedBeforeRowsNamedTheirDestinationStillDecodes() {
        val old = """{"live":[{"line":"35","routeType":3,"vehicleId":"v1","arrivalMillis":0,"observedAtMillis":0}],""" +
            """"timetable":{"lines":[{"line":"25","routeType":3,"passesMillis":[0],"exact":true}],"savedAtMillis":0}}"""
        val snapshot = Json.decodeFromString<StationSnapshot>(old)
        assertNull(snapshot.live.single().headsign)
        assertNull(snapshot.timetable?.lines?.single()?.headsign)
    }

    @Test
    fun aTimetableSavedBeforePassesNamedTheirDestinationIsFetchedAgain() {
        val zone = ZoneId.of("Europe/Bucharest")
        val named = StationTimes.Timetable(listOf(scheduled("25", 30.0, to = "Zorilor")), fetched.toEpochMilli())
        assertFalse(StationTimes.isTimetableDue(named, at(5.0), zone))
        val unnamed = StationTimes.Timetable(listOf(scheduled("25", 30.0)), fetched.toEpochMilli())
        assertTrue(StationTimes.isTimetableDue(unnamed, at(5.0), zone))
    }

    @Test
    fun theTimetableIsSavedOncePerCityDayOrWhenALineRunsOut() {
        val zone = ZoneId.of("Europe/Bucharest")
        val saved = StationTimes.Timetable(listOf(scheduled("25", 30.0, 60.0, to = "Zorilor")), fetched.toEpochMilli())
        assertTrue(StationTimes.isTimetableDue(null, fetched, zone))
        assertFalse(StationTimes.isTimetableDue(saved, at(45.0), zone))
        // 22:50 in Cluj; past midnight it's a new day
        assertTrue(StationTimes.isTimetableDue(saved, at(75.0), zone))
        // the last pass went by: fetched again, but not more often than every 5 minutes
        val nextOnly = StationTimes.Timetable(listOf(scheduled("25", 2.0, to = "Zorilor")), fetched.toEpochMilli())
        assertFalse(StationTimes.isTimetableDue(nextOnly, at(4.0), zone))
        assertTrue(StationTimes.isTimetableDue(nextOnly, at(5.0), zone))
        // a line runs out only once every direction has
        val oneWayDone = StationTimes.Timetable(
            listOf(scheduled("25", 2.0, to = "Zorilor"), scheduled("25", 30.0, to = "Gară")),
            fetched.toEpochMilli(),
        )
        assertFalse(StationTimes.isTimetableDue(oneWayDone, at(10.0), zone))
    }

    @Test
    fun halfMinutesRoundAwayFromZero() {
        assertEquals(3, StationTimes.minutes(until = fetched.plusSeconds(150), from = fetched))
        assertEquals(-1, StationTimes.minutes(until = fetched, from = fetched.plusSeconds(30)))
    }
}
