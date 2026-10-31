package com.mihaicrisan.busucluj.map

import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.cluster.Projection
import com.mihaicrisan.busucluj.map.cluster.ScreenPoint
import com.mihaicrisan.busucluj.map.cluster.ScreenRect
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** An unclipped projection calibrated from four screen-to-ground samples, clockwise from top-left. */
internal class MercatorScreenProjection private constructor(
    private val origin: Coordinate,
    private val originY: Double,
    private val extent: Double,
    private val screen: ScreenRect,
    private val transform: DoubleArray,
) : Projection {
    override fun toScreen(lat: Double, lon: Double): ScreenPoint? {
        val x = longitudeDelta(lon, origin.longitude) / extent
        val y = (mercatorY(lat) - originY) / extent
        val w = transform[6] * x + transform[7] * y + 1.0
        if (w <= 0.0 || !w.isFinite()) return null
        val u = (transform[0] * x + transform[1] * y) / w
        val v = (transform[3] * x + transform[4] * y) / w
        return ScreenPoint(screen.left + u * screen.width, screen.top + v * screen.height)
    }

    companion object {
        fun fromGroundCorners(corners: List<Coordinate>, screen: ScreenRect): MercatorScreenProjection? {
            if (corners.size != 4) return null
            if (screen.width <= 0.0 || screen.height <= 0.0) return null
            if (corners.any { !it.latitude.isFinite() || !it.longitude.isFinite() }) return null
            val origin = corners.first()
            val originY = mercatorY(origin.latitude)
            val points = corners.map { ScreenPoint(longitudeDelta(it.longitude, origin.longitude), mercatorY(it.latitude) - originY) }
            val extent = points.maxOf { max(abs(it.x), abs(it.y)) }
            if (extent <= 0.0 || !extent.isFinite()) return null
            val p = points.map { ScreenPoint(it.x / extent, it.y / extent) }
            val transform = inverseQuad(p) ?: return null
            return MercatorScreenProjection(origin, originY, extent, screen, transform)
        }
    }
}

private fun longitudeDelta(longitude: Double, origin: Double): Double {
    val turns = (longitude - origin) / 360.0
    return turns - floor(turns + 0.5)
}

/** Inverse of the unit-square-to-quadrilateral homography; the first corner is the origin. */
private fun inverseQuad(p: List<ScreenPoint>): DoubleArray? {
    val x1 = p[1].x
    val y1 = p[1].y
    val x2 = p[2].x
    val y2 = p[2].y
    val x3 = p[3].x
    val y3 = p[3].y
    val dx1 = x1 - x2
    val dx2 = x3 - x2
    val dx3 = -x1 + x2 - x3
    val dy1 = y1 - y2
    val dy2 = y3 - y2
    val dy3 = -y1 + y2 - y3
    val determinant = dx1 * dy2 - dx2 * dy1
    if (abs(determinant) < 1e-12) return null
    val g = (dx3 * dy2 - dx2 * dy3) / determinant
    val h = (dx1 * dy3 - dx3 * dy1) / determinant
    val a = x1 * (1.0 + g)
    val b = x3 * (1.0 + h)
    val d = y1 * (1.0 + g)
    val e = y3 * (1.0 + h)
    val inverseScale = a * e - b * d
    if (abs(inverseScale) < 1e-12) return null
    val inverse = doubleArrayOf(
        e / inverseScale, -b / inverseScale, 0.0,
        -d / inverseScale, a / inverseScale, 0.0,
        (d * h - e * g) / inverseScale, (b * g - a * h) / inverseScale, 1.0,
    )
    return inverse.takeIf { values -> values.all { it.isFinite() } }
}
