package com.mihaicrisan.busucluj.devtools

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mapbox.maps.CameraState
import com.mapbox.maps.extension.compose.MapState
import com.mapbox.maps.extension.compose.ornaments.scalebar.MapScaleBarScope
import com.mihaicrisan.busucluj.data.StateOverride
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Release builds carry no developer tools: no overrides, no Settings section, no gallery, no map scale. */
object DebugOverrides {
    val state: StateFlow<StateOverride> = MutableStateFlow(StateOverride())

    @Suppress("UNUSED_PARAMETER")
    fun install(context: Context) = Unit
}

@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
internal fun LazyListScope.developerSection(onOpenGallery: () -> Unit, onClose: () -> Unit) = Unit

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun StateGalleryPage(onBack: () -> Unit) = Unit

/** The shipping engine, untuned. */
@Composable
internal fun rememberClusterEngine(): VehicleClusterEngine = remember { VehicleClusterEngine() }

@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
@Composable
internal fun MapScaleBarScope.MapScaleOverlay(
    mapState: MapState,
    camera: () -> CameraState?,
    engine: VehicleClusterEngine,
    widthDp: Double,
) = Unit
