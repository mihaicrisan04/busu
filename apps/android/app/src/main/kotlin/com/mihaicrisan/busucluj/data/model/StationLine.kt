package com.mihaicrisan.busucluj.data.model

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import com.mihaicrisan.busucluj.station.StationTimes
import java.time.Instant

/** A station's live arrivals as they came in: their ETAs count from [fetchedAt]. */
data class StationArrivals(val buses: List<StopArrival>, val fetchedAt: Instant)

/**
 * One line+direction at a station: its next live bus and the one after, or, with
 * no bus worth showing, its next scheduled pass. Times follow the
 * [StationTimes] rules at the moment of the merge: minutes while the bus's
 * position is fresh, its estimated clock time while it ages, the timetable
 * after that. In Cluj a trip id is a line+direction (`{routeId}_{directionId}`),
 * so it's the key. Twin of iOS `StationLine`.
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
    /** When the bus after it comes, by the same rules. */
    val following: StationTimes.Time?,
    val minutesAway: Int,
) {
    companion object {
        /**
         * Live rows win; a scheduled row only for a line+direction with no bus
         * still worth showing and a pass still ahead. Soonest first, live before
         * scheduled, then by line and trip so equal rows keep their order between
         * updates.
         */
        fun merge(live: StationArrivals, timetable: List<StopPass>, now: Instant): List<StationLine> {
            val buses = live.buses
                .mapNotNull { bus -> StationTimes.liveTime(StationTimes.Live.of(bus, live.fetchedAt), now)?.let { bus to it } }
                .sortedBy { (_, time) -> time.at }
                .groupBy { (bus, _) -> bus.tripId }
            val liveLines = buses.values.map { trip ->
                val (next, time) = trip.first()
                StationLine(
                    tripId = next.tripId,
                    routeId = next.routeId,
                    routeShortName = next.routeShortName,
                    routeType = next.routeType,
                    headsign = next.headsign,
                    arrival = next,
                    time = time,
                    following = trip.getOrNull(1)?.second,
                    minutesAway = StationTimes.minutes(until = time.at, from = now),
                )
            }
            val scheduledLines = timetable.mapNotNull { pass ->
                val at = Instant.ofEpochMilli(pass.at.toLong())
                val minutes = StationTimes.minutes(until = at, from = now)
                if (pass.tripId in buses || minutes < 0) return@mapNotNull null
                StationLine(
                    tripId = pass.tripId,
                    routeId = pass.routeId,
                    routeShortName = pass.routeShortName,
                    routeType = pass.routeType,
                    headsign = pass.headsign,
                    arrival = null,
                    time = StationTimes.Time.Scheduled(at, pass.exact),
                    following = null,
                    minutesAway = minutes,
                )
            }
            return (liveLines + scheduledLines).sortedWith(
                compareBy<StationLine>({ it.minutesAway }, { it.arrival == null }, { it.routeShortName }, { it.tripId }),
            )
        }
    }
}
