package com.mihaicrisan.busucluj.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.mihaicrisan.busucluj.data.model.Coordinate

@Entity(tableName = "routes")
data class LocalRoute(
    @PrimaryKey val routeId: Int,
    val agencyId: Int,
    val shortName: String,
    val longName: String,
    val routeType: Int,
    val routeColor: String? = null,
    val routeDesc: String? = null,
    val lastSyncedAt: Long,
)

@Entity(tableName = "shapes", primaryKeys = ["shapeId", "sequence"])
data class LocalShape(
    val shapeId: String,
    val sequence: Int,
    val latitude: Double,
    val longitude: Double,
    val distTraveled: Double? = null,
) {
    val coordinate: Coordinate get() = Coordinate(latitude, longitude)
}

@Entity(tableName = "shape_cache_metadata")
data class ShapeCacheMetadata(
    @PrimaryKey val shapeId: String,
    val downloadedAt: Long,
    val pointCount: Int,
)

/**
 * Cached timetable row for one (line, service day), shown while the current
 * timetable loads and when it can't. Every fetch replaces all rows for a line.
 */
@Entity(tableName = "schedules", primaryKeys = ["routeShortName", "serviceDay"])
data class LocalSchedule(
    val routeShortName: String,
    val serviceDay: String,
    val routeLongName: String,
    val serviceName: String,
    val serviceStart: String,
    val inStopName: String,
    val outStopName: String,
    val inDepartures: List<String>,
    val outDepartures: List<String>,
    val cachedAt: Long,
)

@Entity(tableName = "favorite_routes")
data class FavoriteRoute(
    @PrimaryKey val routeId: Int,
    val shortName: String,
    val routeColor: String? = null,
    val routeType: Int,
    val shapeId: String? = null,
    val addedAt: Long,
)

fun LocalRoute.toFavorite(shapeId: String? = null) = FavoriteRoute(
    routeId = routeId,
    shortName = shortName,
    routeColor = routeColor,
    routeType = routeType,
    shapeId = shapeId,
    addedAt = System.currentTimeMillis(),
)
