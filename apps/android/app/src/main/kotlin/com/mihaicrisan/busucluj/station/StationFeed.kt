package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.data.convex.ConvexHttp
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * A station's data over plain HTTP, for the station widget and the watched
 * station: the day's timetable and fresh live arrivals.
 */
object StationFeed {
    /** One backend sync tick (20s) after waking it. */
    private val SYNC_TICK: Duration = Duration.ofSeconds(21)

    /**
     * The backend fetches live vehicles only while some client is active, and
     * while idle it still serves positions up to five minutes old: waking it and
     * waiting one sync tick makes the next read fresh. Only an idle backend needs the wait.
     */
    suspend fun wake() {
        if (ConvexHttp.wake()) delay(SYNC_TICK.toMillis())
    }

    suspend fun arrivals(stopId: Int): List<StationTimes.Live> {
        val arrivals = ConvexHttp.stopArrivals(stopId)
        val fetchedAt = Instant.now()
        return arrivals.map { StationTimes.Live.of(it, fetchedAt) }
    }

    /** Every pass of the day. */
    suspend fun timetable(stopId: Int, now: Instant): StationTimes.Timetable {
        val lines = ConvexHttp.stopDayTimetable(stopId, now.toEpochMilli()).map { line ->
            StationTimes.Scheduled(line.routeShortName, line.routeType, line.passes.map(Double::toLong), line.exact)
        }
        return StationTimes.Timetable(lines.merged(), now.toEpochMilli())
    }

    /** A line's directions as one: the widget shows a line once, exact only when every direction is. */
    private fun List<StationTimes.Scheduled>.merged(): List<StationTimes.Scheduled> =
        groupBy { it.line }.map { (line, directions) ->
            StationTimes.Scheduled(
                line = line,
                routeType = directions.first().routeType,
                passesMillis = directions.flatMap { it.passesMillis }.sorted(),
                exact = directions.all { it.exact },
            )
        }
}
