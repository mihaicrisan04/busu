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
    @Contextual val stopLat: Double,
    @Contextual val stopLon: Double,
) {
    val coordinate: Coordinate get() = Coordinate(stopLat, stopLon)

    /** Placed on the map; one made [unlocated] isn't until the stops load. */
    val isLocated: Boolean get() = stopLat != 0.0 || stopLon != 0.0

    /** A pin on the stop in Google Maps: its app takes the link when installed, the browser otherwise. */
    val googleMapsUrl: String? get() = if (isLocated) "https://www.google.com/maps/search/?api=1&query=$stopLat,$stopLon" else null

    companion object {
        /** A stop known only by its id and name, as a favourite keeps it. */
        fun unlocated(stopId: Int, name: String) = PlainStop(id = "", stopId = stopId, stopName = name, stopLat = 0.0, stopLon = 0.0)
    }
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
