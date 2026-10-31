package com.mihaicrisan.busucluj.map

import com.mapbox.geojson.Point
import com.mapbox.maps.MapboxMap
import com.mapbox.maps.ScreenCoordinate
import com.mihaicrisan.busucluj.map.cluster.Projection
import com.mihaicrisan.busucluj.map.cluster.ScreenPoint
import com.mihaicrisan.busucluj.map.cluster.ScreenRect

internal fun MapboxMap.clusterProjection(width: Int, height: Int, density: Float): Projection? {
    val camera = cameraState
    // Below zoom 6 the globe is curved; the planar calibration only applies after it flattens.
    if (camera.zoom < 6.0) return Projection { lat, lon ->
        val pixel = pixelForCoordinate(Point.fromLngLat(lon, lat))
        if (pixel.x == -1.0 && pixel.y == -1.0) null else ScreenPoint(pixel.x / density, pixel.y / density)
    }
    val center = pixelForCoordinate(camera.center)
    val left = (center.x - width * 0.2).coerceIn(width * 0.05, width * 0.55)
    val right = left + width * 0.4
    val top = center.y.coerceIn(height * 0.05, height * 0.93)
    val bottom = minOf(top + height * 0.2, height * 0.98)
    val samples = coordinatesInfoForPixels(
        listOf(
            ScreenCoordinate(left, top), ScreenCoordinate(right, top),
            ScreenCoordinate(right, bottom), ScreenCoordinate(left, bottom),
        ),
    )
    if (samples.any { !it.isOnSurface }) return null
    return MercatorScreenProjection.fromGroundCorners(
        samples.map { it.coordinate.toCoordinate() },
        ScreenRect(left / density, top / density, right / density, bottom / density),
    )
}
