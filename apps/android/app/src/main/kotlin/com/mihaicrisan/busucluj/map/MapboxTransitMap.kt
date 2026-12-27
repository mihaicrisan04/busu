package com.mihaicrisan.busucluj.map

import android.location.Location
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import com.mihaicrisan.busucluj.design.TipMaxWidth
import com.mihaicrisan.busucluj.design.TipTail
import com.mihaicrisan.busucluj.feature.tips.AppTip
import com.mihaicrisan.busucluj.feature.tips.MarkerTip
import com.mihaicrisan.busucluj.feature.tips.rememberMarkerTip
import com.mihaicrisan.busucluj.feature.tips.TipStore
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mapbox.bindgen.Value
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.CameraState
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.MapView
import com.mapbox.maps.MapboxDelicateApi
import com.mapbox.maps.ScreenCoordinate
import com.mapbox.maps.Style
import com.mapbox.maps.ViewAnnotationAnchor
import com.mapbox.maps.extension.compose.DisposableMapEffect
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.MapboxMapComposable
import com.mapbox.maps.extension.compose.MapboxMapScope
import com.mapbox.maps.extension.compose.animation.viewport.MapViewportState
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.annotation.ViewAnnotation
import com.mapbox.maps.extension.compose.rememberMapState
import com.mapbox.maps.extension.compose.style.GenericStyle
import com.mapbox.maps.extension.compose.style.MapboxStyleComposable
import com.mapbox.maps.extension.compose.style.layerPositionedContent
import com.mapbox.maps.plugin.PuckBearing
import com.mapbox.maps.plugin.attribution.Attribution as MapboxAttribution
import com.mapbox.maps.plugin.gestures.OnMapClickListener
import com.mapbox.maps.plugin.locationcomponent.OnIndicatorAccuracyRadiusChangedListener
import com.mapbox.maps.plugin.locationcomponent.OnIndicatorPositionChangedListener
import com.mapbox.maps.plugin.locationcomponent.createDefault2DPuck
import com.mapbox.maps.plugin.locationcomponent.location
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateBearing
import com.mapbox.maps.plugin.viewport.data.FollowPuckViewportStateOptions
import com.mapbox.maps.viewannotation.annotationAnchor
import com.mapbox.maps.viewannotation.geometry
import com.mapbox.maps.viewannotation.viewAnnotationOptions
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.noRippleClickable
import com.mihaicrisan.busucluj.devtools.MapScaleOverlay
import com.mihaicrisan.busucluj.devtools.rememberClusterEngine
import com.mihaicrisan.busucluj.feature.map.StationRoute
import com.mihaicrisan.busucluj.map.cluster.ClusterNode
import com.mihaicrisan.busucluj.map.cluster.ScreenRect
import com.mihaicrisan.busucluj.map.cluster.StationClusterEngine
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** Below this latitude span the city-wide stop layer appears. */
private const val STATION_ZOOM_THRESHOLD = 0.02

/** Extra viewport kept in the station layer, as a fraction per edge, so a small
 *  pan does not have to reload it. */
private const val STATION_CULL_MARGIN = 0.2

private const val CAMERA_IDLE_DEBOUNCE_MS = 180L
private const val MIN_RECOMPUTE_INTERVAL_MS = 1_000L

/** How close a tap has to land, in dp, to count as hitting a station dot. */
private const val STATION_TAP_SLOP = 22.0

private const val USABLE_ACCURACY_METERS = 100.0

/** What the locate button frames across the screen width, matching iOS. Sits past
 *  the cluster engine's solo cut-off, so the buses at your stop show one by one. */
private const val LOCATE_SPAN_METERS = 250.0
private const val DEFAULT_LOCATE_ZOOM = 16.4

/** A cluster whose members fit inside this is a pile-up at one stop; tapping it
 *  jumps straight to street level instead of stepping in. */
private const val PILE_UP_METERS = 60.0

/** Ground metres per logical pixel at zoom 0 on the equator (512-px tiles). */
private const val METERS_PER_DP_AT_ZOOM_0 = 78271.517

internal fun CameraState.metersPerDp() =
    METERS_PER_DP_AT_ZOOM_0 * cos(Math.toRadians(center.latitude())) / 2.0.pow(zoom)

private val MapboxOptInUrls = setOf(MapboxAttribution.ABOUT_TELEMETRY_URL, MapboxAttribution.GEOFENCING_URL_MARKER)

/** Mapbox's compass rose is a fixed 48dp image. */
val CompassOrnamentSize = 48.dp

/** Where the map tracks the user, cycled by the location button. */
enum class LocationTracking { NONE, FOLLOW, FOLLOW_WITH_BEARING }

fun LocationTracking.next(): LocationTracking = when (this) {
    LocationTracking.NONE -> LocationTracking.FOLLOW
    LocationTracking.FOLLOW -> LocationTracking.FOLLOW_WITH_BEARING
    LocationTracking.FOLLOW_WITH_BEARING -> LocationTracking.NONE
}

