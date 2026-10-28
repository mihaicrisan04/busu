package com.mihaicrisan.busucluj.devtools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mapbox.maps.CameraState
import com.mapbox.maps.extension.compose.MapState
import com.mapbox.maps.extension.compose.ornaments.scalebar.MapScaleBarScope
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.map.cluster.VehicleClusterEngine
import com.mihaicrisan.busucluj.map.metersPerDp
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.merge

/** The engine the map runs, with the solo cut-off tuned in Settings → Developer. */
@Composable
internal fun rememberClusterEngine(): VehicleClusterEngine {
    val tuning by DebugOverrides.mapTuning.collectAsStateWithLifecycle()
    return remember(tuning.soloCutoff) { VehicleClusterEngine(soloBelowMetersPerUnit = tuning.soloCutoff) }
}

/** Under the settings button: Mapbox's scale bar over metres per dp and whether buses cluster. */
private val OverlayTop = DS.Space.l + 44.dp + DS.Space.s
private val ReadoutTop = OverlayTop + 24.dp

/**
 * Mapbox's scale bar over a readout of the zoom the cluster engine sees: metres
 * per dp, metres across the screen, and whether buses cluster.
 */
@Composable
internal fun MapScaleBarScope.MapScaleOverlay(
    mapState: MapState,
    camera: () -> CameraState?,
    engine: VehicleClusterEngine,
    widthDp: Double,
) {
    val tuning by DebugOverrides.mapTuning.collectAsStateWithLifecycle()
    if (!tuning.showsMapScale) return

    var metersPerDp by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(mapState) {
        merge(mapState.cameraChangedEvents, mapState.mapIdleEvents).collect { metersPerDp = camera()?.metersPerDp() }
    }

    ScaleBar(
        modifier = Modifier.statusBarsPadding(),
        contentPadding = PaddingValues(start = DS.Space.l, top = OverlayTop),
        alignment = Alignment.TopStart,
        ratio = 0.35f,
    )
    val current = metersPerDp ?: return
    val across = (current * widthDp / 10).roundToInt() * 10
    val mode = if (engine.isSolo(current)) "solo" else "clusters"
    Text(
        text = String.format(Locale.getDefault(), "%.2f m/dp · %d m wide · %s", current, across, mode),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .statusBarsPadding()
            .padding(start = DS.Space.l, top = ReadoutTop)
            .background(Busu.colors.cardInterior, CircleShape)
            .border(1.dp, Busu.colors.cardBorder, CircleShape)
            .padding(horizontal = DS.Space.m, vertical = DS.Space.xs),
    )
}
