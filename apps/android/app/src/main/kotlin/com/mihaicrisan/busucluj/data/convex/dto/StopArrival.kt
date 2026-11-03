package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * One bus approaching a stop, from `queries:stopArrivals` — already sorted by
 * ETA server-side. ETA is a distance-based estimate (the Cluj GTFS has no
 * scheduled stop times), so surface it as such.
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
