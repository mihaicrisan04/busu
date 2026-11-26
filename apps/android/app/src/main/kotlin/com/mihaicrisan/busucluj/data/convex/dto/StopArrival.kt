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
 * The next scheduled pass of one line+direction at a stop, from
 * `actions:getStopTimetable`: the terminal departure plus the estimated travel
 * time, so as rough as [StopArrival]. Only at the line's first stop is it the
 * published departure itself, [exact]; unknown reads as approximate. [time] is
 * on the city's clock, [at] in epoch milliseconds.
 */
@Serializable
data class StopPass(
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    val routeColor: String? = null,
    val tripId: String,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val headsign: String,
    val time: String,
    @Contextual val at: Double,
    val exact: Boolean = false,
)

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
)
