package com.mihaicrisan.busucluj.feature.map

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.schedules.transitMode
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.MapStatusSlot
import com.mihaicrisan.busucluj.map.CompassOrnamentClearance
import com.mihaicrisan.busucluj.map.CompassOrnamentSize
import com.mihaicrisan.busucluj.map.LocationTracking
import com.mihaicrisan.busucluj.map.MapIcons
import com.mihaicrisan.busucluj.map.MapboxTransitMap
import com.mihaicrisan.busucluj.map.VehiclePinStyle
import com.mihaicrisan.busucluj.map.next

private val LocationPermissions = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

/**
 * The map tab: a full-bleed live map with the location and settings controls
 * floating on top. Tapping a bus or a stop raises a sheet — which sheet, and how,
 * is the host's business; this screen only reports what was tapped.
 */
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    modifier: Modifier = Modifier,
    isCovered: Boolean = false,
    /** The navigation bar's height when shown: the map runs under it, its ornaments stay above. */
    ornamentsBottomInset: Dp = 0.dp,
    onShowStationSheet: (PlainStop) -> Unit = {},
    /** The station whose sheet is open: highlighted, and never inside a group. */
    openStationId: Int? = null,
    onOpenSettings: () -> Unit = {},
    onLocationDenied: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val region by viewModel.region.collectAsStateWithLifecycle()
    val shouldCenter by viewModel.shouldCenter.collectAsStateWithLifecycle()
    val detailedMarkers by rememberUserSettings().detailedBusMarkers.collectAsStateWithLifecycle(false)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    var tracking by remember { mutableStateOf(LocationTracking.NONE) }
    var granted by remember { mutableStateOf(context.hasLocationPermission()) }
    // onboarding owns the first ask; here the dialog appears only on button tap,
    // and a refusal routes to the settings alert — same as iOS
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
        if (granted) tracking = tracking.next() else onLocationDenied()
    }

    val selectionColor = state.selection?.let { Busu.colors.forLine(transitMode(it.routeType), it.shortName) }

    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewModel.mapHeightChanged(with(density) { it.height.toDp().value }) },
    ) {
        MapboxTransitMap(
            vehicles = vehicles,
            selectedVehicleId = state.selection?.tappedVehicleId,
            routeShapes = state.routeShapes,
            routeStops = state.routeStops,
            selectionColor = selectionColor,
            activeDirectionTripIds = state.activeDirectionTripIds,
            stations = stations,
            selectedStopId = state.focusedStopId ?: openStationId,
            region = region,
            shouldCenter = shouldCenter,
            tracking = tracking,
            ornamentsBottomInset = ornamentsBottomInset,
            vehiclePinStyle = if (detailedMarkers) VehiclePinStyle.DETAILED else VehiclePinStyle.MINIMAL,
            onCenterHandled = viewModel::onCenterHandled,
            onVehicleTap = viewModel::selectVehicle,
            onStationTap = onShowStationSheet,
            onRegionChange = viewModel::onRegionChange,
            onUserFix = viewModel::autoCenterOnUser,
        )

        MapControl(
            icon = MapIcons.Settings,
            label = stringResource(R.string.map_open_settings),
            tint = MaterialTheme.colorScheme.onSurface,
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(DS.Space.l),
        )

        // between the settings button and the compass column
        MapStatusSlot(
            state = LocalLiveStatus.current,
            isMapVisible = !isCovered && lifecycle.isAtLeast(Lifecycle.State.RESUMED),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = DS.Space.l + MapControlSize + DS.Space.s, vertical = DS.Space.l + 6.dp),
        )

        // top-right, centred under Mapbox's own compass ornament — the same
        // stacking iOS uses for its compass + location pair
        MapControl(
            icon = if (tracking == LocationTracking.FOLLOW_WITH_BEARING) MapIcons.Heading else MapIcons.Locate,
            label = stringResource(R.string.map_locate_me),
            tint = if (tracking == LocationTracking.NONE) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.primary
            },
            onClick = { if (granted) tracking = tracking.next() else request.launch(LocationPermissions) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(
                    end = DS.Space.l + (CompassOrnamentSize - MapControlSize) / 2,
                    top = CompassOrnamentClearance,
                ),
        )
    }
}

/** Flat circular control: the card surface on a hairline border, no glow. */
@Composable
private fun MapControl(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(MapControlSize)
            .background(Busu.colors.cardInterior, CircleShape)
            .border(1.dp, Busu.colors.cardBorder, CircleShape),
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

private fun android.content.Context.hasLocationPermission() =
    LocationPermissions.any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

private val MapControlSize = 44.dp
