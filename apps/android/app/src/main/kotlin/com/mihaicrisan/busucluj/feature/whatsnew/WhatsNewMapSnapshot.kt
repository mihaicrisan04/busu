package com.mihaicrisan.busucluj.feature.whatsnew

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapSnapshotOptions
import com.mapbox.maps.Size
import com.mapbox.maps.SnapshotOverlayOptions
import com.mapbox.maps.SnapshotStyleListener
import com.mapbox.maps.Snapshotter
import com.mapbox.maps.Style
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.map.hidePointsOfInterest
import com.mihaicrisan.busucluj.map.toPoint
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * A still of the map around a coordinate, in the live map's style, drawn once
 * per theme and size and kept for the process: no live map inside the sheet.
 * Null offline. The snapshotter's own logo and attribution would cover the
 * markers, so the graphic draws its own credit. Twin of iOS `WhatsNewMapSnapshot`.
 */
internal object WhatsNewMapSnapshot {
    private data class Key(val center: Coordinate, val size: DpSize, val covered: Dp, val density: Float, val dark: Boolean)

    private val cache = mutableMapOf<Key, ImageBitmap>()

    fun cached(center: Coordinate, size: DpSize, covered: Dp, density: Float, dark: Boolean): ImageBitmap? =
        cache[Key(center, size, covered, density, dark)]

    /** The map [size] big at street zoom, with [center] in the middle of what the [covered] strip along its bottom leaves. */
    suspend fun shot(context: Context, center: Coordinate, size: DpSize, covered: Dp, density: Float, dark: Boolean): ImageBitmap? {
        val key = Key(center, size, covered, density, dark)
        cache[key]?.let { return it }
        val image = render(context, key)?.asImageBitmap() ?: return null
        cache[key] = image
        return image
    }

    private suspend fun render(context: Context, key: Key): Bitmap? = suspendCancellableCoroutine { continuation ->
        val options = MapSnapshotOptions.Builder()
            .size(Size(key.size.width.value, key.size.height.value))
            .pixelRatio(key.density)
            .build()
        val snapshotter = Snapshotter(context, options, SnapshotOverlayOptions(showLogo = false, showAttributes = false))
        snapshotter.setStyleListener(object : SnapshotStyleListener {
            override fun onDidFinishLoadingStyle(style: Style) = style.hidePointsOfInterest()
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

    private const val STREET_ZOOM = 15.0
}
