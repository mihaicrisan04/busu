package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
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
 */
@Composable
fun rememberLineDetailState(
    routeId: Int,
    shortName: String,
    repository: TransitDataRepository,
): LineDetailState {
    val flow = remember(routeId) { MutableStateFlow(LineDetailState()) }
    val state by flow.collectAsStateWithLifecycle()

    LaunchedEffect(routeId) {
        // timetable and stops load side by side
        val pendingSchedule = async { repository.fetchRouteSchedule(shortName) }
        val bundle = repository.fetchRouteBundle(routeId, includeShapes = false)
        val schedule = pendingSchedule.await()
        val activeDirection = bundle?.activeTrip?.directionId
        flow.update {
            it.copy(
                bundle = bundle,
                schedule = schedule,
                directionStops = if (bundle != null && activeDirection != null) {
                    mapOf(activeDirection to bundle.stops)
                } else {
                    it.directionStops
                },
                isLoading = false,
            )
        }
        // preload the other directions so the header flips between them instantly
        bundle?.trips.orEmpty()
            .distinctBy { it.directionId }
            .filter { it.directionId !in flow.value.directionStops }
            .forEach { trip ->
                repository.fetchRouteBundle(routeId, trip.tripId, includeShapes = false)?.let { other ->
                    flow.update { it.copy(directionStops = it.directionStops + (trip.directionId to other.stops)) }
                }
            }
        val stopIds = flow.value.directionStops.values.flatten().map { it.stopId }.distinct()
        val stopRoutes = repository.fetchStopRoutes(stopIds)
        flow.update { it.copy(stopRoutes = stopRoutes) }
    }
    return state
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
        modifier = modifier.fillMaxSize().background(Busu.colors.screen).statusBarsPadding(),
    )
}
