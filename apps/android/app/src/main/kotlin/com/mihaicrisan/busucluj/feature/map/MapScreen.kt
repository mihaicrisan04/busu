package com.mihaicrisan.busucluj.feature.map

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.toStop
import com.mihaicrisan.busucluj.data.prefs.MapType
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.data.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.MapStatusSlot
import com.mihaicrisan.busucluj.location.LocationPermissions
import com.mihaicrisan.busucluj.location.hasLocationPermission
import com.mihaicrisan.busucluj.map.LocationTracking
import com.mihaicrisan.busucluj.map.CompassOrnamentSize
import com.mihaicrisan.busucluj.map.MapIcons
import com.mihaicrisan.busucluj.map.MapboxTransitMap
import com.mihaicrisan.busucluj.map.VehiclePinStyle
import com.mihaicrisan.busucluj.map.next
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.launch

/**
 * The map tab: a full-bleed live map with the location and settings controls
 * floating on top. Tapping a bus or a stop tops the view model's path; the host
 * draws the sheet for it.
 */
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    modifier: Modifier = Modifier,
    isCovered: Boolean = false,
    /** Covered by a full screen that leaves none of the map in sight. */
    isHidden: Boolean = false,
    /** The navigation bar's height when shown: the map runs under it, its ornaments stay above. */
    ornamentsBottomInset: Dp = 0.dp,
    onOpenSettings: () -> Unit = {},
    onLocationDenied: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val routeStopMinutes by viewModel.routeStopMinutes.collectAsStateWithLifecycle()
    val region by viewModel.region.collectAsStateWithLifecycle()
    val shouldCenter by viewModel.shouldCenter.collectAsStateWithLifecycle()
    val settings = rememberUserSettings()
    val detailedMarkers by settings.detailedBusMarkers.collectAsState()
    val mapType by settings.mapType.collectAsStateWithLifecycle(MapType.SIMPLE)
    var showsMapType by rememberSaveable { mutableStateOf(false) }
    var capsuleHeight by remember { mutableStateOf(0.dp) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    var tracking by remember { mutableStateOf(LocationTracking.NONE) }
    var granted by remember { mutableStateOf(context.hasLocationPermission()) }
    // onboarding owns the first ask; here the dialog appears only on button tap,
    // and a refusal routes to the settings alert — same as iOS
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.any { it }
        if (granted) tracking = tracking.next() else onLocationDenied()
    }

    // allowed meanwhile in onboarding or the system settings
    LifecycleResumeEffect(Unit) {
        granted = context.hasLocationPermission()
        onPauseOrDispose {}
    }

    val selectionColor = state.selection?.let { Busu.colors.forLine(transitMode(it.routeType), it.shortName) }

    val density = LocalDensity.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { with(density) { viewModel.mapSizeChanged(it.width.toDp().value, it.height.toDp().value) } },
    ) {
        MapboxTransitMap(
            vehicles = vehicles,
            selectedVehicleId = state.selection?.tappedVehicleId,
            routeShapes = state.shownShapes,
            routeStops = state.shownStops,
            routeStopMinutes = routeStopMinutes,
            selectionColor = selectionColor,
            activeDirectionTripIds = state.activeDirectionTripIds,
            stations = stations,
            selectedStopId = state.selectedStopId,
            stationRoutes = state.shownStationRoutes,
            region = region,
            shouldCenter = shouldCenter,
            tracking = tracking,
            locationAllowed = granted,
            isCovered = isHidden,
            ornamentsBottomInset = ornamentsBottomInset,
            vehiclePinStyle = if (detailedMarkers) VehiclePinStyle.DETAILED else VehiclePinStyle.MINIMAL,
            showsTraffic = mapType == MapType.TRAFFIC,
            compassPadding = PaddingValues(
                top = DS.Space.l + capsuleHeight + DS.Space.s,
                end = DS.Space.l + (MapControlSize - CompassOrnamentSize) / 2,
            ),
            onCenterHandled = viewModel::onCenterHandled,
            onVehicleTap = viewModel::selectVehicle,
            onStationTap = viewModel::selectStation,
            onRouteStopOpen = { viewModel.pushStation(it.toStop(), AnalyticsEvent.StopViewOrigin.MapLineStop) },
            onRegionChange = viewModel::onRegionChange,
            onUserFix = viewModel::autoCenterOnUser,
        )

        MapControlCapsule(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(DS.Space.l)) {
            MapControlButton(
                icon = MapIcons.Settings,
                label = stringResource(R.string.map_open_settings),
                tint = MaterialTheme.colorScheme.onSurface,
                onClick = onOpenSettings,
            )
        }

        // between the settings button and the control capsule
        MapStatusSlot(
            state = LocalLiveStatus.current,
            isMapVisible = !isCovered && lifecycle.isAtLeast(Lifecycle.State.RESUMED),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = DS.Space.l + MapControlSize + DS.Space.s, vertical = DS.Space.l + 6.dp),
        )

        // top-right, the compass under it while the map is turned, as on iOS
        MapControls(
            tracking = tracking,
            onMapType = { showsMapType = true },
            onLocate = { if (granted) tracking = tracking.next() else request.launch(LocationPermissions) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(DS.Space.l)
                .onSizeChanged { capsuleHeight = with(density) { it.height.toDp() } },
        )
    }

    if (showsMapType) {
        MapTypeSheet(
            selected = mapType,
            onSelect = {
                scope.launch { settings.setMapType(it) }
                Telemetry.track(AnalyticsEvent.SettingChanged("map_type", it.name.lowercase()))
            },
            onDismiss = { showsMapType = false },
        )
    }
}

/** The map type and locate buttons, in one capsule. */
@Composable
internal fun MapControls(tracking: LocationTracking, onMapType: () -> Unit, onLocate: () -> Unit, modifier: Modifier = Modifier) {
    MapControlCapsule(modifier) {
        MapControlButton(
            icon = MapIcons.Map,
            label = stringResource(R.string.map_type),
            tint = MaterialTheme.colorScheme.onSurface,
            onClick = onMapType,
        )
        HorizontalDivider(Modifier.width(24.dp), thickness = 1.dp, color = Busu.colors.cardBorder)
        MapControlButton(
            icon = if (tracking == LocationTracking.FOLLOW_WITH_BEARING) MapIcons.Heading else MapIcons.Locate,
            label = stringResource(R.string.map_locate_me),
            tint = if (tracking == LocationTracking.NONE) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            onClick = onLocate,
        )
    }
}

/** Controls stacked in one flat capsule on a hairline border, no glow: the twin of iOS's glass one. One control makes a circle. */
@Composable
private fun MapControlCapsule(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .width(MapControlSize)
            .background(Busu.colors.cardInterior, CircleShape)
            .border(1.dp, Busu.colors.cardBorder, CircleShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun MapControlButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier.size(MapControlSize)) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

private val MapControlSize = 44.dp
