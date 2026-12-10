package com.mihaicrisan.busucluj.map

import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.model.Coordinate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.tan

/**
 * Centre plus degree spans — the shape iOS's `MKCoordinateRegion` has. The map
 * library never leaks into it: a Mapbox camera is *derived* from a region, and a
 * region is read back out of the camera, but state is always kept in this form.
 */
data class MapRegion(
    val center: Coordinate,
    val latitudeSpan: Double,
    val longitudeSpan: Double,
)

val CityRegion = MapRegion(City.center, latitudeSpan = 0.05, longitudeSpan = 0.05)

/**
 * Inside the city's rough box ([City.latitudes], [City.longitudes]): gates the
 * once-per-launch auto-centre so a user (or a reviewer) outside the city never
 * gets dropped on an empty map.
 */
fun isInCity(coordinate: Coordinate): Boolean =
    coordinate.latitude in City.latitudes && coordinate.longitude in City.longitudes

fun Coordinate.toPoint(): Point = Point.fromLngLat(longitude, latitude)

fun Point.toCoordinate() = Coordinate(latitude(), longitude())

fun lerp(from: Coordinate, to: Coordinate, fraction: Float): Coordinate {
    val t = fraction.toDouble()
    return Coordinate(
        latitude = from.latitude + (to.latitude - from.latitude) * t,
        longitude = from.longitude + (to.longitude - from.longitude) * t,
    )
}

/** Index of the polyline vertex closest to [target] — where the route splits into
 *  travelled and upcoming. Squared degrees are fine at city scale. */
fun nearestIndex(coordinates: List<Coordinate>, target: Coordinate): Int? =
    coordinates.indices.minByOrNull { coordinates[it].squaredDegreesTo(target) }

/** Squared distance in degrees: enough to order points by nearness across a city. */
fun Coordinate.squaredDegreesTo(other: Coordinate): Double {
    val lat = latitude - other.latitude
    val lon = longitude - other.longitude
    return lat * lat + lon * lon
}

/**
 * The region a set of coordinates fits into, with iOS's 1.3x breathing room.
 * [sheetCoverage] is the fraction of the viewport a bottom sheet hides: the span
 * widens and the centre shifts south so the whole set sits in the strip above it.
 * [heightPerWidth] is the viewport's shape, 0 when unknown ([visibleLatitudeSpan]).
 */
fun fitRegion(coordinates: List<Coordinate>, sheetCoverage: Double = 0.0, heightPerWidth: Double = 0.0): MapRegion? {
    if (coordinates.isEmpty()) return null
    val minLat = coordinates.minOf { it.latitude }
    val maxLat = coordinates.maxOf { it.latitude }
    val minLon = coordinates.minOf { it.longitude }
    val maxLon = coordinates.maxOf { it.longitude }
    val longitudeSpan = (maxLon - minLon) * 1.3 + 0.005
    val latitudeSpan = maxOf(
        ((maxLat - minLat) * 1.3 + 0.005) / (1 - sheetCoverage),
        visibleLatitudeSpan(longitudeSpan, (minLat + maxLat) / 2, heightPerWidth),
    )
    return MapRegion(
        center = Coordinate((minLat + maxLat) / 2 - latitudeSpan * sheetCoverage / 2, (minLon + maxLon) / 2),
        latitudeSpan = latitudeSpan,
        longitudeSpan = longitudeSpan,
    )
}

/** [span] degrees each way around [target], which sits mid-way up the strip
 *  above a sheet hiding [sheetCoverage] of the viewport. */
fun centeredRegion(target: Coordinate, span: Double, sheetCoverage: Double, heightPerWidth: Double): MapRegion {
    val latitudeSpan = maxOf(span, visibleLatitudeSpan(span, target.latitude, heightPerWidth))
    return MapRegion(
        center = Coordinate(target.latitude - latitudeSpan * sheetCoverage / 2, target.longitude),
        latitudeSpan = latitudeSpan,
        longitudeSpan = span,
    )
}

/**
 * The latitude a viewport [heightPerWidth] times as tall as it is wide shows
 * when [longitudeSpan] fills its width. The camera fits both of a region's
 * spans, so on a portrait phone the width decides and the map shows more
 * latitude than asked for: a centre shifted by the asked span lands too low.
 */
fun visibleLatitudeSpan(longitudeSpan: Double, latitude: Double, heightPerWidth: Double): Double =
    longitudeSpan * cos(Math.toRadians(latitude)) * heightPerWidth

fun regionBetween(northWest: Coordinate, southEast: Coordinate) = MapRegion(
    center = Coordinate(
        (northWest.latitude + southEast.latitude) / 2,
        (northWest.longitude + southEast.longitude) / 2,
    ),
    latitudeSpan = abs(northWest.latitude - southEast.latitude),
    longitudeSpan = abs(southEast.longitude - northWest.longitude),
)

private const val TILE_SIZE = 512.0
private const val FALLBACK_ZOOM = 13.0
private const val MIN_ZOOM = 2.0
private const val MAX_ZOOM = 19.0

/** Camera that fits both spans inside a [widthPx] x [heightPx] viewport. */
fun MapRegion.cameraOptions(widthPx: Double, heightPx: Double): CameraOptions =
    CameraOptions.Builder()
        .center(center.toPoint())
        .zoom(zoomFor(widthPx, heightPx))
        .bearing(0.0)
        .pitch(0.0)
        .build()

private fun MapRegion.zoomFor(widthPx: Double, heightPx: Double): Double {
    val horizontal = if (longitudeSpan > 0 && widthPx > 0) {
        log2(widthPx * 360.0 / (TILE_SIZE * longitudeSpan))
    } else {
        FALLBACK_ZOOM
    }
    val verticalFraction = abs(
        mercatorY(center.latitude + latitudeSpan / 2) - mercatorY(center.latitude - latitudeSpan / 2),
    )
    val vertical = if (verticalFraction > 0 && heightPx > 0) {
        log2(heightPx / (TILE_SIZE * verticalFraction))
    } else {
        FALLBACK_ZOOM
    }
    return min(horizontal, vertical).coerceIn(MIN_ZOOM, MAX_ZOOM)
}

private const val MAX_MERCATOR_LAT = 85.05112878

/** Web Mercator y as a 0..1 fraction of the world, north to south. */
fun mercatorY(latitude: Double): Double {
    val radians = Math.toRadians(latitude.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT))
    return 0.5 - ln(tan(PI / 4 + radians / 2)) / (2 * PI)
}
