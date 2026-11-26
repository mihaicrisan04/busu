package com.mihaicrisan.busucluj.map.cluster

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.tan

/**
 * The merge step the bus and station layers share: walk the points in a fixed
 * order, and each one not yet taken seeds a group that absorbs every later point
 * within [radius] screen units. Seeds end up more than a radius apart, so groups
 * never pile on top of each other. Twin of iOS `ScreenClustering`.
 */
object ScreenClustering {
    fun <T> groups(points: List<Pair<T, ScreenPoint>>, radius: Double): List<List<T>> {
        val radiusSq = radius * radius
        val taken = BooleanArray(points.size)
        val groups = mutableListOf<List<T>>()
        for (i in points.indices) {
            if (taken[i]) continue
            taken[i] = true
            val seed = points[i].second
            val members = mutableListOf(points[i].first)
            for (j in i + 1 until points.size) {
                if (taken[j]) continue
                val dx = points[j].second.x - seed.x
                val dy = points[j].second.y - seed.y
                if (dx * dx + dy * dy <= radiusSq) {
                    taken[j] = true
                    members += points[j].first
                }
            }
            groups += members
        }
        return groups
    }

    /** Averaged in projected (Web Mercator) space, so the marker sits visually centred. */
    fun centroid(items: List<ClusterItem>): Pair<Double, Double> {
        var x = 0.0
        var y = 0.0
        for (item in items) {
            x += mercatorX(item.lon)
            y += mercatorY(item.lat)
        }
        val count = items.size
        return latFromMercator(y / count) to lonFromMercator(x / count)
    }
}

private const val MAX_MERCATOR_LAT = 85.05112878

private fun mercatorX(lon: Double) = (lon + 180.0) / 360.0

private fun mercatorY(lat: Double): Double {
    val radians = Math.toRadians(lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT))
    return 0.5 - ln(tan(PI / 4 + radians / 2)) / (2 * PI)
}

private fun lonFromMercator(x: Double) = x * 360.0 - 180.0

private fun latFromMercator(y: Double) =
    Math.toDegrees(2 * atan(exp((0.5 - y) * 2 * PI)) - PI / 2)