/**
 * The live transit map. Inputs mirror the iOS `TransitMapView`: the vehicles to
 * draw, what is selected, the selected route's shapes and stops, and the
 * city-wide stop layer. Everything the map owns — clustering cadence, marker
 * animation, style layers, the camera — stays inside; the host only ever sees
 * regions and taps.
 */
@Composable
fun MapboxTransitMap(
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
    routeShapes: List<RouteShape>,
    routeStops: List<PlainStopWithTime>,
    /** Minutes until the open bus reaches each stop still ahead of it, by stop id. */
    routeStopMinutes: Map<Int, Int>,
    selectionColor: Color?,
    /** Trips on the sheet's viewed direction — those buses' chips get the tint. */
    activeDirectionTripIds: Set<String>,
    stations: List<PlainStop>,
    selectedStopId: Int?,
    /** The open station's lines, drawn faintly under everything else. */
    stationRoutes: List<StationRoute>,
    region: MapRegion,
    shouldCenter: Boolean,
    tracking: LocationTracking,
    locationAllowed: Boolean,
    modifier: Modifier = Modifier,
    /** Something opaque is drawn over the whole map, so the location dot has nothing to move for. */
    isCovered: Boolean = false,
    /** Lifts the logo and attribution off the bottom edge, e.g. over a navigation bar. */
    ornamentsBottomInset: Dp = 0.dp,
    vehiclePinStyle: VehiclePinStyle = VehiclePinStyle.MINIMAL,
    showsTraffic: Boolean = false,
    /** Where the compass sits from the top-end corner, under the status bar; it shows only while the map is turned. */
    compassPadding: PaddingValues = PaddingValues(DS.Space.l),
    onCenterHandled: () -> Unit = {},
    onVehicleTap: (Vehicle) -> Unit = {},
    onStationTap: (PlainStop) -> Unit = {},
    /** The tapped route stop's label was tapped. */
    onRouteStopOpen: (PlainStopWithTime) -> Unit = {},
    onRegionChange: (MapRegion) -> Unit = {},
    onCameraIdle: () -> Unit = {},
    onUserFix: (Coordinate) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val darkTheme = Busu.colors.isDark
    val context = LocalContext.current.applicationContext

    val mapViewportState = rememberMapViewportState()
    val mapState = rememberMapState()
    val host = remember(scope) { MarkerHost<VehicleItem>(scope) }
    val stationHost = remember(scope) { MarkerHost<StationItem>(scope) }
    val engine = rememberClusterEngine()
    val camera = remember { CameraBridge() }

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var cameraPlaced by remember { mutableStateOf(false) }
    var stationsTipStop by remember { mutableStateOf<PlainStop?>(null) }
    // the selected bus's chip, which places its age badge
    var selectedChipSize by remember(selectedVehicleId) { mutableStateOf(IntSize.Zero) }
    val riderLocation = remember(context) { RiderLocationProvider(context) }
    // where the location puck sits, which draws over the station layer
    val puck = remember { Ref<Point>() }

    // read from callbacks that outlive the composition that created them
    val latestVehicles by rememberUpdatedState(vehicles)
    val latestSelected by rememberUpdatedState(selectedVehicleId)
    val latestStations by rememberUpdatedState(stations)
    val latestRegion by rememberUpdatedState(region)
    val latestEngine by rememberUpdatedState(engine)
    val latestSelectedStop by rememberUpdatedState(selectedStopId)
    val stationsAllowed by rememberUpdatedState(selectionColor == null)

    SideEffect { camera.bind(mapView, mapViewportState, density) }
    SideEffect {
        riderLocation.isMapCovered = isCovered
        riderLocation.isAllowed = locationAllowed
    }

    val recluster = {
        val map = mapView?.mapboxMap
        val size = viewport
        if (map != null && size.width > 0 && size.height > 0) {
            val projection = map.clusterProjection(size.width, size.height, density)
            if (projection != null) {
                host.apply(
                    latestEngine.clusterItems(
                        items = latestVehicles.map(::VehicleItem),
                        projection = projection,
                        viewport = ScreenRect(
                            left = 0.0,
                            top = 0.0,
                            right = size.width / density.toDouble(),
                            bottom = size.height / density.toDouble(),
                        ),
                        selectedId = latestSelected,
                        metersPerUnit = map.cameraState.metersPerDp(),
                    ),
                )
            }
        }
    }

    // zoomed in, stations that would touch on screen group up with the bus
    // layer's solo cut-off; further out only the open station stays
    val refreshStations = {
        val current = camera.currentRegion()
        val map = mapView?.mapboxMap
        val projection = map?.clusterProjection(viewport.width, viewport.height, density)
        stationHost.apply(
            when {
                !stationsAllowed || current == null || projection == null -> emptyList()
                current.latitudeSpan >= STATION_ZOOM_THRESHOLD ->
                    latestStations.filter { it.stopId == latestSelectedStop }.map { ClusterNode.Solo(StationItem(it)) }
                else -> StationClusterEngine(soloBelowMetersPerUnit = latestEngine.soloBelowMetersPerUnit).items(
                    stations = latestStations.cullTo(current, STATION_CULL_MARGIN).map(::StationItem),
                    projection = projection,
                    metersPerUnit = map.cameraState.metersPerDp(),
                    keepingSolo = latestSelectedStop?.toString(),
                )
            },
        )
    }

    // the stations tip rides on the station nearest the middle of the map, with room around it for the
    // bubble; once up it stays on that station until the station leaves the screen or the layer
    val statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current)
    val tipRoomBottom = with(LocalDensity.current) { (ornamentsBottomInset + StationsTipFootroom).toPx() }
    val tipRoomTop = with(LocalDensity.current) { StationsTipHeadroom.toPx() } + statusBarTop
    val tipRoomSide = with(LocalDensity.current) { (TipMaxWidth / 2 + DS.Space.s).toPx() }
    val latestTipRoom by rememberUpdatedState(
        Rect(tipRoomSide, tipRoomTop, viewport.width - tipRoomSide, viewport.height - tipRoomBottom),
    )
    val placeStationsTip = {
        val map = mapView?.mapboxMap
        val current = camera.currentRegion()
        val showing = TipStore.session.value.showing == AppTip.STATIONS
        val room = latestTipRoom
        fun Point.pixel() = map?.pixelForCoordinate(this)?.let { Offset(it.x.toFloat(), it.y.toFloat()) }
        fun PlainStop.point() = coordinate.toPoint().pixel()
        val puckPoint = puck.value?.pixel()
        val underPuck = (STATION_TAP_SLOP * density).toFloat()
        stationsTipStop = when {
            map == null || current == null || !stationsAllowed || latestSelectedStop != null -> null
            current.latitudeSpan >= STATION_ZOOM_THRESHOLD || !TipStore.mayShow(AppTip.STATIONS) -> null
            showing -> stationsTipStop?.takeIf { stop ->
                stop.point()?.let { Rect(0f, 0f, viewport.width.toFloat(), viewport.height.toFloat()).contains(it) } == true
            }
            room.isEmpty -> null
            else -> stationHost.markers
                .filter { !it.isCluster && it.exit == null }
                .mapNotNull { marker -> marker.item?.stop?.let { stop -> stop.point()?.let { stop to it } } }
                .filter { (_, point) -> room.contains(point) && (puckPoint == null || (point - puckPoint).getDistance() > underPuck) }
                .minByOrNull { (_, point) -> (point - room.center).getDistanceSquared() }
                ?.first
        }
    }

    val throttle = remember(scope) { RecomputeThrottle(scope) }
    DisposableEffect(throttle) { onDispose { throttle.cancel() } }

    // a selection change re-clusters at once (snappy highlight, narrowed set);
    // plain data ticks coalesce so a burst of updates cannot thrash the map
    LaunchedEffect(vehicles) { throttle.schedule(MIN_RECOMPUTE_INTERVAL_MS, recluster) }
    LaunchedEffect(selectedVehicleId, mapView, viewport, engine) { throttle.now(recluster) }
    LaunchedEffect(stations, selectionColor, selectedStopId, mapView, viewport, engine) {
        refreshStations()
        placeStationsTip()
    }

    LaunchedEffect(viewport) {
        if (!cameraPlaced && viewport.width > 0) {
            camera.jumpTo(latestRegion)
            cameraPlaced = true
        }
    }

    LaunchedEffect(shouldCenter, viewport) {
        if (shouldCenter && viewport.width > 0) {
            camera.moveTo(latestRegion)
            onCenterHandled()
        }
    }

    LaunchedEffect(tracking, mapView) { camera.applyTracking(tracking) }

    // the only place the live region is pushed back out — a continuous feedback
    // loop between camera and state would fight every gesture. Settling on camera
    // changes as well as map idle: while following the puck the map keeps
    // repainting and may never report idle, which left clusters from the zoom
    // before the locate animation on screen
    LaunchedEffect(mapState) {
        merge(mapState.mapIdleEvents, mapState.cameraChangedEvents).collect {
            throttle.afterIdle(CAMERA_IDLE_DEBOUNCE_MS) {
                camera.currentRegion()?.let(onRegionChange)
                recluster()
                refreshStations()
                placeStationsTip()
                onCameraIdle()
            }
        }
    }

    val routeColor = selectionColor ?: MaterialTheme.colorScheme.primary
    val stationFill = MaterialTheme.colorScheme.onSurfaceVariant
    // the brand accent, as on iOS: the brand tone's purple (or Friday green)
    val openStationFill = Busu.colors.mid
    val shades = Busu.colors.shades
    val onStationHit by rememberUpdatedState(onStationTap)
    // a tapped stop on the open line grows into its label; the map doesn't move and the sheet is left alone, like
    // iOS. The label stays drawn while it shrinks away, after it's closed
    var labelStop by remember(routeStops) { mutableStateOf<PlainStopWithTime?>(null) }
    var labelOpen by remember(routeStops) { mutableStateOf(false) }
    // the click listener outlives the label state, which restarts with every line
    val closeLabel by rememberUpdatedState({ labelOpen = false })
    // another bus closes it, as on iOS: its minutes belonged to the bus before
    LaunchedEffect(selectedVehicleId) { labelOpen = false }
    val labelMeasurer = rememberTextMeasurer()
    val labelStyle = routeStopNameStyle()
    val labelResources = LocalResources.current
    val stationClick = remember(camera, density) {
        object : OnMapClickListener {
            override fun onMapClick(point: Point): Boolean {
                closeLabel()
                val hit = stationHost.markers.nearestTo(point.toCoordinate(), camera, density) ?: return false
                val stop = hit.item?.stop
                if (stop != null) onStationHit(stop) else camera.zoomToFit(hit.members.map { it.stop.coordinate })
                return true
            }
        }
    }

    // spelled out rather than passed as trailing lambdas: the applier each one
    // runs under only propagates from an explicitly typed value
    val routes: @Composable @MapboxMapComposable () -> Unit = {
        StationRoutes(stationRoutes, shades, darkTheme)
        RouteOverlay(
            shapes = routeShapes,
            color = routeColor,
            splitIndex = splitIndexFor(routeShapes, vehicles, selectedVehicleId),
            visibleMeters = {
                mapView?.mapboxMap?.cameraState?.let { it.metersPerDp() * hypot(viewport.width.toDouble(), viewport.height.toDouble()) / density }
            },
        )
    }
    val style: @Composable @MapboxStyleComposable () -> Unit = { TransitMapStyle(darkTheme, showsTraffic, routes) }
    // the line's stops join nearest the bus first, as the line draws out from it; nearest to where the bus was
    // when the line opened, so a bus moving on does not reorder them
    val stopsFromBus = remember(routeStops, selectedVehicleId) {
        val bus = vehicles.firstOrNull { it.id == selectedVehicleId }?.coordinate
        if (bus == null) routeStops else routeStops.sortedBy { it.coordinate.squaredDegreesTo(bus) }
    }
    val joinedStops = rememberJoinedOneAFrame(stopsFromBus.map { it.stopId })
    val content: @Composable @MapboxMapComposable MapboxMapScope.() -> Unit = {
        StationBadges(stationHost.markers, selectedStopId, stationFill, openStationFill, darkTheme)

        stopsFromBus.filter { it.stopId in joinedStops }.forEach { stop ->
            key(stop.stopId) {
                // a stop badge sits centred on its coordinate; only vehicles and
                // clusters stand above theirs, exactly as on iOS
                MarkerAnnotation({ stop.coordinate }, anchor = ViewAnnotationAnchor.CENTER) {
                    StopChip(
                        color = routeColor,
                        active = stop.stopId == selectedStopId,
                        name = stop.stopName,
                        modifier = Modifier.noRippleClickable {
                            labelOpen = !(labelOpen && stop.stopId == labelStop?.stopId)
                            if (labelOpen) labelStop = stop
                        },
                    )
                }
            }
        }
        labelStop?.let { stop ->
            key("label-${stop.stopId}") {
                val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                SideEffect { visible.targetState = labelOpen }
                LaunchedEffect(visible) {
                    snapshotFlow { visible.isIdle && !visible.targetState }.first { it }
                    labelStop = null
                }
                val frame = remember { routeStopLabelWidth(stop.stopName, labelResources, labelMeasurer, labelStyle, Density(density)) }
                // decided once, as it grows: flipping later would jump it across the stop
                val flipped = remember {
                    val x = mapView?.mapboxMap?.pixelForCoordinate(stop.coordinate.toPoint())?.x?.toFloat()
                    x != null && routeStopLabelFlips(frame, x, viewport.width, Density(density))
                }
                val inset = RouteStopLabelInset.value * density.toDouble()
                MarkerAnnotation(
                    coordinate = { stop.coordinate },
                    priority = OVERLAY_PRIORITY,
                    anchor = if (flipped) ViewAnnotationAnchor.RIGHT else ViewAnnotationAnchor.LEFT,
                    offsetX = if (flipped) inset else -inset,
                ) {
                    RouteStopLabel(
                        name = stop.stopName,
                        minutes = routeStopMinutes[stop.stopId],
                        color = routeColor,
                        flipped = flipped,
                        frame = frame,
                        visible = visible,
                        onOpen = { onRouteStopOpen(stop) },
                    )
                }
            }
        }

        stationsTipStop?.let { stop ->
            key("stations-tip-${stop.stopId}") {
                // added once the tip is up: Mapbox never shows an annotation that started out empty
                val tip = rememberMarkerTip(AppTip.STATIONS, active = true)
                if (tip.appeared) {
                    MarkerAnnotation(
                        coordinate = { stop.coordinate },
                        priority = OVERLAY_PRIORITY,
                        offsetY = StopTipClearance.value * density.toDouble(),
                    ) {
                        MarkerTip(AppTip.STATIONS, tip, TipTail.BOTTOM)
                    }
                }
            }
        }

        val selectedMarker = host.markers.firstOrNull { it.item?.vehicle?.id == selectedVehicleId }
        val selectedBus = selectedMarker?.item?.vehicle
        // read only by the badge and the bus's semantics, so the map does not recompose as it counts
        val selectedAge = rememberPositionAge(selectedBus?.timestamp)
        selectedMarker?.let { marker ->
            key("age-tip-$selectedVehicleId") {
                // under the bus, which sits near the top of the map; its own annotation, so the bus never shifts
                val tip = rememberMarkerTip(AppTip.POSITION_AGE, active = marker.item?.vehicle?.timestamp != null)
                if (tip.appeared) {
                    MarkerAnnotation(
                        coordinate = { marker.position },
                        priority = OVERLAY_PRIORITY,
                        anchor = ViewAnnotationAnchor.TOP,
                        offsetY = -AgeTipGap.value * density.toDouble(),
                    ) {
                        MarkerTip(AppTip.POSITION_AGE, tip, TipTail.TOP)
                    }
                }
            }
        }

        if (selectedMarker != null && selectedBus != null) {
            key("age-badge-${selectedBus.id}") {
                SelectedBusAgeBadge(selectedMarker, selectedBus, selectedAge, { selectedChipSize }) { onVehicleTap(selectedBus) }
            }
        }

        host.markers.forEach { marker ->
            key(marker.id) {
                MarkerAnnotation({ marker.position }, priority = marker.drawPriority(selectedVehicleId)) {
                    val solo = marker.item?.vehicle
                    val fade = Modifier.alpha(marker.opacity)
                    if (solo != null) {
                        val selected = solo.id == selectedVehicleId
                        VehicleChip(
                            vehicle = solo,
                            style = vehiclePinStyle,
                            selected = selected,
                            offDirection = solo.runsOtherDirection(activeDirectionTripIds),
                            age = selectedAge.takeIf { selected },
                            modifier = fade
                                .noRippleClickable { onVehicleTap(solo) }
                                .then(if (selected) Modifier.onSizeChanged { selectedChipSize = it } else Modifier),
                        )
                    } else {
                        val members = marker.members.map { it.vehicle }
                        ClusterBubbles(
                            members = members,
                            activeTripIds = activeDirectionTripIds,
                            modifier = fade
                                .scale(marker.bubbleScale)
                                .noRippleClickable { camera.zoomToFit(members.map { it.coordinate }) },
                        )
                    }
                }
            }
        }

        DisposableMapEffect(Unit) { view ->
            mapView = view
            view.location.setLocationProvider(riderLocation)
            view.location.updateSettings {
                enabled = true
                locationPuck = createDefault2DPuck(true)
                puckBearingEnabled = true
                puckBearing = PuckBearing.HEADING
            }
            val fixes = UserFixListener(onUserFix)
            val puckMoves = OnIndicatorPositionChangedListener { puck.value = it }
            view.location.addOnIndicatorPositionChangedListener(fixes)
            view.location.addOnIndicatorPositionChangedListener(puckMoves)
            view.location.addOnIndicatorAccuracyRadiusChangedListener(fixes)
            // every style load (the theme switches it) comes back with them on
            view.mapboxMap.style?.hidePointsOfInterest()
            val styleLoads = view.mapboxMap.subscribeStyleLoaded { view.mapboxMap.style?.hidePointsOfInterest() }
            onDispose {
                styleLoads.cancel()
                view.location.removeOnIndicatorPositionChangedListener(fixes)
                view.location.removeOnIndicatorPositionChangedListener(puckMoves)
                view.location.removeOnIndicatorAccuracyRadiusChangedListener(fixes)
                mapView = null
            }
        }
    }

    MapboxMap(
        modifier = modifier.fillMaxSize().onSizeChanged {
            // the camera needs the size before the effects keyed on it run, which is before SideEffect
            camera.resize(it)
            viewport = it
        },
        mapViewportState = mapViewportState,
        mapState = mapState,
        style = style,
        onMapClickListener = stationClick,
        logo = { Logo(modifier = Modifier.padding(bottom = ornamentsBottomInset)) },
        attribution = {
            Attribution(
                modifier = Modifier.padding(bottom = ornamentsBottomInset),
                // Mapbox's stock dialog minus its telemetry and geofencing opt-ins: both stay off
                attributionDialog = { attributions, onDismiss, onClick ->
                    AttributionDialog(attributions.filterNot { it.url in MapboxOptInUrls }, onDismiss, onClick)
                },
            )
        },
        scaleBar = {
            MapScaleOverlay(
                mapState = mapState,
                camera = { mapView?.mapboxMap?.cameraState },
                engine = engine,
                widthDp = viewport.width / density.toDouble(),
            )
        },
        compass = {
            Compass(
                modifier = Modifier.statusBarsPadding(),
                contentPadding = compassPadding,
                alignment = Alignment.TopEnd,
            )
        },
        content = content,
    )
}

