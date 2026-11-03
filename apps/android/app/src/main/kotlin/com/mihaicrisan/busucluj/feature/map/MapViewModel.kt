package com.mihaicrisan.busucluj.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetPeekHeight
import com.mihaicrisan.busucluj.feature.map.sheet.SheetAnchor
import com.mihaicrisan.busucluj.map.ClujRegion
import com.mihaicrisan.busucluj.map.MapRegion
import com.mihaicrisan.busucluj.map.RouteShape
import com.mihaicrisan.busucluj.map.fitRegion
import com.mihaicrisan.busucluj.map.isInCluj
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Selecting anything on the map selects a route. Carries enough identity — from
 * the enriched vehicle or the stored favourite — to render the sheet header
 * instantly, before the bundle arrives. Identity is the route, so picking a
 * different bus on the same line updates content in place.
 */
data class RouteSelection(
    val routeId: Int,
    val shortName: String,
    val routeColorHex: String?,
    val routeType: Int,
    val tappedVehicleId: String? = null,
    val tripId: String? = null,
)

fun RouteSelection(vehicle: Vehicle) = RouteSelection(
    routeId = vehicle.routeId,
    shortName = vehicle.routeShortName,
    routeColorHex = vehicle.routeColor,
    routeType = vehicle.routeType,
    tappedVehicleId = vehicle.id,
    tripId = vehicle.tripId,
)

fun RouteSelection(favorite: FavoriteRoute) = RouteSelection(
    routeId = favorite.routeId,
    shortName = favorite.shortName,
    routeColorHex = favorite.routeColor,
    routeType = favorite.routeType,
)

fun RouteSelection(route: LocalRoute) = RouteSelection(
    routeId = route.routeId,
    shortName = route.shortName,
    routeColorHex = route.routeColor,
    routeType = route.routeType,
)

data class MapUiState(
    val selection: RouteSelection? = null,
    val bundle: RouteBundle? = null,
    val routeShapes: List<RouteShape> = emptyList(),
    val routeStops: List<PlainStopWithTime> = emptyList(),
    val directionStops: Map<Int, List<PlainStopWithTime>> = emptyMap(),
    val stopRoutes: Map<Int, List<ConnectingRoute>> = emptyMap(),
    val schedule: List<PlainSchedule> = emptyList(),
    val focusedStopId: Int? = null,
    val isLoadingDetails: Boolean = false,
) {
    /** Where the sheet's direction pager opens: the bus's direction, or 0 in the
     *  route view. */
    val activeDirection: Int get() = bundle?.activeTrip?.directionId ?: 0

    /** Trips running the direction the sheet is showing — the map grays out
     *  every other bus on the line. Empty (nothing grayed) until the bundle
     *  arrives or when nothing is selected. */
    val activeDirectionTripIds: Set<String>
        get() {
            if (selection == null) return emptySet()
            val trips = bundle?.trips ?: return emptySet()
            val direction = routeShapes.firstOrNull { it.isActive }?.directionId
                ?: bundle.activeTrip?.directionId
                ?: return emptySet()
            return trips.filter { it.directionId == direction }.mapTo(HashSet()) { it.tripId }
        }
}

/** Zoom the map settles at when centring on something, in degrees of latitude. */
private const val CENTER_SPAN = 0.01

private const val AUTO_CENTER_SPAN = 0.02

class MapViewModel(private val repository: TransitDataRepository) : ViewModel() {

    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private val _region = MutableStateFlow(ClujRegion)
    val region: StateFlow<MapRegion> = _region.asStateFlow()

    private val _shouldCenter = MutableStateFlow(false)
    val shouldCenter: StateFlow<Boolean> = _shouldCenter.asStateFlow()

    /** Where the route sheet opens, once per selection — an event, so
     *  re-selecting the same line from another tab still re-anchors it. */
    private val _sheetOpenRequests = Channel<SheetAnchor>(Channel.CONFLATED)
    val sheetOpenRequests: Flow<SheetAnchor> = _sheetOpenRequests.receiveAsFlow()

    /** One gentle auto-centre on the user per launch, gated on a Cluj fix. */
    private var didAutoCenterOnUser = false

    private var loadJob: Job? = null

    /** Parts of the selected line that failed to load — recovery reruns just those. */
    private var scheduleFailed = false
    private var shapesFailed = false
    private var stopRoutesFailed = false

    /** Set by [selectLine]: frame the whole polyline once the shape loads
     *  instead of settling on one bus. */
    private var fitToShapeOnLoad = false

    /** The stop the sheet is viewing, kept whole so an anchor change can
     *  re-centre on it without a lookup. */
    private var focusedStop: PlainStopWithTime? = null

