package com.mihaicrisan.busucluj.feature.map

import androidx.compose.ui.unit.Dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mihaicrisan.busucluj.data.RouteWithShapes
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetPeekHeight
import com.mihaicrisan.busucluj.feature.map.sheet.SheetAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.StationPeekHeight
import com.mihaicrisan.busucluj.map.CityRegion
import com.mihaicrisan.busucluj.map.MapRegion
import com.mihaicrisan.busucluj.map.centeredRegion
import com.mihaicrisan.busucluj.map.RouteShape
import com.mihaicrisan.busucluj.map.fitRegion
import com.mihaicrisan.busucluj.map.isInCity
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A line picked on the map, with the bus it was picked by when there is one.
 * Carries enough identity, from the enriched vehicle or the route, to render
 * the sheet header instantly, before the bundle arrives.
 */
data class RouteSelection(
    val routeId: Int,
    val shortName: String,
    val routeColorHex: String?,
    val routeType: Int,
    val tappedVehicleId: String? = null,
    val tripId: String? = null,
    /** The direction to open on, as a Schedules row was showing it. Null: the
     *  direction the line's bundle leads with. */
    val direction: Int? = null,
)

/** A bus's minutes to each stop still ahead of it, by stop id. */
data class BusStopMinutes(val vehicleId: String, val minutes: Map<Int, Int>)

/** The minutes when they are [vehicleId]'s; none for another bus or no bus. */
fun BusStopMinutes?.of(vehicleId: String?): Map<Int, Int> = this?.takeIf { it.vehicleId == vehicleId }?.minutes.orEmpty()

fun RouteSelection(vehicle: Vehicle) = RouteSelection(
    routeId = vehicle.routeId,
    shortName = vehicle.routeShortName,
    routeColorHex = vehicle.routeColor,
    routeType = vehicle.routeType,
    tappedVehicleId = vehicle.id,
    tripId = vehicle.tripId,
)

fun RouteSelection(route: LocalRoute, direction: Int? = null) = RouteSelection(
    routeId = route.routeId,
    shortName = route.shortName,
    routeColorHex = route.routeColor,
    routeType = route.routeType,
    direction = direction,
)

/** A line's details as far as they have loaded: what its screen shows. */
data class LineDetails(
    /** The direction the line's screen shows: the one it opened on, then each flip. */
    val direction: Int? = null,
    val bundle: RouteBundle? = null,
    val shapes: List<RouteShape> = emptyList(),
    val stops: List<PlainStopWithTime> = emptyList(),
    val directionStops: Map<Int, List<PlainStopWithTime>> = emptyMap(),
    val stopRoutes: Map<Int, List<ConnectingRoute>> = emptyMap(),
    val schedule: List<PlainSchedule> = emptyList(),
    val isLoading: Boolean = true,
    /** Parts that failed to load: recovery reruns just those. */
    val scheduleFailed: Boolean = false,
    val shapesFailed: Boolean = false,
    val stopRoutesFailed: Boolean = false,
) {
    /** Nothing failed or is still on its way: good to show again as it is. */
    val isComplete: Boolean
        get() = bundle != null && !isLoading && stopRoutes.isNotEmpty() &&
            !stopRoutesFailed && !scheduleFailed && !shapesFailed

    /** The bundle landed: the direction to show is the one asked for when the
     *  line runs it, else the one the bundle leads with. */
    fun withBundle(bundle: RouteBundle): LineDetails {
        val active = bundle.activeTrip?.directionId
        val directionStops = if (active == null) directionStops else directionStops + (active to bundle.stops)
        val shown = direction?.takeIf { asked -> bundle.trips.any { it.directionId == asked } } ?: active
        return copy(
            bundle = bundle,
            direction = shown,
            directionStops = directionStops,
            stops = shown?.let { directionStops[it] }.orEmpty(),
        )
    }

    /** The polylines, the one of the direction on show active. */
    fun withShapes(shapes: List<RouteShape>) = copy(shapes = shapes.map { it.copy(isActive = it.directionId == direction) })
}