/** Traffic and the lines go under the street names, as iOS lays them over roads but under labels. */
@Composable
@MapboxStyleComposable
private fun TransitMapStyle(dark: Boolean, showsTraffic: Boolean, routes: @Composable @MapboxMapComposable () -> Unit) {
    GenericStyle(
        style = if (dark) Style.DARK else Style.LIGHT,
        layerPositionedContent = layerPositionedContent {
            belowLayer(FIRST_LABEL_LAYER) {
                if (showsTraffic) TrafficLayer()
                routes()
            }
        },
    )
}

/** The lowest label layer in the classic light and dark styles. */
internal const val FIRST_LABEL_LAYER = "road-label-simple"

/** The classic styles' shops, restaurants and Mapbox's own transit stops, which
 *  would compete with our buses and stations; streets keep their names. */
private val PointOfInterestLayers = listOf("poi-label", "transit-label")

internal fun Style.hidePointsOfInterest() {
    PointOfInterestLayers.filter(::styleLayerExists).forEach { setStyleLayerProperty(it, "visibility", Value("none")) }
}

/**
 * A view annotation anchored so its bottom edge sits on the coordinate, matching
 * the centre offset iOS gives its annotation views. The position arrives as a
 * lambda so the per-frame read stays inside this scope — reading it in the
 * caller would recompose every marker on every animation frame.
 */
