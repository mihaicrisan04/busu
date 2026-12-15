package com.mihaicrisan.busucluj.feature.whatsnew

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapSnapshotOptions
import com.mapbox.maps.Size
import com.mapbox.maps.SnapshotOverlayOptions
import com.mapbox.maps.SnapshotStyleListener
import com.mapbox.maps.Snapshotter
import com.mapbox.maps.Style
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.FIRST_LABEL_LAYER
import com.mihaicrisan.busucluj.map.addRouteLine
import com.mihaicrisan.busucluj.map.addTrafficLayer
import com.mihaicrisan.busucluj.map.hidePointsOfInterest
import com.mihaicrisan.busucluj.map.toPoint
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * A still of the map around a coordinate, in the live map's style, drawn once
 * per theme and size and kept for the process: no live map inside the sheet.
 * Null offline. It can carry the live traffic or an open line, drawn as the live
 * map draws them. The snapshotter's own logo and attribution would cover the
 * markers, so the graphic draws its own credit. Twin of iOS `WhatsNewMapSnapshot`.
 */
internal object WhatsNewMapSnapshot {
    data class Key(
        val center: Coordinate,
        val size: DpSize,
        val covered: Dp,
        val density: Float,
        val dark: Boolean,
        val layers: MapStillLayers = MapStillLayers(),
    )

    private val cache = mutableMapOf<Key, ImageBitmap>()

    fun cached(key: Key): ImageBitmap? = cache[key]

    /** The map [Key.size] big at street zoom, with [Key.center] in the middle of what the [Key.covered] strip along its bottom leaves. */
    suspend fun shot(context: Context, key: Key): ImageBitmap? {
        cache[key]?.let { return it }
        val image = render(context, key)?.asImageBitmap() ?: return null
        cache[key] = image
        return image
    }

    private suspend fun render(context: Context, key: Key): Bitmap? = suspendCancellableCoroutine { continuation ->
        val options = MapSnapshotOptions.Builder()
            // in pixels: the snapshotter draws the style pixelRatio times larger inside them
            .size(Size(key.size.width.value * key.density, key.size.height.value * key.density))
            .pixelRatio(key.density)
            .build()
        val snapshotter = Snapshotter(context, options, SnapshotOverlayOptions(showLogo = false, showAttributes = false))
        snapshotter.setStyleListener(object : SnapshotStyleListener {
            override fun onDidFinishLoadingStyle(style: Style) {
                style.hidePointsOfInterest()
                if (key.layers.traffic) style.addTrafficLayer(FIRST_LABEL_LAYER)
                key.layers.route?.let { style.addRouteLine(it.coordinates, it.splitIndex, it.color, key.density, FIRST_LABEL_LAYER) }
            }
        })
        snapshotter.setStyleUri(if (key.dark) Style.DARK else Style.LIGHT)
        snapshotter.setCamera(
            CameraOptions.Builder()
                .center(key.center.toPoint())
                .padding(EdgeInsets(0.0, 0.0, key.covered.value.toDouble(), 0.0))
                .zoom(STREET_ZOOM)
                .build(),
        )
        var destroyed = false
        fun destroy() {
            if (destroyed) return
            destroyed = true
            snapshotter.destroy()
        }
        snapshotter.start(null) { bitmap, _ ->
            destroy()
            if (continuation.isActive) continuation.resume(bitmap)
        }
        continuation.invokeOnCancellation { destroy() }
    }

    /**
     * Where [point] lands on a still [size] big around [center], from its top left: [center] sits in the middle of
     * what the [covered] strip along its bottom leaves, as [shot] draws it. Where the markers and labels over it go.
     */
    fun position(center: Coordinate, point: Coordinate, size: DpSize, covered: Dp): DpOffset {
        val world = worldWidth()
        return middle(size, covered) + DpOffset(
            ((point.longitude - center.longitude) / 360 * world).dp,
            ((mercatorY(center.latitude) - mercatorY(point.latitude)) * world).dp,
        )
    }

    /** The centre that puts [placing] [at] on such a still: [position]'s inverse. */
    fun center(placing: Coordinate, at: DpOffset, size: DpSize, covered: Dp): Coordinate {
        val world = worldWidth()
        val fromMiddle = at - middle(size, covered)
        val y = mercatorY(placing.latitude) + fromMiddle.y.value / world
        return Coordinate(
            latitude = Math.toDegrees(2 * atan(exp(y * 2 * PI)) - PI / 2),
            longitude = placing.longitude - fromMiddle.x.value / world * 360,
        )
    }

    private fun middle(size: DpSize, covered: Dp) = DpOffset(size.width / 2, (size.height - covered) / 2)

    private fun worldWidth() = WORLD_TILE * 2.0.pow(STREET_ZOOM)

    private fun mercatorY(latitude: Double) = ln(tan(PI / 4 + Math.toRadians(latitude) / 2)) / (2 * PI)

    private const val STREET_ZOOM = 15.0

    /** Mapbox's tile, in dp: the whole world is this wide at zoom 0. */
    private const val WORLD_TILE = 512.0
}

/** What a still draws over the plain map: the live traffic, and an open line split at its bus. */
internal data class MapStillLayers(val traffic: Boolean = false, val route: StillRoute? = null)

internal data class StillRoute(val coordinates: List<Coordinate>, val splitIndex: Int, val color: Color)