data class MapUiState(
    /** The screens stacked in the map's sheet, root first. Empty: no sheet. */
    val path: List<MapDestination> = emptyList(),
    /** The last line that was on top of the path: its details outlive the sheet,
     *  so it closes with its content. */
    val loadedLine: RouteSelection? = null,
    val details: LineDetails = LineDetails(),
    /** Lines left for another, as they were: they come back without a reload. */
    val covered: Map<RouteSelection, LineDetails> = emptyMap(),
    /** The live buses heading to each station in the path, once its feed answered. */
    val stationVehicleIds: Map<Int, Set<String>> = emptyMap(),
    /** Each station in the path's lines, null while they load. */
    val stationLines: Map<Int, List<StationLine>?> = emptyMap(),
    /** Where each station in the path's lines go, once loaded; none with Settings' lines off. */
    val stationRoutes: Map<Int, List<StationRoute>> = emptyMap(),
) {
    /** The line on top of the path: the one the map draws. */
    val selection: RouteSelection? get() = path.lastOrNull()?.line

    /** The station on top of the path: its pin shows the active state. */
    val selectedStopId: Int? get() = path.lastOrNull()?.station?.stopId

    /** The top line's polylines and stops; none while a station is on top. */
    val shownShapes: List<RouteShape> get() = if (selection == null) emptyList() else details.shapes

    val shownStops: List<PlainStopWithTime> get() = if (selection == null) emptyList() else details.stops

    /** The top station's lines, drawn faintly under its buses. */
    val shownStationRoutes: List<StationRoute> get() = selectedStopId?.let { stationRoutes[it] }.orEmpty()

    /** The station on top with its lines, once they loaded: the one that picks the routes the map draws. */
    val topStationLines: Pair<Int, List<StationLine>>?
        get() = selectedStopId?.let { stopId -> stationLines[stopId]?.let { stopId to it } }

    fun details(line: RouteSelection): LineDetails = if (line == loadedLine) details else covered[line] ?: LineDetails()

    /** Trips running the direction the sheet is showing: the map grays out
     *  every other bus on the line. Empty (nothing grayed) until the bundle
     *  arrives or when no line is on top. Built once per state. */
    val activeDirectionTripIds: Set<String> by lazy {
        val trips = details.bundle?.trips
        val direction = details.direction
        if (selection == null || trips == null || direction == null) {
            emptySet()
        } else {
            trips.filter { it.directionId == direction }.mapTo(HashSet()) { it.tripId }
        }
    }
}

/** Where the sheet goes for a new screen on top. A sheet rising from closed
 *  is already there as it slides in: it doesn't also grow from where it last rested. */
data class SheetOpenRequest(val anchor: SheetAnchor, val animated: Boolean)

/** Zoom the map settles at when centring on something, in degrees of latitude. */
private const val CENTER_SPAN = 0.01

private const val AUTO_CENTER_SPAN = 0.02