@Composable
@MapboxMapComposable
private fun MarkerAnnotation(
    coordinate: () -> Coordinate,
    priority: Long = 0,
    anchor: ViewAnnotationAnchor = ViewAnnotationAnchor.BOTTOM,
    offsetX: Double = 0.0,
    offsetY: Double = 0.0,
    content: @Composable @UiComposable () -> Unit,
) {
    ViewAnnotation(
        options = viewAnnotationOptions {
            geometry(coordinate().toPoint())
            allowOverlap(true)
            allowOverlapWithPuck(true)
            ignoreCameraPadding(true)
            priority(priority)
            annotationAnchor {
                anchor(anchor)
                offsetX(offsetX)
                offsetY(offsetY)
            }
        },
        content = {
            content()
            ReleaseOnRemoval()
        },
    )
}

/**
 * Mapbox has each annotation's [ComposeView] watch the activity's lifecycle and never stop, which would keep
 * every marker that ever joined the map in memory. Replacing the strategy ends the watching. Mapbox 11.24
 * does this itself: drop it with that upgrade.
 */
@Composable
private fun ReleaseOnRemoval() {
    val host = LocalView.current.parent as? ComposeView ?: return
    DisposableEffect(host) {
        onDispose { host.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow) }
    }
}

/** Room the stations tip needs over a station: its bubble's height clear of the top controls, and a margin over the bottom bar. */
private val StationsTipHeadroom = 150.dp
private val StationsTipFootroom = DS.Space.xl + DS.Space.l

