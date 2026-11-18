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
 * One direction's polyline. `points` is empty when the client requested
 * includeShapes: false (it already has this shape cached).
 */
@Serializable
data class TripShape(
    val tripId: String,
    @Serializable(with = ConvexInt::class) val directionId: Int,
    val shapeId: String,
    val points: List<PlainShapePoint>,
)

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
    @Serializable(with = ConvexInt::class) val blockId: Int? = null,
    val shapeId: String,
    @Serializable(with = ConvexInt::class) val wheelchairAccessible: Int? = null,
    @Serializable(with = ConvexInt::class) val bikesAllowed: Int? = null,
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
    val stopDesc: String? = null,
    @Contextual val stopLat: Double,
    @Contextual val stopLon: Double,
    @Serializable(with = ConvexInt::class) val locationType: Int? = null,
    val stopCode: String? = null,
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
    stopDesc = stopDesc,
    stopLat = stopLat,
    stopLon = stopLon,
    locationType = locationType,
    stopCode = stopCode,
)

/**
 * Index of the stop nearest a coordinate (squared lat/lon distance — fine at
 * city scale). Used to anchor a live bus on its timeline.
 */
fun List<PlainStopWithTime>.nearestIndex(to: Coordinate): Int? =
    indices.minByOrNull {
        val dLat = this[it].stopLat - to.latitude
        val dLon = this[it].stopLon - to.longitude
        dLat * dLat + dLon * dLon
    }