    private var sheetAnchor = SheetAnchor.Half

    /** Height of the map's viewport, in dp — 0 until it is first laid out. */
    private var mapHeightDp = 0f

    /** The route sheet's peek height, in dp, as it last measured itself. */
    private var peekHeightDp = RouteSheetPeekHeight.value

    /** Fraction of the viewport the route sheet covers at its current anchor —
     *  all centring math frames targets in the strip above it. */
    private val sheetCoverage: Double
        get() = when {
            sheetAnchor != SheetAnchor.Peek -> 0.5
            mapHeightDp > 0f -> (peekHeightDp / mapHeightDp).toDouble().coerceAtMost(0.5)
            else -> FALLBACK_PEEK_COVERAGE
        }

    /** The map shows only the selected route's vehicles while a selection is live. */
    val vehicles: StateFlow<List<Vehicle>> = combine(repository.vehicles, _state, DebugOverrides.state) { all, state, override ->
        val selection = state.selection
        when {
            override.hidesVehicles -> emptyList()
            selection == null -> all
            else -> all.filter { it.routeId == selection.routeId }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), emptyList())

    /** Live row for the tapped vehicle — keeps speed fresh, and disappears
     *  gracefully if the bus goes out of service mid-selection. */
    val selectedVehicle: StateFlow<Vehicle?> = combine(repository.vehicles, _state) { all, state ->
        val id = state.selection?.tappedVehicleId ?: return@combine null
        all.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    val stations: StateFlow<List<PlainStop>> = repository.allStops

    val selectedRoute: StateFlow<LocalRoute?> = combine(repository.routeMap, _state) { routes, state ->
        state.selection?.let { routes[it.routeId] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

    init {
        viewModelScope.launch { repository.recoveryToken.drop(1).collect { retryFailedLoads() } }
    }

    fun selectVehicle(vehicle: Vehicle) {
        select(RouteSelection(vehicle))
        center(vehicle.coordinate)
    }

    fun selectFavorite(favorite: FavoriteRoute) {
        val live = repository.vehicles.value.firstOrNull { it.routeId == favorite.routeId }
        select(RouteSelection(favorite))
        // with no live vehicle the map fits to the shape once it loads
        live?.let { center(it.coordinate) }
    }

    /** "View on map" from a line detail: select the line with no bus chosen and
     *  fit the map to its whole polyline once the shape loads. */
    fun selectLine(route: LocalRoute) {
        select(RouteSelection(route), SheetAnchor.Peek)
        fitToShapeOnLoad = true
    }

    fun selectRoute(routeId: Int) {
        repository.route(routeId)?.let(::selectLine)
    }

    /** A bus picked in a station sheet: that bus, or its line when it just left the feed. */
    fun selectArrival(arrival: StopArrival, vehicles: List<Vehicle>) {
        val vehicle = vehicles.firstOrNull { it.id == arrival.vehicleId }
        if (vehicle != null) selectVehicle(vehicle) else selectRoute(arrival.routeId)
    }

    /** The sheet's stop view opened (centre and activate its pin) or closed
     *  (clear the pin and restore the pre-stop view: the tapped bus if there is
     *  one, otherwise the whole route). */
    fun focusStop(stop: PlainStopWithTime?) {
        if (stop?.stopId == focusedStop?.stopId) return
        _state.update { it.copy(focusedStopId = stop?.stopId) }
        focusedStop = stop
        reframeCurrentFocus()
    }

    /** The sheet settled at another anchor — the visible map strip changed
     *  size, so re-frame whatever is in focus for it. */
    fun sheetAnchorChanged(anchor: SheetAnchor) {
        val before = sheetCoverage
        sheetAnchor = anchor
        if (sheetCoverage != before && _state.value.selection != null) reframeCurrentFocus()
    }

    fun peekHeightChanged(heightDp: Float) {
        val before = sheetCoverage
        peekHeightDp = heightDp
        if (sheetCoverage != before && _state.value.selection != null) reframeCurrentFocus()
    }

    fun mapHeightChanged(heightDp: Float) {
        mapHeightDp = heightDp
    }

    /** Centre/fit the current focus for the visible strip: the viewed stop,
     *  else the tapped bus, else the whole route. */
    private fun reframeCurrentFocus() {
        val stop = focusedStop
        val vehicle = selectedVehicle.value
        when {
            stop != null -> center(Coordinate(stop.stopLat, stop.stopLon))
            vehicle != null -> center(vehicle.coordinate)
            else -> fitToActiveShape(_state.value.routeShapes)
        }
    }

    private fun fitToActiveShape(shapes: List<RouteShape>) {
        val active = (shapes.firstOrNull { it.isActive } ?: shapes.firstOrNull())?.coordinates
        fitRegion(active.orEmpty(), sheetCoverage)?.let {
            _region.value = it
            _shouldCenter.value = true
        }
    }

    /** The sheet toggled direction — highlight that polyline and draw its stops.
     *  Both are already loaded, so nothing is fetched. */
    fun selectDirection(direction: Int) {
        _state.update { current ->
            current.copy(
                routeShapes = current.routeShapes.map { it.copy(isActive = it.directionId == direction) },
                routeStops = current.directionStops[direction] ?: current.routeStops,
            )
        }
    }

    fun clearSelection() {
        loadJob?.cancel()
        focusedStop = null
        _state.value = MapUiState()
    }

    fun onRegionChange(region: MapRegion) {
        _region.value = region
    }

    fun onCenterHandled() {
        _shouldCenter.value = false
    }

    /**
     * One gentle zoom to the user per launch — only with a fix inside Cluj and no
     * active selection.
     */
    fun autoCenterOnUser(fix: Coordinate) {
        if (didAutoCenterOnUser || _state.value.selection != null || !isInCluj(fix)) return
        didAutoCenterOnUser = true
        _region.value = MapRegion(fix, AUTO_CENTER_SPAN, AUTO_CENTER_SPAN)
        _shouldCenter.value = true
    }

    // details loading

    /** The sheet opens at [anchor], so centring frames for its coverage from
     *  the first move instead of catching up once the sheet settles. A newly
     *  opened line starts at half; re-selecting the same line (another of its
     *  buses, an arrival on it) keeps the height the user chose. */
    private fun select(selection: RouteSelection, anchor: SheetAnchor? = null) {
        loadJob?.cancel()
        fitToShapeOnLoad = false
        focusedStop = null
        val opening = anchor ?: SheetAnchor.Half.takeIf { _state.value.selection?.routeId != selection.routeId }
        _state.value = MapUiState(selection = selection, isLoadingDetails = true)
        if (opening != null) {
            sheetAnchor = opening
            _sheetOpenRequests.trySend(opening)
        }
        scheduleFailed = false
        shapesFailed = false
        stopRoutesFailed = false
        loadJob = viewModelScope.launch {
            val schedule = launch { loadSchedule(selection) }
            loadDetails(selection)
            schedule.join()
            updateIfCurrent(selection) { it.copy(isLoadingDetails = false) }
            loadStopRoutes(selection)
        }
    }

    /** Recovery: rerun whatever the selected line failed to load, in place. A
     *  load still running is left to finish rather than restarted. */
    private fun retryFailedLoads() {
        val selection = _state.value.selection ?: return
        if (loadJob?.isActive == true) return
        val bundle = _state.value.bundle
        val failed = bundle == null || scheduleFailed || shapesFailed || stopRoutesFailed ||
            missingDirections(selection, bundle).isNotEmpty()
        if (!failed) return
        if (bundle == null) _state.update { it.copy(isLoadingDetails = true) }
        loadJob = viewModelScope.launch {
            coroutineScope {
                if (scheduleFailed) launch { loadSchedule(selection) }
                if (bundle == null) {
                    loadDetails(selection)
                } else {
                    if (shapesFailed) launch { reloadShapes(selection) }
                    loadOtherDirections(selection, bundle)
                }
            }
            updateIfCurrent(selection) { it.copy(isLoadingDetails = false) }
            loadStopRoutes(selection)
        }
    }

    /** A late result from a replaced selection never lands on the new one. */
    private fun updateIfCurrent(selection: RouteSelection, transform: (MapUiState) -> MapUiState) {
        _state.update { if (it.selection == selection) transform(it) else it }
    }

    /** Loads the line's timetable alongside the bundle, independently of it so it
     *  still loads when the bundle fails: the cached one first, then the current
     *  one. A failed fetch keeps the cached rows on screen and stays retryable. */
    private suspend fun loadSchedule(selection: RouteSelection) {
        if (_state.value.schedule.isEmpty()) {
            val cached = repository.cachedRouteSchedule(selection.shortName)
            updateIfCurrent(selection) { it.copy(schedule = cached) }
        }
        val rows = repository.fetchRouteSchedule(selection.shortName)
        if (_state.value.selection == selection) scheduleFailed = rows == null
        updateIfCurrent(selection) { it.copy(schedule = rows ?: it.schedule) }
    }

    private suspend fun loadDetails(selection: RouteSelection) {
        // shapeIds follow "{routeId}_{direction}" — a probe that skips the heavy
        // points payload only when BOTH directions are cached and fresh
        val includePoints = !repository.areShapesFresh(
            listOf("${selection.routeId}_0", "${selection.routeId}_1"),
        )

        var bundle = repository.fetchRouteBundle(selection.routeId, selection.tripId, includePoints) ?: return
        var shapes = resolveShapes(bundle)

        // the probe guessed wrong shapeIds: points were skipped but are not
        // cached either, so refetch once with points
        if (!includePoints && shapes.any { it.coordinates.isEmpty() }) {
            fetchWithShapes(selection)?.let {
                bundle = it
                shapes = resolveShapes(it)
            }
        }

        val activeDirection = bundle.activeTrip?.directionId
        updateIfCurrent(selection) { current ->
            current.copy(
                bundle = bundle,
                routeStops = bundle.stops,
                routeShapes = shapes,
                directionStops = if (activeDirection == null) {
                    current.directionStops
                } else {
                    current.directionStops + (activeDirection to bundle.stops)
                },
            )
        }

        val hasLiveVehicle = repository.vehicles.value.any { it.routeId == selection.routeId }
        if (fitToShapeOnLoad || (selection.tappedVehicleId == null && !hasLiveVehicle)) {
            fitToActiveShape(shapes)
            fitToShapeOnLoad = false
        }

        loadOtherDirections(selection, bundle)
    }

    /** The bundle again, with the points the cache doesn't have. A failure is
     *  remembered so recovery can still draw the polyline. */
    private suspend fun fetchWithShapes(selection: RouteSelection): RouteBundle? {
        val bundle = repository.fetchRouteBundle(selection.routeId, selection.tripId, includeShapes = true)
        if (_state.value.selection == selection) shapesFailed = bundle == null
        return bundle
    }

    /** Recovery: only the polylines, keeping the stops and the direction on show. */
    private suspend fun reloadShapes(selection: RouteSelection) {
        val shapes = resolveShapes(fetchWithShapes(selection) ?: return)
        updateIfCurrent(selection) { current ->
            val shown = current.routeShapes.firstOrNull { it.isActive }?.directionId
            current.copy(routeShapes = if (shown == null) shapes else shapes.map { it.copy(isActive = it.directionId == shown) })
        }
    }

    /** Route view only: the other directions' stops, so the sheet can page between them. */
    private fun missingDirections(selection: RouteSelection, bundle: RouteBundle) =
        if (selection.tappedVehicleId == null) {
            bundle.trips.filter { it.directionId !in _state.value.directionStops }
        } else {
            emptyList()
        }

    private suspend fun loadOtherDirections(selection: RouteSelection, bundle: RouteBundle) {
        missingDirections(selection, bundle).forEach { trip ->
            val other = repository.fetchRouteBundle(selection.routeId, trip.tripId, includeShapes = false)
                ?: return@forEach
            updateIfCurrent(selection) { it.copy(directionStops = it.directionStops + (trip.directionId to other.stops)) }
        }
    }

    /** Connecting lines per stop, loaded after the details so a slow lookup never
     *  holds up the timeline. */
    private suspend fun loadStopRoutes(selection: RouteSelection) {
        val stopIds = _state.value.directionStops.values.flatten().map { it.stopId }.distinct()
        if (stopIds.isEmpty()) return
        val connections = repository.fetchStopRoutes(stopIds)
        if (_state.value.selection == selection) stopRoutesFailed = connections == null
        if (connections != null) updateIfCurrent(selection) { it.copy(stopRoutes = connections) }
    }

    /** Each direction's coordinates from the bundle payload (caching it) or, when
     *  points were skipped, from the local cache. */
    private suspend fun resolveShapes(bundle: RouteBundle): List<RouteShape> {
        val activeTripId = bundle.activeTrip?.tripId
        return bundle.shapes.map { shape ->
            val coordinates = if (shape.points.isEmpty()) {
                repository.getCachedShape(shape.shapeId)
            } else {
                repository.cacheShape(shape.shapeId, shape.points)
            }
            RouteShape(coordinates, isActive = shape.tripId == activeTripId, directionId = shape.directionId)
        }
    }

    /** The centre shifts south so the target sits mid-way up the strip the
     *  sheet leaves visible. */
    private fun center(coordinate: Coordinate) {
        _region.value = MapRegion(
            center = Coordinate(coordinate.latitude - CENTER_SPAN * sheetCoverage / 2, coordinate.longitude),
            latitudeSpan = CENTER_SPAN,
            longitudeSpan = CENTER_SPAN,
        )
        _shouldCenter.value = true
    }
}

private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

/** Peek coverage before the map has been measured — a typical phone's share. */
private const val FALLBACK_PEEK_COVERAGE = 0.4
