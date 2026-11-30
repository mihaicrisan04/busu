package com.mihaicrisan.busucluj.widget

import android.content.res.Resources
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.StationArrivals
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.model.toDepartures
import com.mihaicrisan.busucluj.live.Follow
import com.mihaicrisan.busucluj.live.LiveContent
import com.mihaicrisan.busucluj.live.LiveFrame
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Instant
import java.time.LocalDate

/** A station widget's content: what [StationView] draws. */
data class StationWidgetSample(val name: String, val rows: List<StationTimes.Row>, val updatedAt: Instant)

/** A bus line at a sample station sheet: live buses due in [minutes], then timetable passes [scheduled] minutes after the sample clock. */
data class SampleLine(
    val line: String,
    val headsign: String,
    val minutes: List<Int>,
    val routeId: Int,
    val scheduled: List<Int> = emptyList(),
)

/** The sample data behind every in-app widget and notification graphic, so they all show the same stations and lines. */
object WidgetSamples {
    const val UNIRII = "Unirii"
    private const val MIHAI_VITEAZU = "Piața Mihai Viteazu"

    // GTFS route types of the sample lines
    private const val TRAM = 0
    const val BUS = 3
    private const val TROLLEYBUS = 11

    /** Today at 09:41 in Cluj: every sample's clock. */
    val now: Instant get() = LocalDate.now(City.zone).atTime(9, 41).atZone(City.zone).toInstant()

    /** Unirii, updated 09:41: 25 live in 3 min, 101 scheduled at 09:52, 35 live in 7 min (gift page, What's New, Settings, widget picker). */
    fun unirii(now: Instant = WidgetSamples.now) = StationWidgetSample(
        UNIRII,
        listOf(
            live("25", BUS, 3, "Disp. Clăbucet", now),
            scheduled("101", TRAM, 11, "Disp. Bucium", now),
            live("35", BUS, 7, "Zorilor", now),
        ),
        now,
    )

    /** Piața Mihai Viteazu, updated 09:41: 35 in 4, 9 in 7, 4 in 11 minutes, all live (paywall page 1). */
    fun mihaiViteazu(now: Instant = WidgetSamples.now) = StationWidgetSample(
        MIHAI_VITEAZU,
        listOf(
            live("35", BUS, 4, "Zorilor", now),
            live("9", BUS, 7, "Bucium", now),
            live("4", TROLLEYBUS, 11, "P-ța Gării Sud", now),
        ),
        now,
    )

    /** Piața Mihai Viteazu for the Live notification page: 35 in 4 min, 9 in 7 min live, 4 at 09:52 scheduled. */
    fun stationWatchSample(now: Instant = WidgetSamples.now) = StationWidgetSample(
        MIHAI_VITEAZU,
        listOf(
            live("35", BUS, 4, "Zorilor", now),
            live("9", BUS, 7, "Bucium", now),
            scheduled("4", TROLLEYBUS, 11, "P-ța Gării Sud", now),
        ),
        now,
    )

    /** Line 25 from Clăbucet every 6 minutes from 05:02: at 09:41 it reads 9:38 (gone), 9:44, 9:50, 9:56. */
    val line25: BoardSource = BoardSource("25", listOf(terminal("Clăbucet", every = 6, from = 5 * 60 + 2)))

    /** Lines 25 (Clăbucet 09:39 09:44 09:49 09:54, Snagov Nord 09:40 09:46 09:52 09:58) and 35 (Zorilor, P-ța Gării Sud, like Snagov Nord): the paywall's timetable widget. */
    val twoLines: List<BoardSource> = listOf(
        BoardSource("25", listOf(terminal("Clăbucet", every = 5), terminal("Snagov Nord", every = 6))),
        BoardSource("35", listOf(terminal("Zorilor", every = 6), terminal("P-ța Gării Sud", every = 6))),
    )

    /** A station sheet's rows built from [lines] through the sheet's own merge at [now] (onboarding, What's New). */
    fun stationLines(lines: List<SampleLine>, now: Instant = WidgetSamples.now): List<StationLine> {
        val live = lines.flatMap { sample ->
            sample.minutes.map { minutes ->
                StopArrival(
                    vehicleId = "sample-${sample.line}-$minutes",
                    routeId = sample.routeId,
                    routeShortName = sample.line,
                    routeType = BUS,
                    tripId = "sample-${sample.line}",
                    headsign = sample.headsign,
                    etaMinutes = minutes,
                    stopsAway = 1,
                    positionAt = now.toEpochMilli().toDouble(),
                )
            }
        }
        val timetable = lines.flatMap { sample ->
            sample.scheduled.map { minutes ->
                StopPass(
                    routeId = sample.routeId,
                    routeShortName = sample.line,
                    routeType = BUS,
                    tripId = "sample-${sample.line}",
                    directionId = 0,
                    headsign = sample.headsign,
                    at = now.plusSeconds(minutes * 60L).toEpochMilli().toDouble(),
                    exact = true,
                )
            }
        }
        return StationLine.merge(StationArrivals(live, fetchedAt = now), timetable, now)
    }

    /** "25 to Snagov Nord", 4 min to Piața Mihai Viteazu, 70 % of the way (paywall Lock screen page). */
    fun followedBus(resources: Resources): LiveContent {
        val now = now
        val watch = LiveWatch.Bus(stopId = 0, stopName = MIHAI_VITEAZU, vehicleId = "sample", line = "25", routeType = BUS, headsign = "Snagov Nord")
        val frame = LiveFrame.Bus(
            Follow.Reading.Due(StationTimes.Time.Minutes(4, now.plusSeconds(4 * 60))),
            LiveFrame.Progress(done = 7, total = 10),
            now,
        )
        return checkNotNull(LiveContent.of(resources, watch, frame))
    }

    /** A watched station's notification: [sample]'s rows as the live notification writes them. */
    fun stationWatch(resources: Resources, sample: StationWidgetSample = stationWatchSample()): LiveContent {
        val watch = LiveWatch.Station(stopId = 0, stopName = sample.name)
        return checkNotNull(LiveContent.of(resources, watch, LiveFrame.Station(sample.rows, sample.updatedAt)))
    }

    private fun live(line: String, routeType: Int, minutes: Long, headsign: String, now: Instant) = StationTimes.Row(
        line,
        routeType,
        StationTimes.Time.Minutes(minutes.toInt(), now.plusSeconds(minutes * 60)),
        headsign,
        later(minutes, now),
    )

    private fun scheduled(line: String, routeType: Int, minutes: Long, headsign: String, now: Instant) = StationTimes.Row(
        line,
        routeType,
        StationTimes.Time.Scheduled(now.plusSeconds(minutes * 60), exact = true),
        headsign,
        later(minutes, now),
    )

    /** The two buses after one due in [minutes]: 10 and 20 minutes behind it. */
    private fun later(minutes: Long, now: Instant) =
        listOf(10L, 20L).map { StationTimes.Later(now.plusSeconds((minutes + it) * 60), approximate = true) }

    /** A terminal leaving every [every] minutes from [from] (minutes of the day) until 23:00, every service day. */
    private fun terminal(name: String, every: Int, from: Int = 5 * 60 + 4): WidgetTimetable.Terminal {
        val times = (from until 23 * 60 step every).map { "%02d:%02d".format(it / 60, it % 60) }.toDepartures()
        return WidgetTimetable.Terminal(name, ServiceDay.entries.associateWith { times })
    }
}
