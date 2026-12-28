package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlinx.serialization.Contextual
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A row of queries:liveVehicles, and of queries:liveFleet through [LiveFleet]. The
 * backend only emits in-service vehicles with coordinates and a resolvable route,
 * enriched with route identity.
 */
@Serializable
data class Vehicle(
    @SerialName("_id") val id: String,
    val label: String? = null,
    @Contextual val latitude: Double,
    @Contextual val longitude: Double,
    val timestamp: String? = null,
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val tripId: String? = null,
    val routeShortName: String,
    val routeColor: String? = null,
    @Serializable(with = ConvexInt::class) val routeType: Int,
) {
    val coordinate: Coordinate get() = Coordinate(latitude, longitude)
}