/** Between the selected bus and the tip under it. */
private val AgeTipGap = DS.Space.xs / 2

/** A stop callout floats above every marker, the selected bus included. */
private const val OVERLAY_PRIORITY = 200L

/** The selected bus's age badge sits on the bus, under the callouts. */
private const val AGE_BADGE_PRIORITY = 150L

/**
 * The selected bus's age badge on its chip's top right corner, which [chipSize] places: a view of its own, so the
 * chip never changes size, and a scope of its own, so only the badge recomposes as it counts.
 */
@Composable
@MapboxMapComposable
private fun SelectedBusAgeBadge(
    marker: MapMarker<VehicleItem>,
    bus: Vehicle,
    age: State<Int?>,
    chipSize: () -> IntSize,
    onTap: () -> Unit,
) {
    val seconds = age.value
    val size = chipSize()
    // added once there is something to show: Mapbox never shows an annotation that started out empty
    if (seconds == null || size == IntSize.Zero) return
    val offset = with(LocalDensity.current) { positionAgeBadgeOffset(size) }
    MarkerAnnotation(
        coordinate = { marker.position },
        priority = AGE_BADGE_PRIORITY,
        anchor = ViewAnnotationAnchor.TOP_LEFT,
        offsetX = offset.x.toDouble(),
        offsetY = offset.y.toDouble(),
    ) {
        PositionAgeBadge(bus, seconds, Modifier.alpha(marker.opacity).noRippleClickable(onClick = onTap))
    }
}