class MapViewModel(
    private val repository: TransitDataRepository,
    /** The live buses heading to a station, null until its feed first answers. */
    private val stationVehicles: (stopId: Int) -> Flow<Set<String>?> = repository::stationVehicleIds,
    /** A station's lines, null until they load. */
    private val stationLines: (stopId: Int) -> Flow<List<StationLine>?> = repository::stationLines,
    /** Settings' "Lines on the map": the top station's lines drawn faintly under its buses. */
    linesOnMap: Flow<Boolean>,
    /** The app is in front: stations follow their feeds only meanwhile. */
    private val isStarted: Flow<Boolean> = repository.isStarted,
    /** A station newly on screen goes on the lock screen, as Settings and the permission allow. */
    private val openOnLockScreen: suspend (PlainStop) -> Unit,
    private val track: (AnalyticsEvent) -> Unit = Telemetry::track,
) : ViewModel() {

    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private val _region = MutableStateFlow(CityRegion)
    val region: StateFlow<MapRegion> = _region.asStateFlow()

    private val _shouldCenter = MutableStateFlow(false)
    val shouldCenter: StateFlow<Boolean> = _shouldCenter.asStateFlow()

    /** Where the sheet goes when a new screen tops the path: an event, so the
     *  sheet moves even when it already rests at that anchor's last report. */
    private val _sheetOpenRequests = Channel<SheetOpenRequest>(Channel.CONFLATED)
    val sheetOpenRequests: Flow<SheetOpenRequest> = _sheetOpenRequests.receiveAsFlow()

    /** The anchor the sheet was last sent to or settled at. */
    var sheetAnchor = SheetAnchor.Half
        private set

    private var linePeekHeight = RouteSheetPeekHeight
    private var stationPeekHeight = StationPeekHeight
    private var peeksAsPill = false
    private val _peekHeight = MutableStateFlow(linePeekHeight)

    /** The top screen's peek: a line's as measured, a station's the pill. The
     *  last screen shown keeps it while the sheet closes. */
    val peekHeight: StateFlow<Dp> = _peekHeight.asStateFlow()

    /** One gentle auto-centre on the user per launch, gated on a Cluj fix. */
    private var didAutoCenterOnUser = false

    private var loadJob: Job? = null

    /** The waits an opened line has left for asking again by itself, see [retryLater]. */
    private var retryDelaysLeft = emptyList<Long>()
    private var laterRetry: Job? = null

    /** Set when a line opens without a bus: frame its whole polyline once the
     *  shape loads instead of settling on one bus. */
    private var fitToShapeOnLoad = false

    /** Every screen under the top one, with the camera it was left at:
     *  restored when it's on top again. */
    private var leftCameras: List<LeftCamera> = emptyList()

    private data class LeftCamera(val screen: MapDestination, val region: MapRegion)

    /** The last station opened going on the lock screen: a newer one takes its place. */
    private var lockScreenJob: Job? = null

    /** One feed per station in the path: its live buses and its lines. */
    private val stationFeeds = mutableMapOf<Int, Job>()

    /** The routes of a station's lines, loading for the map. */
    private val stationRouteLoads = mutableMapOf<Int, Job>()

    /** The lines each station's routes were last asked for: the same ones again load nothing. */
    private val stationRouteKeys = mutableMapOf<Int, Set<StationRouteKey>>()

    private val routeShapes = StationRouteShapes(repository)

    /** The map's viewport, in dp: 0 until it is first laid out. */
    private var mapWidthDp = 0f
    private var mapHeightDp = 0f

    private val mapHeightPerWidth: Double
        get() = if (mapWidthDp > 0f) (mapHeightDp / mapWidthDp).toDouble() else 0.0

    /** Fraction of the viewport the sheet covers at its current anchor: all
     *  centring math frames targets in the strip above it. */
    private val sheetCoverage: Double
        get() = when {
            sheetAnchor != SheetAnchor.Peek -> 0.5
            mapHeightDp > 0f -> (_peekHeight.value.value / mapHeightDp).toDouble().coerceAtMost(0.5)
            else -> FALLBACK_PEEK_COVERAGE
        }

    val vehicles: StateFlow<List<Vehicle>> = combine(
        repository.vehicles,
        _state.map { it.path to it.stationVehicleIds }.distinctUntilChanged(),
        DebugOverrides.state,
    ) { all, (path, stationVehicleIds), override ->
        MapVehicleFilter(override.hidesVehicles, path, stationVehicleIds)(all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    val stations: StateFlow<List<PlainStop>> = repository.allStops

    private val tappedVehicleId = _state.map { it.selection?.tappedVehicleId }.distinctUntilChanged()

    /** The bus of the topmost line opened by one: still followed while a station covers its line. */
    private val followedVehicleId = _state.map { state -> state.path.asReversed().firstNotNullOfOrNull { it.line?.tappedVehicleId } }
        .distinctUntilChanged()

    /**
     * The followed bus's minutes to each stop still ahead of it: the backend's estimate, the one the station sheet a
     * label opens shows. Live while a station covers the bus's line, so the line sheet under it holds its numbers;
     * none until a bus's own arrive.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val busStopMinutes: StateFlow<BusStopMinutes?> = followedVehicleId
        .flatMapLatest { vehicleId ->
            vehicleId?.let { repository.busStopMinutes(it).map { minutes -> BusStopMinutes(vehicleId, minutes) }.onStart<BusStopMinutes?> { emit(null) } }
                ?: flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    /** [busStopMinutes] for the bus of the line on top, by stop id. Ready before any stop's label opens, so it opens at its full width. */
    val routeStopMinutes: StateFlow<Map<Int, Int>> = combine(tappedVehicleId, busStopMinutes) { vehicleId, minutes -> minutes.of(vehicleId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyMap())

    init {
        viewModelScope.launch { repository.recoveryToken.drop(1).collect { retryFailedLoads() } }
        // only the station on top draws its lines; a covered one keeps what it had
        viewModelScope.launch {
            combine(_state.map { it.topStationLines }.distinctUntilChanged(), linesOnMap) { top, on ->
                top?.let { (stopId, lines) -> stopId to if (on) lines.routeKeys() else emptySet() }
            }.filterNotNull().collect { (stopId, keys) -> showStationRoutes(stopId, keys) }
        }
    }

    // path

    /** A bus tapped on the map or in a station's rows: its line on top of
     *  what's open, centred on the bus. */
    fun selectVehicle(vehicle: Vehicle) {
        showLine(RouteSelection(vehicle), AnalyticsEvent.LineViewOrigin.Map)
        center(vehicle.coordinate)
    }

    /** A bus in a station's rows: that bus, or its line once it has left the feed. */
    fun selectArrival(arrival: StopArrival) {
        val vehicle = repository.vehicles.value.firstOrNull { it.id == arrival.vehicleId }
        if (vehicle != null) selectVehicle(vehicle) else pushLine(arrival.routeId)
    }

    /** A line from off the map (Search, Schedules): alone, on the direction it
     *  was picked on, with no bus chosen and the map fitted to its whole polyline. */
    fun openLine(route: LocalRoute, origin: AnalyticsEvent.LineViewOrigin, direction: Int? = null) {
        show(RouteSelection(route, direction), on = emptyList(), origin)
        fitToShape()
    }

    /** A connecting line: on top of what's open, fitted like [openLine]. */
    fun pushLine(routeId: Int) {
        val route = repository.route(routeId) ?: return
        showLine(RouteSelection(route), AnalyticsEvent.LineViewOrigin.Map)
        fitToShape()
    }

    /** A station's pin tapped on the map: on top of a line (back returns to
     *  it), in place of a station (pin after pin doesn't stack up). The pin is
     *  already in view, so the camera stays. */
    fun selectStation(station: PlainStop) {
        val path = _state.value.path
        show(station, on = if (_state.value.selectedStopId == null) path else path.dropLast(1), AnalyticsEvent.StopViewOrigin.MapStation)
    }

    /** One of a line's stops: on top of what's open, centred. */
    fun pushStation(station: PlainStop, origin: AnalyticsEvent.StopViewOrigin = AnalyticsEvent.StopViewOrigin.Line) {
        show(station, on = _state.value.path, origin)
        center(station)
    }

    /** A station from off the map (Search, Favorites, a widget): alone, centred. */
    fun openStation(station: PlainStop, origin: AnalyticsEvent.StopViewOrigin) {
        show(station, on = emptyList(), origin)
        center(station)
    }

    fun pop() = setPath(_state.value.path.dropLast(1))

    fun close() = setPath(emptyList())

    /** Counted, and put on the lock screen, once per station screen: the same
     *  screens with a stop that has since been located only swap it in. */
    private fun show(station: PlainStop, on: List<MapDestination>, origin: AnalyticsEvent.StopViewOrigin) {
        val path = on + MapDestination.Station(station)
        val isNewScreen = path.map { it.screenId } != _state.value.path.map { it.screenId }
        setPath(path)
        if (!isNewScreen) return
        track(AnalyticsEvent.StopViewed(origin))
        TipStore.stationOpened()
        viewModelScope.launch { repository.refreshStopsIfMissing(station.stopId) }
        lockScreenJob?.cancel()
        lockScreenJob = viewModelScope.launch { openOnLockScreen(station) }
    }

    /** On top of what's open; another bus of the line already on top takes its place. */
    private fun showLine(line: RouteSelection, origin: AnalyticsEvent.LineViewOrigin) {
        val path = _state.value.path
        show(line, on = if (_state.value.selection?.routeId == line.routeId) path.dropLast(1) else path, origin)
    }

    /** Counted once per line opened, not per bus of it picked or each time a
     *  screen pushed over it comes off. */
    private fun show(line: RouteSelection, on: List<MapDestination>, origin: AnalyticsEvent.LineViewOrigin) {
        val isNew = _state.value.selection?.routeId != line.routeId
        setPath(on + MapDestination.Line(line))
        if (!isNew) return
        track(AnalyticsEvent.LineViewed(line.shortName, origin, liveBus = line.tappedVehicleId != null))
        TipStore.lineOpened()
    }

    /** Every change to the path: the camera each covered screen is left at,
     *  the anchor the new top opens at, its stations' buses and the top line's details. */
    private fun setPath(new: List<MapDestination>) {
        val old = _state.value.path
        if (new == old) return
        val isPop = new.isNotEmpty() && new.size < old.size && old.subList(0, new.size) == new
        val returning = if (isPop) leftCameras[new.size - 1].region else null
        // screens still covered keep their camera; one just covered gets this one
        leftCameras = new.dropLast(1).mapIndexed { depth, screen ->
            leftCameras.getOrNull(depth)?.takeIf { it.screen == screen } ?: LeftCamera(screen, _region.value)
        }

        val open = new.mapNotNullTo(HashSet()) { it.station?.stopId }
        _state.update { current ->
            current.copy(
                path = new,
                stationVehicleIds = current.stationVehicleIds.filterKeys { it in open },
                stationLines = open.associateWith { current.stationLines[it] },
                stationRoutes = current.stationRoutes.filterKeys { it in open },
                covered = current.covered.filterKeys { MapDestination.Line(it) in old || MapDestination.Line(it) in new },
            )
        }
        followStations(open)

        // a screen newly on top opens at half; coming back to one, or another bus
        // of the line on top, keeps the anchor, and a peeking sheet follows the new
        // top's peek. A closing sheet keeps its shape as it slides away
        val top = new.lastOrNull()
        if (top != null) {
            peeksAsPill = top is MapDestination.Station
            updatePeekHeight()
            if (!isPop && !isSameLineOrStation(top, old.lastOrNull())) openAt(SheetAnchor.Half, animated = old.isNotEmpty())
        }

        val line = top?.line
        when {
            line != null -> if (line != _state.value.loadedLine || old.isEmpty()) {
                retryDelaysLeft = RETRY_DELAYS_MS
                load(line)
            } else {
                // back on top: what failed while it was covered
                retryFailedLoads()
            }
            top == null -> {
                loadJob?.cancel()
                laterRetry?.cancel()
                _state.update { it.copy(covered = emptyMap()) }
            }
        }

        if (returning != null) {
            // a line covered before its shape loaded was never framed
            if (fitToShapeOnLoad && line != null) {
                fitToShape()
            } else {
                _region.value = returning
                _shouldCenter.value = true
            }
        }
    }

    /**
     * Each station in the path follows its live buses and its lines until it
     * leaves the path, taking its routes with it, and only while the app is in
     * front. Coming back keeps its rows until the feed answers again: no
     * skeletons, and the list's scroll lands on the same rows.
     */
    private fun followStations(open: Set<Int>) {
        stationRouteLoads.keys.filter { it !in open }.forEach { stationRouteLoads.remove(it)?.cancel() }
        stationRouteKeys.keys.retainAll(open)
        stationFeeds.keys.filter { it !in open }.forEach { stationFeeds.remove(it)?.cancel() }
        open.filter { it !in stationFeeds }.forEach { stopId ->
            // the feeds report their own failures; the map keeps the last it had
            val feed = viewModelScope.launch {
                launch {
                    whileStarted { stationVehicles(stopId) }.filterNotNull().distinctUntilChanged().catch { }
                        .collect { ids -> _state.update { it.copy(stationVehicleIds = it.stationVehicleIds + (stopId to ids)) } }
                }
                whileStarted { stationLines(stopId).dropWhile { it == null && _state.value.stationLines[stopId] != null } }
                    .catch { }
                    .collect { lines ->
                        _state.update { if (stopId in it.stationLines) it.copy(stationLines = it.stationLines + (stopId to lines)) else it }
                    }
            }
            // a feed that ended starts again the next time the path changes
            feed.invokeOnCompletion { if (stationFeeds[stopId] === feed) stationFeeds.remove(stopId) }
            stationFeeds[stopId] = feed
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> whileStarted(feed: () -> Flow<T>): Flow<T> =
        isStarted.distinctUntilChanged().flatMapLatest { if (it) feed() else emptyFlow() }

    /** The routes the map draws faintly under a station, none for no lines. */
    private fun showStationRoutes(stopId: Int, keys: Set<StationRouteKey>) {
        if (stationRouteKeys[stopId] == keys) return
        stationRouteKeys[stopId] = keys
        stationRouteLoads.remove(stopId)?.cancel()
        if (keys.isEmpty()) {
            _state.update { it.copy(stationRoutes = it.stationRoutes - stopId) }
            return
        }
        stationRouteLoads[stopId] = viewModelScope.launch {
            val routes = routeShapes.routes(keys)
            _state.update { current ->
                val isOpen = current.path.any { it.station?.stopId == stopId }
                if (isOpen) current.copy(stationRoutes = current.stationRoutes + (stopId to routes)) else current
            }
        }
    }

    private fun openAt(anchor: SheetAnchor, animated: Boolean) {
        sheetAnchor = anchor
        _sheetOpenRequests.trySend(SheetOpenRequest(anchor, animated))
    }

    private fun updatePeekHeight() {
        _peekHeight.value = if (peeksAsPill) stationPeekHeight else linePeekHeight
    }

    // sheet and camera

    /** The sheet settled at another anchor: the visible map strip changed
     *  size, so re-frame the line in focus for it. */
    fun sheetAnchorChanged(anchor: SheetAnchor) {
        val before = sheetCoverage
        sheetAnchor = anchor
        if (sheetCoverage != before && _state.value.selection != null) reframeCurrentFocus()
    }

    /** The line sheet re-measured its peek. A sheet resting there moves with it. */
    fun linePeekHeightChanged(height: Dp) {
        if ((height - linePeekHeight).value in -1f..1f) return
        val before = sheetCoverage
        linePeekHeight = height
        updatePeekHeight()
        if (sheetCoverage != before && _state.value.selection != null) reframeCurrentFocus()
    }

    /** A station's pill, with the system bar it sits on. */
    fun stationPeekHeightChanged(height: Dp) {
        if (height == stationPeekHeight) return
        stationPeekHeight = height
        updatePeekHeight()
    }

    fun mapSizeChanged(widthDp: Float, heightDp: Float) {
        mapWidthDp = widthDp
        mapHeightDp = heightDp
    }

    fun onRegionChange(region: MapRegion) {
        _region.value = region
    }

    fun onCenterHandled() {
        _shouldCenter.value = false
    }

    /** One gentle zoom to the user per launch: only with a fix inside Cluj and
     *  nothing open. */
    fun autoCenterOnUser(fix: Coordinate) {
        if (didAutoCenterOnUser || _state.value.path.isNotEmpty() || !isInCity(fix)) return
        didAutoCenterOnUser = true
        _region.value = MapRegion(fix, AUTO_CENTER_SPAN, AUTO_CENTER_SPAN)
        _shouldCenter.value = true
    }

    /** Frames the whole line: now, or once its shape loads. */
    private fun fitToShape() {
        val loading = _state.value.details.isLoading
        fitToShapeOnLoad = loading
        if (!loading) reframeCurrentFocus()
    }

    /** Centre/fit the top line for the visible strip: the tapped bus, else the
     *  whole route. */
    private fun reframeCurrentFocus() {
        val vehicleId = _state.value.selection?.tappedVehicleId
        val vehicle = vehicleId?.let { id -> repository.vehicles.value.firstOrNull { it.id == id } }
        if (vehicle != null) center(vehicle.coordinate) else fitToActiveShape(_state.value.details.shapes)
    }

    private fun fitToActiveShape(shapes: List<RouteShape>) {
        val active = (shapes.firstOrNull { it.isActive } ?: shapes.firstOrNull())?.coordinates
        fitRegion(active.orEmpty(), sheetCoverage, mapHeightPerWidth)?.let {
            _region.value = it
            _shouldCenter.value = true
        }
    }

    /** A starred station can arrive before the stops that locate it. */
    private fun center(station: PlainStop) {
        if (station.isLocated) center(station.coordinate)
    }

    /** The centre shifts south so the target sits mid-way up the strip the
     *  sheet leaves visible. */
    private fun center(coordinate: Coordinate) {
        _region.value = centeredRegion(coordinate, CENTER_SPAN, sheetCoverage, mapHeightPerWidth)
        _shouldCenter.value = true
    }

    /** The sheet toggled direction: highlight that polyline and draw its stops.
     *  Both are already loaded, so nothing is fetched. */
    fun selectDirection(direction: Int) {
        _state.update { current ->
            val details = current.details
            current.copy(
                details = details.copy(direction = direction, stops = details.directionStops[direction] ?: details.stops)
                    .withShapes(details.shapes),
            )
        }
    }

    // details loading

    /** Puts [line]'s details on screen: the ones it was left with when another
     *  line covered it, or a fresh load. */
    private fun load(line: RouteSelection) {
        loadJob?.cancel()
        laterRetry?.cancel()
        fitToShapeOnLoad = false
        var restored = false
        _state.update { current ->
            val left = current.loadedLine
            val covered = if (left != null && left != line) current.covered + (left to current.details) else current.covered
            val kept = covered[line]
            restored = kept?.isComplete == true
            // a direction flipped before this line was covered survives the reload
            val direction = kept?.direction ?: line.direction
            // another bus of the line, or the line opened again: its route stays drawn through the reload
            val sameLine = current.details.takeIf { left?.routeId == line.routeId }
            // a bus's direction isn't in the feed: the bundle already loaded for its line knows its trip's
            val drawnDirection = direction
                ?: sameLine?.bundle?.trips?.firstOrNull { it.tripId == line.tripId }?.directionId
            val drawnShapes = sameLine?.shapes.orEmpty().map {
                if (drawnDirection == null) it else it.copy(isActive = it.directionId == drawnDirection)
            }
            current.copy(
                loadedLine = line,
                covered = covered,
                details = kept?.takeIf { restored } ?: LineDetails(
                    direction = direction,
                    shapes = drawnShapes,
                ),
            )
        }
        if (restored) return
        loadJob = viewModelScope.launch {
            val schedule = launch { loadSchedule(line) }
            loadDetails(line)
            schedule.join()
            updateIfCurrent(line) { it.copy(isLoading = false) }
            loadStopRoutes(line)
            retryLater(line)
        }
    }

    /** Recovery: rerun whatever the top line failed to load, in place. A load
     *  still running is left to finish rather than restarted. */
    private fun retryFailedLoads() {
        laterRetry?.cancel()
        val line = _state.value.selection ?: return
        if (loadJob?.isActive == true) return
        if (!hasFailedLoads(line)) return
        val details = detailsOf(line) ?: return
        val bundle = details.bundle
        if (bundle == null) updateIfCurrent(line) { it.copy(isLoading = true) }
        loadJob = viewModelScope.launch {
            coroutineScope {
                if (details.scheduleFailed) launch { loadSchedule(line) }
                if (bundle == null) {
                    loadDetails(line)
                } else {
                    if (details.shapesFailed) launch { reloadShapes(line) }
                    loadOtherDirections(line, bundle)
                }
            }
            updateIfCurrent(line) { it.copy(isLoading = false) }
            loadStopRoutes(line)
            retryLater(line)
        }
    }

    /** Something of [line] is still missing once its load has ended. */
    private fun hasFailedLoads(line: RouteSelection): Boolean {
        val details = detailsOf(line) ?: return false
        val bundle = details.bundle ?: return true
        return details.scheduleFailed || details.shapesFailed || details.stopRoutesFailed ||
            missingDirections(line, bundle).isNotEmpty()
    }

    /** A failed load is usually a slow moment on the backend: [line] asks again
     *  shortly, without waiting for a reconnect. */
    private fun retryLater(line: RouteSelection) {
        val wait = retryDelaysLeft.firstOrNull() ?: return
        // covered by a station, it asks again when it is back on top
        if (_state.value.selection != line || !hasFailedLoads(line)) return
        retryDelaysLeft = retryDelaysLeft.drop(1)
        laterRetry = viewModelScope.launch {
            delay(wait)
            retryFailedLoads()
        }
    }

    /** The details on screen, while they are still [line]'s. */
    private fun detailsOf(line: RouteSelection): LineDetails? = _state.value.takeIf { it.loadedLine == line }?.details

    /** A late result from a replaced line never lands on the new one. */
    private fun updateIfCurrent(line: RouteSelection, transform: (LineDetails) -> LineDetails) {
        _state.update { if (it.loadedLine == line) it.copy(details = transform(it.details)) else it }
    }

    /** Loads the line's timetable alongside the bundle, independently of it so it
     *  still loads when the bundle fails: the cached one first, then the current
     *  one. A failed fetch keeps the cached rows on screen and stays retryable. */
    private suspend fun loadSchedule(line: RouteSelection) {
        if (detailsOf(line)?.schedule.isNullOrEmpty()) {
            val cached = repository.cachedRouteSchedule(line.shortName)
            updateIfCurrent(line) { it.copy(schedule = cached) }
        }
        val rows = repository.fetchRouteSchedule(line.shortName)
        updateIfCurrent(line) { it.copy(schedule = rows ?: it.schedule, scheduleFailed = rows == null) }
    }

    private suspend fun loadDetails(line: RouteSelection) {
        val route = repository.fetchRouteWithShapes(line.routeId, line.tripId) ?: return
        updateIfCurrent(line) { it.withBundle(route.bundle).withShapes(route.shapes()).copy(shapesFailed = route.shapesFailed) }

        // a screen pushed on top meanwhile keeps the camera
        val hasLiveVehicle = repository.vehicles.value.any { it.routeId == line.routeId }
        if (_state.value.selection == line && (fitToShapeOnLoad || (line.tappedVehicleId == null && !hasLiveVehicle))) {
            fitToActiveShape(_state.value.details.shapes)
            fitToShapeOnLoad = false
        }

        loadOtherDirections(line, route.bundle)
    }

    /** Recovery: only the polylines, keeping the stops and the direction on show. */
    private suspend fun reloadShapes(line: RouteSelection) {
        val route = repository.fetchRouteWithShapes(line.routeId, line.tripId, withPoints = true) ?: return
        updateIfCurrent(line) { it.withShapes(route.shapes()).copy(shapesFailed = route.shapesFailed) }
    }

    /** Route view only: the other directions' stops, so the sheet can page between them. */
    private fun missingDirections(line: RouteSelection, bundle: RouteBundle) =
        if (line.tappedVehicleId == null) {
            val loaded = detailsOf(line)?.directionStops.orEmpty()
            bundle.trips.filter { it.directionId !in loaded }
        } else {
            emptyList()
        }

    private suspend fun loadOtherDirections(line: RouteSelection, bundle: RouteBundle) {
        missingDirections(line, bundle).forEach { trip ->
            val other = repository.fetchRouteBundle(line.routeId, trip.tripId, includeShapes = false) ?: return@forEach
            updateIfCurrent(line) {
                it.copy(
                    directionStops = it.directionStops + (trip.directionId to other.stops),
                    stops = if (trip.directionId == it.direction) other.stops else it.stops,
                )
            }
        }
    }

    /** Connecting lines per stop, loaded after the details so a slow lookup never
     *  holds up the timeline. */
    private suspend fun loadStopRoutes(line: RouteSelection) {
        val stopIds = detailsOf(line)?.directionStops?.values?.flatten()?.map { it.stopId }?.distinct().orEmpty()
        if (stopIds.isEmpty()) return
        val connections = repository.fetchStopRoutes(stopIds)
        updateIfCurrent(line) { it.copy(stopRoutes = connections ?: it.stopRoutes, stopRoutesFailed = connections == null) }
    }

    /** Each direction's polyline; which one is active is set as they land, so a flip meanwhile still wins. */
    private fun RouteWithShapes.shapes(): List<RouteShape> = bundle.shapes.map { shape ->
        RouteShape(coordinates[shape.shapeId].orEmpty(), isActive = false, directionId = shape.directionId)
    }
}

/**
 * The same line (whichever of its buses, on whichever direction) or the same
 * station: the sheet keeps its anchor. Looser than [MapDestination.screenId] on
 * purpose, as on iOS: a line reopened on its other direction from Schedules is a
 * new screen with its own state, but the same line, so a peeking sheet stays down.
 */
private fun isSameLineOrStation(a: MapDestination?, b: MapDestination?): Boolean = when {
    a is MapDestination.Line && b is MapDestination.Line -> a.selection.routeId == b.selection.routeId
    a is MapDestination.Station && b is MapDestination.Station -> a.stop.stopId == b.stop.stopId
    else -> false
}

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

/** What a load leaves failed is asked for again by itself after each of these waits, before recovery has to. */
private val RETRY_DELAYS_MS = listOf(1_000L, 3_000L)

/** Peek coverage before the map has been measured: a typical phone's share. */
private const val FALLBACK_PEEK_COVERAGE = 0.4
