package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * One bus approaching a stop, from `queries:stopArrivals` — already sorted by
 * ETA server-side. The ETA is an estimate (the Cluj GTFS has no scheduled stop
 * times): [etaSource] says whether it was learned from past runs ("learned") or
 * is distance at a flat speed ("estimate"). It was worked out from the bus's
 * position at [positionAt], epoch milliseconds. Older backends send neither.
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
    @Contextual val positionAt: Double? = null,
    val etaSource: String? = null,
)

/**
 * The next scheduled pass of one line+direction at a stop, from
 * `actions:getStopTimetable`: the terminal departure plus the estimated travel
 * time, so as rough as [StopArrival]. [time] is on the city's clock, [at] in
 * epoch milliseconds.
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
)

/**
 * One line+direction's scheduled passes at a stop over the service day, from
 * `queries:stopDayTimetable`, in epoch milliseconds.
 */
@Serializable
data class StopDayLine(
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val headsign: String,
    val passes: List<@Contextual Double>,
)
