package com.mihaicrisan.busucluj.data.model

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Instant

/** A station's live arrivals as they came in: their ETAs count from [fetchedAt]. */
data class StationArrivals(val buses: List<StopArrival>, val fetchedAt: Instant)

/**
 * One line+direction at a station: its next live bus, or, with no bus worth
 * showing, its next scheduled pass, then the two buses after it as clock times.
 * Times follow the [StationTimes] rules at the moment of the merge: minutes
 * while the bus's position is fresh, its estimated clock time while it ages,
 * the timetable after that. In Cluj a trip id is a line+direction
 * (`{routeId}_{directionId}`), so it's the key. Twin of iOS `StationLine`.
 */
@Immutable
data class StationLine(
    val tripId: String,
    val routeId: Int,
    val routeShortName: String,
    val routeType: Int,
    val headsign: String,
    /** The next live bus, null for a scheduled row. */
    val arrival: StopArrival?,
    val time: StationTimes.Time,
    /** Up to two buses after the next one: further live buses, then passes. */
    val later: List<StationTimes.Later>,
    val minutesAway: Int,
) {
    companion object {
        /** The station's lines at [now] by the widget's rule ([StationTimes.lines]), one per trip, [starred] route ids first. */
        fun merge(
            live: StationArrivals,
            timetable: List<StopPass>,
            now: Instant,
            starred: Set<Int> = emptySet(),
        ): List<StationLine> = StationTimes.lines(
            live = live.buses.map { Trip(it.tripId, it.routeId) to it },
            scheduled = timetable.map { Trip(it.tripId, it.routeId) to it.pass },
            now = now,
            order = StationTimes.Order.StarredFirst { it.routeId in starred },
            arrival = { StationTimes.Live.of(it, live.fetchedAt) },
        ).map { line ->
            StationLine(
                tripId = line.key.id,
                routeId = line.key.routeId,
                routeShortName = line.line,
                routeType = line.routeType,
                headsign = line.headsign.orEmpty(),
                arrival = line.bus,
                time = line.time,
                later = line.later,
                minutesAway = StationTimes.minutes(until = line.time.at, from = now).coerceAtLeast(0),
            )
        }

        /**
         * Where a station's lines go, most served first: their distinct
         * destinations as the feed writes them, less a leading "Disp.", at most
         * three ("Clăbucet", "VIVO").
         */
        fun destinations(lines: List<StationLine>): List<String> {
            val names = lines.map { it.headsign.removePrefix(DISPATCH).trim() }
            val counts = names.groupingBy { it }.eachCount()
            // sortedByDescending is stable, so equally served destinations keep the lines' order
            return names.distinct().sortedByDescending { counts.getValue(it) }.take(3)
        }

        private const val DISPATCH = "Disp."
    }

    /** A trip's id and its route's: the line's key, and what starring matches. */
    private data class Trip(val id: String, val routeId: Int)
}

private val StopPass.pass: StationTimes.Pass
    get() = StationTimes.Pass(routeShortName, routeType, Instant.ofEpochMilli(at.toLong()), exact, headsign)
