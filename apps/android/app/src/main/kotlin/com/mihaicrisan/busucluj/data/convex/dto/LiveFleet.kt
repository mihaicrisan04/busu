package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong
import kotlinx.serialization.Serializable

private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSX").withZone(ZoneOffset.UTC)

/**
 * Mirrors queries:liveFleet: the rows of queries:liveVehicles, sent as one array per
 * field so the answer is about a quarter of the size.
 */
@Serializable
data class LiveFleet(val routes: Routes, val newestFix: Double, val vehicles: Vehicles) {
    @Serializable
    data class Routes(
        val ids: List<@Serializable(with = ConvexInt::class) Int>,
        val shortNames: List<String>,
        val colors: List<String?>,
        val types: List<@Serializable(with = ConvexInt::class) Int>,
    )

    @Serializable
    data class Vehicles(
        val ids: List<String>,
        val labels: List<String?>,
        val latitudes: List<Double>,
        val longitudes: List<Double>,
        val secondsBeforeNewest: List<Double>,
        val routes: List<@Serializable(with = ConvexInt::class) Int>,
        val tripIds: List<String?>,
    )

    /** Throws when the arrays don't line up. */
    fun toVehicles(): List<Vehicle> = vehicles.ids.mapIndexed { i, id ->
        val route = vehicles.routes[i]
        val fixedAt = Instant.ofEpochMilli((newestFix - vehicles.secondsBeforeNewest[i] * 1000).roundToLong())
        Vehicle(
            id = id,
            label = vehicles.labels[i],
            latitude = vehicles.latitudes[i],
            longitude = vehicles.longitudes[i],
            timestamp = TIMESTAMP.format(fixedAt),
            routeId = routes.ids[route],
            tripId = vehicles.tripIds[i],
            routeShortName = routes.shortNames[route],
            routeColor = routes.colors[route],
            routeType = routes.types[route],
        )
    }
}
