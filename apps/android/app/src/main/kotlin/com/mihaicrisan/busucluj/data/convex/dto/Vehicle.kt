package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlinx.serialization.Contextual
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Mirrors queries:liveVehicles — the backend only emits in-service vehicles with
 * coordinates and a resolvable route, enriched with route identity.
 */
@Serializable
data class Vehicle(
    @SerialName("_id") val id: String,
    val label: String? = null,
    @Contextual val latitude: Double,
    @Contextual val longitude: Double,
    val timestamp: String? = null,
    @Contextual val speed: Double? = null,
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val tripId: String? = null,
    val routeShortName: String,
    val routeColor: String? = null,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    val wheelchairAccessible: String? = null,
    val bikeAccessible: String? = null,
) {
    val coordinate: Coordinate get() = Coordinate(latitude, longitude)
    val isWheelchairAccessible: Boolean get() = wheelchairAccessible == "WHEELCHAIR_ACCESSIBLE"
    val isBikeAccessible: Boolean get() = bikeAccessible == "BIKE_ACCESSIBLE"
}