/**
 * The [ids] that have joined the map, one more each frame: each marker is a view of its own, and building a
 * line's worth in one frame stalls it. Ids already on the map stay when the list changes.
 */
@Composable
private fun rememberJoinedOneAFrame(ids: List<Any>): Set<Any> {
    val joined = remember { mutableStateSetOf<Any>() }
    LaunchedEffect(ids) {
        joined.retainAll(ids.toSet())
        ids.filterNot(joined::contains).forEach {
            withFrameNanos {}
            joined += it
        }
    }
    return joined
}

/** The selected bus draws above every other marker, as it does on iOS. */
private fun MapMarker<VehicleItem>.drawPriority(selectedVehicleId: String?): Long =
    if (selectedVehicleId != null && item?.vehicle?.id == selectedVehicleId) 100 else 0

/** Where the active direction is cut into travelled and upcoming: the vertex
 *  nearest the selected bus. */
private fun splitIndexFor(
    shapes: List<RouteShape>,
    vehicles: List<Vehicle>,
    selectedVehicleId: String?,
): Int? {
    val active = shapes.firstOrNull { it.isActive && it.coordinates.isNotEmpty() } ?: return null
    val vehicle = vehicles.firstOrNull { it.id == selectedVehicleId } ?: return null
    return nearestIndex(active.coordinates, vehicle.coordinate)
}

