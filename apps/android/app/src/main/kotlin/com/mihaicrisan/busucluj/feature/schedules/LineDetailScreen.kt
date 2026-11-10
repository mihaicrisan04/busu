package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.data.LoadState
import com.mihaicrisan.busucluj.data.SharedLoad
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.feature.map.sheet.RoutePresentation
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheet
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class LineDetailState(
    val bundle: RouteBundle? = null,
    val directionStops: Map<Int, List<PlainStopWithTime>> = emptyMap(),
    val stopRoutes: Map<Int, List<ConnectingRoute>> = emptyMap(),
    val schedule: List<PlainSchedule> = emptyList(),
    val isLoading: Boolean = true,
)

/**
 * Loads what the full-screen line detail needs — both directions' stops, the
 * timetable, and each stop's connecting lines. No shapes: there is no map here.
 * Each pass fetches only what is still missing, and passes run in [scope], so a
 * recovery that restarts the screen's effect joins the one in flight.
 */
class LineDetailLoader(
    private val routeId: Int,
    private val shortName: String,
    private val repository: TransitDataRepository,
    scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(LineDetailState())
    val state: StateFlow<LineDetailState> = _state.asStateFlow()

    private val pass = SharedLoad(scope)
    private var hasFreshSchedule = false

    /** Runs on open and on every recovery, until one pass has loaded everything. */
    suspend fun load() {
        if (pass.state.value != LoadState.LOADED) pass.run(::loadMissing)
    }

    private suspend fun loadMissing(): Boolean = coroutineScope {
        // timetable and stops load side by side, the cached timetable showing meanwhile
        val pendingSchedule = if (hasFreshSchedule) null else async { repository.fetchRouteSchedule(shortName) }
        if (_state.value.schedule.isEmpty()) {
            val cached = repository.cachedRouteSchedule(shortName)
            _state.update { it.copy(schedule = cached) }
        }
        val bundle = _state.value.bundle ?: repository.fetchRouteBundle(routeId, includeShapes = false)
        val schedule = pendingSchedule?.await()
        if (schedule != null) hasFreshSchedule = true
        val activeDirection = bundle?.activeTrip?.directionId
        _state.update {
            it.copy(
                bundle = bundle,
                schedule = schedule ?: it.schedule,
                directionStops = if (bundle != null && activeDirection != null && activeDirection !in it.directionStops) {
                    it.directionStops + (activeDirection to bundle.stops)
                } else {
                    it.directionStops
                },
                isLoading = false,
            )
        }
        if (bundle == null) return@coroutineScope false

        // preload the other directions so the header flips between them instantly
        bundle.trips
            .distinctBy { it.directionId }
            .filter { it.directionId !in _state.value.directionStops }
            .forEach { trip ->
                repository.fetchRouteBundle(routeId, trip.tripId, includeShapes = false)?.let { other ->
                    _state.update { it.copy(directionStops = it.directionStops + (trip.directionId to other.stops)) }
                }
            }
        val directionStops = _state.value.directionStops
        val stopRoutes = repository.fetchStopRoutes(directionStops.values.flatten().map { it.stopId }.distinct())
            ?: return@coroutineScope false
        _state.update { it.copy(stopRoutes = stopRoutes) }
        hasFreshSchedule && bundle.trips.all { it.directionId in directionStops }
    }
}

@Composable
fun rememberLineDetailState(
    routeId: Int,
    shortName: String,
    repository: TransitDataRepository,
): LineDetailState {
    val scope = rememberCoroutineScope()
    val loader = remember(routeId) { LineDetailLoader(routeId, shortName, repository, scope) }
    val recoveryToken by repository.recoveryToken.collectAsStateWithLifecycle()
    LaunchedEffect(loader, recoveryToken) { loader.load() }
    return loader.state.collectAsStateWithLifecycle().value
}

/**
 * Full-screen line detail for the schedules tab — the same [RouteSheet] a bus tap
 * raises on the map, presented from [RoutePresentation.Schedules] so it can
 * offer a way to the map. Opens on the direction the schedules row was showing. There is
 * no map here, so a tapped approaching bus drills into its own line instead of
 * moving the camera.
 */
@Composable
fun LineDetailScreen(
    route: LocalRoute,
    initialDirection: Int,
    repository: TransitDataRepository,
    isFavorite: Boolean,
    onToggleFavorite: (shapeId: String?) -> Unit,
    onSelectRoute: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onShowMap: (() -> Unit)? = null,
) {
    val state = rememberLineDetailState(route.routeId, route.shortName, repository)
    RouteSheet(
        selection = RouteSheetSelection(route.routeId, route.shortName, route.routeType),
        presentation = RoutePresentation.Schedules,
        bundle = state.bundle,
        route = route,
        vehicle = null,
        directionStops = state.directionStops,
        stopRoutes = state.stopRoutes,
        schedule = state.schedule,
        isLoading = state.isLoading,
        isFavorite = isFavorite,
        initialDirection = initialDirection,
        arrivalsFor = repository::stopArrivals,
        onToggleFavorite = { onToggleFavorite(state.bundle?.activeTrip?.shapeId) },
        onClose = onClose,
        onSelectConnectingRoute = onSelectRoute,
        onFocusStop = {},
        onSelectArrival = { onSelectRoute(it.routeId) },
        onDirectionChange = {},
        onShowMap = onShowMap,
        // RouteSheet paints no background of its own (on the map it sits in a
        // sheet); presented full-screen it has to cover the list beneath it
        modifier = modifier.fillMaxSize().testTag("line_detail").background(Busu.colors.screen).statusBarsPadding(),
    )
}
