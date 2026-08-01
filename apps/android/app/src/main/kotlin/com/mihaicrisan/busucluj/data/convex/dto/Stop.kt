package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlinx.serialization.Contextual
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A physical stop, from `actions:getAllStops` — the full reference list (~913),
 * used to draw the map's station layer. Static data, cached in memory for the
 * session.
 */
@Serializable
data class PlainStop(
    @SerialName("_id") val id: String,
    @Serializable(with = ConvexInt::class) val stopId: Int,
    val stopName: String,
    val stopDesc: String? = null,
    @Contextual val stopLat: Double,
    @Contextual val stopLon: Double,
    @Serializable(with = ConvexInt::class) val locationType: Int? = null,
    val stopCode: String? = null,
) {
    val coordinate: Coordinate get() = Coordinate(stopLat, stopLon)
}

/**
 * The lines that serve a stop (any direction) — from `actions:getStopRoutes`.
 * Route-agnostic and static, so the repository caches it per stop and reuses it
 * across every line detail.
 */
@Serializable
data class PlainStopRoutes(
    @Serializable(with = ConvexInt::class) val stopId: Int,
    val routes: List<ConnectingRoute>,
)

/** One line serving a stop — enough to render a coloured, tappable chip. */
@Serializable
data class ConnectingRoute(
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val routeShortName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
)
