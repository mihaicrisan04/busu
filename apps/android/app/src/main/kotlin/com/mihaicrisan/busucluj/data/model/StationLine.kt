package com.mihaicrisan.busucluj.data.model

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopPass
import java.time.Instant
import kotlin.math.ceil

/**
 * One line+direction at a station: its next live bus and the one after, or, with
 * no bus out, its next scheduled pass. In Cluj a trip id is a line+direction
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
    val following: StopArrival?,
    val scheduled: StopPass?,
    val minutesAway: Int,
) {
    companion object {
        /**
         * Live rows win; a scheduled row only for a line+direction with no live bus
         * and a pass still ahead. Soonest first, live before scheduled, then by line
         * and trip so equal rows keep their order between updates.
         */
        fun merge(live: List<StopArrival>, timetable: List<StopPass>, now: Instant): List<StationLine> {
            val buses = live.sortedBy { it.etaMinutes }.groupBy { it.tripId }
            val liveLines = buses.values.map { trip ->
                val next = trip.first()
                StationLine(
                    tripId = next.tripId,
                    routeId = next.routeId,
                    routeShortName = next.routeShortName,
                    routeType = next.routeType,
                    headsign = next.headsign,
                    arrival = next,
                    following = trip.getOrNull(1),
                    scheduled = null,
                    minutesAway = next.etaMinutes,
                )
            }
            val scheduledLines = timetable.mapNotNull { pass ->
                val seconds = (pass.at - now.toEpochMilli()) / 1000
                if (pass.tripId in buses || seconds <= -60) return@mapNotNull null
                StationLine(
                    tripId = pass.tripId,
                    routeId = pass.routeId,
                    routeShortName = pass.routeShortName,
                    routeType = pass.routeType,
                    headsign = pass.headsign,
                    arrival = null,
                    following = null,
                    scheduled = pass,
                    minutesAway = ceil(seconds / 60).toInt().coerceAtLeast(0),
                )
            }
            return (liveLines + scheduledLines).sortedWith(
                compareBy<StationLine>({ it.minutesAway }, { it.arrival == null }, { it.routeShortName }, { it.tripId }),
            )
        }
    }
}
