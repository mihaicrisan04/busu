package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.convex.ConvexHttp
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * A station's data over plain HTTP, for the station widget and the watched
 * station: the day's timetable and fresh live arrivals. Both fall back to the
 * older backend calls while the newer ones aren't deployed.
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
        val wasIdle = fallingBack({ ConvexHttp.wake() }) { ConvexHttp.heartbeat(); true }
        if (wasIdle) delay(SYNC_TICK.toMillis())
    }

    suspend fun arrivals(stopId: Int): List<StationBoard.Live> {
        val arrivals = ConvexHttp.stopArrivals(stopId)
        val fetchedAt = Instant.now()
        return arrivals.map { StationBoard.Live.of(it, fetchedAt) }
    }

    /** Every pass of the day, or each line's next pass from a backend without the day's list. */
    suspend fun timetable(stopId: Int, now: Instant): StationBoard.Timetable {
        val lines = fallingBack({
            ConvexHttp.stopDayTimetable(stopId, now.toEpochMilli()).map { line ->
                StationBoard.Scheduled(line.routeShortName, line.routeType, line.passes.map(Double::toLong))
            }
        }) {
            ConvexHttp.stopTimetable(stopId, now.toEpochMilli()).map {
                StationBoard.Scheduled(it.routeShortName, it.routeType, listOf(it.at.toLong()))
            }
        }
        return StationBoard.Timetable(lines.merged(), now.toEpochMilli())
    }

    /** A line's directions as one: the widget shows a line once. */
    private fun List<StationBoard.Scheduled>.merged(): List<StationBoard.Scheduled> =
        groupBy { it.line }.map { (line, directions) ->
            StationBoard.Scheduled(line, directions.first().routeType, directions.flatMap { it.passesMillis }.sorted())
        }

    private suspend fun <T> fallingBack(newer: suspend () -> T, older: suspend () -> T): T =
        try {
            newer()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            older()
        }
}
