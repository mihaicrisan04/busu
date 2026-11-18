package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * One bus approaching a stop, from `queries:stopArrivals` — already sorted by
 * ETA server-side. The ETA is an estimate (the Cluj GTFS has no scheduled stop
 * times), counted to when the backend answered, from the bus's position at
 * [positionAt], epoch milliseconds.
 */
@Serializable
data class StopArrival(
    val vehicleId: String,
    val label: String? = null,
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    val routeColor: String? = null,
    val tripId: String,
    val headsign: String,
    @Serializable(with = ConvexInt::class) val etaMinutes: Int,
    @Serializable(with = ConvexInt::class) val stopsAway: Int,
    @Contextual val positionAt: Double,
)

/**
 * A scheduled pass of one line+direction at a stop: the terminal departure
 * plus the estimated travel time, so as rough as [StopArrival]. Only at the
 * line's first stop is it the published departure itself, [exact]; unknown
 * reads as approximate. [at] in epoch milliseconds.
 * `actions:getStopTimetable` answers the next one per line+direction, with the
 * ids; [day] fills in the rest of the day from `queries:stopDayTimetable`.
 */
@Serializable
data class StopPass(
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    val tripId: String,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val headsign: String,
    @Contextual val at: Double,
    val exact: Boolean = false,
) {
    companion object {
        /**
         * Every pass today of the line+directions in [next], which carry the
         * ids the day's rows lack. One the day's timetable doesn't have keeps
         * its next pass alone.
         */
        fun day(day: List<StopDayLine>, next: List<StopPass>): List<StopPass> = next.flatMap { pass ->
            val row = day.firstOrNull { it.serves(pass) } ?: return@flatMap listOf(pass)
            row.passes.map { pass.copy(at = it, exact = row.exact) }
        }
    }
}

/**
 * One line+direction's scheduled passes at a stop over the service day, from
 * `queries:stopDayTimetable`, in epoch milliseconds. [exact] as on [StopPass].
 */
@Serializable
data class StopDayLine(
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val headsign: String,
    val passes: List<@Contextual Double>,
    val exact: Boolean = false,
) {
    /** The day's row carries no ids, so it matches [pass] by line and direction. */
    fun serves(pass: StopPass) = routeShortName == pass.routeShortName && directionId == pass.directionId
}