private fun List<PlainStop>.cullTo(region: MapRegion, margin: Double): List<PlainStop> {
    val latPad = region.latitudeSpan * (0.5 + margin)
    val lonPad = region.longitudeSpan * (0.5 + margin)
    val latitudes = (region.center.latitude - latPad)..(region.center.latitude + latPad)
    val longitudes = (region.center.longitude - lonPad)..(region.center.longitude + lonPad)
    return filter { it.stopLat in latitudes && it.stopLon in longitudes }
}

/** Hit-tests the station layer ourselves — the badges are style features, and the
 *  projection the cluster engine runs against answers this for free. */
private fun List<MapMarker<StationItem>>.nearestTo(tap: Coordinate, camera: CameraBridge, density: Float): MapMarker<StationItem>? {
    val map = camera.map ?: return null
    if (isEmpty()) return null
    val origin = map.pixelForCoordinate(tap.toPoint())
    var best: MapMarker<StationItem>? = null
    var bestDistance = Double.MAX_VALUE
    forEach { stop ->
        if (stop.exit != null) return@forEach
        val pixel = map.pixelForCoordinate(stop.position.toPoint())
        val dx = (pixel.x - origin.x) / density
        val dy = (pixel.y - origin.y) / density
        val distance = dx * dx + dy * dy
        if (distance < bestDistance) {
            bestDistance = distance
            best = stop
        }
    }
    return best.takeIf { bestDistance <= STATION_TAP_SLOP * STATION_TAP_SLOP }
}

/**
 * Everything that needs the live map instance to answer a camera question:
 * turning a region into a camera, reading one back, and fitting a cluster.
 */
private class CameraBridge {
    var map: com.mapbox.maps.MapboxMap? = null
        private set
    private var viewportState: MapViewportState? = null
    private var size = IntSize.Zero
    private var density = 1f

    fun bind(view: MapView?, state: MapViewportState, displayDensity: Float) {
        map = view?.mapboxMap
        viewportState = state
        density = displayDensity
    }

    fun resize(viewport: IntSize) {
        size = viewport
    }

    // Mapbox zoom is defined against logical pixels; feeding device pixels
    // over-zooms by exactly the display density
    private fun logicalWidth() = size.width.toDouble() / density
    private fun logicalHeight() = size.height.toDouble() / density

    fun jumpTo(region: MapRegion) {
        viewportState?.setCameraOptions(region.cameraOptions(logicalWidth(), logicalHeight()))
    }

    fun moveTo(region: MapRegion) {
        val state = viewportState ?: return
        if (size.width == 0) return
        state.easeTo(region.cameraOptions(logicalWidth(), logicalHeight()))
    }

    /** The visible region, read off the map's own corners so it stays exact at
     *  any zoom. */
    fun currentRegion(): MapRegion? {
        val current = map ?: return null
        if (size.width == 0) return null
        val topLeft = current.coordinateForPixel(ScreenCoordinate(0.0, 0.0))
        val bottomRight = current.coordinateForPixel(
            ScreenCoordinate(size.width.toDouble(), size.height.toDouble()),
        )
        return regionBetween(topLeft.toCoordinate(), bottomRight.toCoordinate())
    }

