package com.mihaicrisan.busucluj.data.convex.dto

import com.mihaicrisan.busucluj.data.convex.ConvexInt
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlinx.serialization.Contextual
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Everything the route sheet needs in one read — `actions:getRouteBundle`. */
@Serializable
data class RouteBundle(
    val route: PlainRoute,
    val trips: List<PlainTrip>,
    val activeTrip: PlainTrip? = null,
    val shapes: List<TripShape>,
    val stops: List<PlainStopWithTime>,
)

/**
 * Every direction's route and stops, downloaded together. Shown, saved and
 * replaced as one, so an old route never meets new stops. Twin of iOS `FullLine`.
 */
@Serializable
data class FullLine(
    /** Carries every direction's polyline. */
    val bundle: RouteBundle,
    val directionStops: Map<Int, List<PlainStopWithTime>>,
) {
    /** No direction lacks its route or its stops: worth saving. */
    val hasEveryPart: Boolean
        get() = bundle.trips.isNotEmpty() && bundle.trips.all { trip ->
            !directionStops[trip.directionId].isNullOrEmpty() &&
                bundle.shapes.any { it.directionId == trip.directionId && it.coordinates().isNotEmpty() }
        }

    /** As the backend answers for [tripId], or for the line itself when that's null.
     *  null when the line doesn't run that trip, as far as this copy knows. */
    fun bundleFor(tripId: String?): RouteBundle? {
        val trip = if (tripId != null) {
            bundle.trips.firstOrNull { it.tripId == tripId }
        } else {
            bundle.trips.firstOrNull { it.directionId == 0 } ?: bundle.trips.firstOrNull()
        }
        val stops = directionStops[trip?.directionId] ?: return null
        return bundle.copy(activeTrip = trip, stops = stops)
    }
}

/**
 * One direction's line: a [polyline], or [points] from a backend that doesn't
 * encode yet. Both are empty when the client requested includeShapes: false (it
 * already has this shape cached).
 */
@Serializable
data class TripShape(
    val tripId: String,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val shapeId: String,
    val points: List<PlainShapePoint>,
    @Serializable(with = PolylineSerializer::class) val polyline: List<Coordinate>? = null,
) {
    /** In drawing order; empty when they were skipped. */
    fun coordinates(): List<Coordinate> = polyline ?: points.sortedBy { it.shapePtSequence }.map { it.coordinate }
}

@Serializable
data class PlainRoute(
    @SerialName("_id") val id: String,
    @Serializable(with = ConvexInt::class) val routeId: Int,
    @Serializable(with = ConvexInt::class) val agencyId: Int,
    val routeShortName: String,
    val routeLongName: String,
    @Serializable(with = ConvexInt::class) val routeType: Int,
    val routeColor: String? = null,
    val routeDesc: String? = null,
)

@Serializable
data class PlainTrip(
    @SerialName("_id") val id: String,
    @Serializable(with = ConvexInt::class) val routeId: Int,
    val tripId: String,
    val tripHeadsign: String,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val shapeId: String,
)

@Serializable
data class PlainShapePoint(
    @SerialName("_id") val id: String,
    val shapeId: String,
    @Contextual val shapePtLat: Double,
    @Contextual val shapePtLon: Double,
    @Serializable(with = ConvexInt::class) val shapePtSequence: Int,
    @Contextual val shapeDistTraveled: Double? = null,
) {
    val coordinate: Coordinate get() = Coordinate(shapePtLat, shapePtLon)
}

@Serializable
data class PlainStopWithTime(
    @SerialName("_id") val id: String,
    @Serializable(with = ConvexInt::class) val stopId: Int,
    val stopName: String,
    @Contextual val stopLat: Double,
    @Contextual val stopLon: Double,
    val arrivalTime: String? = null,
    @Serializable(with = ConvexInt::class) val sequence: Int,
) {
    val coordinate: Coordinate get() = Coordinate(stopLat, stopLon)
}

/** The stop on its own, as a station screen opens it. */
fun PlainStopWithTime.toStop() = PlainStop(
    id = id,
    stopId = stopId,
    stopName = stopName,
    stopLat = stopLat,
    stopLon = stopLon,
)