    /** Cluster tap: zoom to fit its members. A pile-up at one stop collapses to a
     *  near-zero box and would zoom to the maximum, so it lands at street level
     *  instead, where every bus is its own marker. */
    @OptIn(MapboxDelicateApi::class)
    fun zoomToFit(members: List<Coordinate>) {
        val current = map ?: return
        val state = viewportState ?: return
        val region = fitRegion(members) ?: return
        if (diagonalMeters(members) < PILE_UP_METERS) {
            state.easeTo(CameraOptions.Builder().center(region.center.toPoint()).zoom(locateZoom()).build())
            return
        }
        val floor = (currentRegion() ?: return).longitudeSpan * 0.3
        val padded = region.copy(
            latitudeSpan = maxOf(region.latitudeSpan, floor),
            longitudeSpan = maxOf(region.longitudeSpan, floor),
        )
        val camera = current.cameraForCoordinates(
            padded.cornerPoints(),
            CameraOptions.Builder().build(),
            EdgeInsets(90.0 * density, 70.0 * density, 90.0 * density, 70.0 * density),
            null,
            null,
        )
        state.easeTo(camera)
    }

    fun applyTracking(tracking: LocationTracking) {
        val state = viewportState ?: return
        when (tracking) {
            LocationTracking.NONE -> state.idle()
            LocationTracking.FOLLOW -> state.transitionToFollowPuckState(
                followPuckOptions(FollowPuckViewportStateBearing.Constant(0.0)),
            )
            LocationTracking.FOLLOW_WITH_BEARING -> state.transitionToFollowPuckState(
                followPuckOptions(FollowPuckViewportStateBearing.SyncWithLocationPuck),
            )
        }
    }

    private fun followPuckOptions(bearing: FollowPuckViewportStateBearing) =
        FollowPuckViewportStateOptions.Builder()
            .bearing(bearing)
            .pitch(0.0)
            .zoom(locateZoom())
            .build()

    /** The zoom that fits [LOCATE_SPAN_METERS] across the screen. */
    private fun locateZoom(): Double {
        val latitude = map?.cameraState?.center?.latitude() ?: City.center.latitude
        val width = logicalWidth().takeIf { it > 0 } ?: return DEFAULT_LOCATE_ZOOM
        return log2(METERS_PER_DP_AT_ZOOM_0 * cos(Math.toRadians(latitude)) * width / LOCATE_SPAN_METERS)
    }
}

private fun diagonalMeters(coordinates: List<Coordinate>): Float {
    val result = FloatArray(1)
    Location.distanceBetween(
        coordinates.minOf { it.latitude },
        coordinates.minOf { it.longitude },
        coordinates.maxOf { it.latitude },
        coordinates.maxOf { it.longitude },
        result,
    )
    return result[0]
}

private fun MapRegion.cornerPoints() = listOf(
    Coordinate(center.latitude - latitudeSpan / 2, center.longitude - longitudeSpan / 2).toPoint(),
    Coordinate(center.latitude + latitudeSpan / 2, center.longitude + longitudeSpan / 2).toPoint(),
)

/**
 * Recompute cadence, owned here so nothing else can re-cluster under us: a data
 * tick coalesces into at most one pass per interval, a selection change runs
 * straight away, and a camera gesture recomputes once it settles.
 */
private class RecomputeThrottle(private val scope: CoroutineScope) {
    private var lastRun = 0L
    private var pending: Job? = null
    private var idle: Job? = null

    fun now(work: () -> Unit) {
        pending?.cancel()
        pending = null
        run(work)
    }

    fun schedule(minIntervalMs: Long, work: () -> Unit) {
        if (pending != null) return
        val elapsed = SystemClock.uptimeMillis() - lastRun
        if (elapsed >= minIntervalMs) {
            run(work)
        } else {
            pending = scope.launch {
                delay(minIntervalMs - elapsed)
                pending = null
                run(work)
            }
        }
    }

    fun afterIdle(debounceMs: Long, work: () -> Unit) {
        idle?.cancel()
        idle = scope.launch {
            delay(debounceMs)
            work()
            lastRun = SystemClock.uptimeMillis()
        }
    }

    fun cancel() {
        pending?.cancel()
        idle?.cancel()
    }

    private fun run(work: () -> Unit) {
        lastRun = SystemClock.uptimeMillis()
        work()
    }
}

/**
 * The puck's own stream, reused as the app's location source. Fixes coarser than
 * 100 m are dropped — the quality gate iOS applies before auto-centering.
 */
private class UserFixListener(private val onFix: (Coordinate) -> Unit) :
    OnIndicatorPositionChangedListener,
    OnIndicatorAccuracyRadiusChangedListener {

    private var accuracyMeters = Double.MAX_VALUE

    override fun onIndicatorPositionChanged(point: Point) {
        if (accuracyMeters < USABLE_ACCURACY_METERS) onFix(point.toCoordinate())
    }

    override fun onIndicatorAccuracyRadiusChanged(radius: Double) {
        accuracyMeters = radius
    }
}
