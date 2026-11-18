package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.toStop
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.map.MapDestination
import com.mihaicrisan.busucluj.feature.map.MapViewModel
import com.mihaicrisan.busucluj.feature.map.RouteSelection
import com.mihaicrisan.busucluj.feature.map.routeKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.launch

/**
 * The map's one sheet: the screen on top of [path], a station or a line. A bus
 * in a station pushes its line, a stop on a line pushes its station; pushed
 * screens slide in from the end and slide back out when popped. Back pops one,
 * the X closes them all. A covered screen keeps its scroll and its data (a
 * line its timetable day, a station its lines), so coming back finds it as it was left.
 *
 * [path] is the last one with a screen in it, so a closing sheet keeps drawing it.
 */
@Composable
internal fun MapSheet(
    path: List<MapDestination>,
    viewModel: MapViewModel,
    graph: AppGraph,
    state: AnchoredSheetState,
    modifier: Modifier = Modifier,
) {
    val peekHeight by viewModel.peekHeight.collectAsStateWithLifecycle()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // the pill sits on the system bar, like a line's peek
    LaunchedEffect(bottomInset) { viewModel.stationPeekHeightChanged(StationPeekHeight + bottomInset) }

    val saved = rememberSaveableStateHolder()
    val kept = remember { mutableSetOf<String>() }
    val keys = path.indices.map { path.keyAt(it) }
    // a screen that left the path starts afresh the next time it opens
    LaunchedEffect(keys) {
        (kept - keys.toSet()).forEach(saved::removeState)
        kept.retainAll(keys.toSet())
        kept.addAll(keys)
    }

    // collected here, not per screen, so a screen's marks are right from its first frame
    val lines = remember(graph) { graph.database.favoriteRouteDao() }
    val starredLines by remember(lines) { lines.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val starredStations by graph.favoriteStations.stations.collectAsStateWithLifecycle(emptyList())
    val stationLines = rememberStationLines(path, graph.repository::stationLines)
    ReportTopStationLines(path, stationLines, viewModel)

    AnchoredSheet(state = state, peekHeight = peekHeight, modifier = modifier) {
        AnimatedContent(
            targetState = path,
            modifier = Modifier.fillMaxSize(),
            contentKey = { it.keyAt(it.lastIndex) },
            transitionSpec = { slide() },
            label = "map sheet",
        ) { shown ->
            val depth = shown.lastIndex
            saved.SaveableStateProvider(shown.keyAt(depth)) {
                // opaque, so a screen sliding over another hides it
                Box(Modifier.fillMaxSize().background(Busu.colors.screen)) {
                    val onBack = if (depth > 0) viewModel::pop else null
                    when (val screen = shown[depth]) {
                        is MapDestination.Station -> StationScreen(
                            stop = screen.stop,
                            // taken as the screen first shows, so one sliding out after its pop keeps its rows
                            lines = remember { stationLines.getValue(screen.stop.stopId) }.value,
                            isFavorite = starredStations.any { it.stopId == screen.stop.stopId },
                            viewModel = viewModel,
                            graph = graph,
                            state = state,
                            bottomInset = bottomInset,
                            onBack = onBack,
                        )
                        is MapDestination.Line -> LineScreen(
                            line = screen.selection,
                            isFavorite = starredLines.any { it.routeId == screen.selection.routeId },
                            favorites = lines,
                            viewModel = viewModel,
                            graph = graph,
                            state = state,
                            bottomInset = bottomInset,
                            onBack = onBack,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Each station in [path] follows its lines from the moment it opens until it
 * leaves the path, covered or not, while the app is in front. Coming back to a
 * covered station, or to the app, keeps its rows on screen until the feed
 * answers again: no skeletons, and the list's scroll lands on the same rows.
 */
@Composable
private fun rememberStationLines(
    path: List<MapDestination>,
    linesFor: (Int) -> Flow<List<StationLine>?>,
): Map<Int, State<List<StationLine>?>> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return path.mapNotNull { it.station?.stopId }.distinct().associateWith { stopId ->
        key(stopId) {
            val lines = remember { mutableStateOf<List<StationLine>?>(null) }
            LaunchedEffect(lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    linesFor(stopId).dropWhile { it == null && lines.value != null }.collect { lines.value = it }
                }
            }
            lines
        }
    }
}

/** The station on top tells the map which lines to draw faintly under it, none
 *  while Settings has them off. A covered station, or one in the background,
 *  has nothing new to say. */
@Composable
private fun ReportTopStationLines(
    path: List<MapDestination>,
    stationLines: Map<Int, State<List<StationLine>?>>,
    viewModel: MapViewModel,
) {
    // collected while a line is on top too, and unknown until read: coming back to the
    // station must not report "off" for a frame and drop its lines
    val linesOnMap by rememberUserSettings().stationLinesOnMap.collectAsStateWithLifecycle<Boolean?>(null)
    val top = path.lastOrNull()?.station ?: return
    val on = linesOnMap ?: return
    val keys = stationLines[top.stopId]?.value?.let { if (on) it.routeKeys() else emptySet() }
    LaunchedEffect(top.stopId, keys) { keys?.let { viewModel.stationLinesChanged(top.stopId, it) } }
}

/** A screen's key: the same screen at another depth is another screen, with its own saved state. */
private fun List<MapDestination>.keyAt(depth: Int) = "$depth:${this[depth].screenId}"

/** Push slides the new screen in from the end over the old; pop slides the top one back out. */
private fun AnimatedContentTransitionScope<List<MapDestination>>.slide(): ContentTransform {
    val spec: FiniteAnimationSpec<IntOffset> = DS.Motion.snappy()
    val isPop = targetState.size < initialState.size
    val transform = if (isPop) {
        slideInHorizontally(spec) { -it / PARALLAX } togetherWith slideOutHorizontally(spec) { it }
    } else {
        slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / PARALLAX }
    }
    // the screen in front is the one moving the whole width; the sheet's size never changes
    transform.targetContentZIndex = if (isPop) -1f else 1f
    return transform.using(null)
}

/** How far the screen behind travels, as a share of the width. */
private const val PARALLAX = 4

@Composable
private fun StationScreen(
    stop: PlainStop,
    lines: List<StationLine>?,
    isFavorite: Boolean,
    viewModel: MapViewModel,
    graph: AppGraph,
    state: AnchoredSheetState,
    bottomInset: Dp,
    onBack: (() -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    StationSheet(
        stationName = stop.stopName,
        stopId = stop.stopId,
        lines = lines,
        isFavorite = isFavorite,
        onToggleFavorite = { scope.launch { graph.favoriteStations.toggle(stop.stopId, stop.stopName) } },
        onArrivalPicked = viewModel::selectArrival,
        onRetry = { graph.repository.retryStation(stop.stopId) },
        onBack = onBack,
        onClose = viewModel::close,
        rise = state,
        bottomInset = bottomInset,
    )
}

/** `RouteSheet` over the details the map loaded for [line]: its own while on
 *  top, the ones it was left with while sliding under another screen. */
@Composable
private fun LineScreen(
    line: RouteSelection,
    isFavorite: Boolean,
    favorites: FavoriteRouteDao,
    viewModel: MapViewModel,
    graph: AppGraph,
    state: AnchoredSheetState,
    bottomInset: Dp,
    onBack: (() -> Unit)?,
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val vehicles by graph.repository.vehicles.collectAsStateWithLifecycle()
    val details = uiState.details(line)
    val scope = rememberCoroutineScope()
    RouteSheet(
        selection = RouteSheetSelection(line.routeId, line.shortName, line.routeType),
        bundle = details.bundle,
        route = graph.repository.route(line.routeId),
        vehicle = line.tappedVehicleId?.let { id -> vehicles.firstOrNull { it.id == id } },
        directionStops = details.directionStops,
        stopRoutes = details.stopRoutes,
        schedule = details.schedule,
        isLoading = details.isLoading,
        isFavorite = isFavorite,
        initialDirection = details.direction ?: 0,
        onToggleFavorite = {
            val favorite = FavoriteRoute(
                routeId = line.routeId,
                shortName = line.shortName,
                routeColor = line.routeColorHex,
                routeType = line.routeType,
                shapeId = details.bundle?.activeTrip?.shapeId,
                addedAt = System.currentTimeMillis(),
            )
            scope.launch { favorites.toggle(favorite, isFavorite = isFavorite) }
        },
        onBack = onBack,
        onClose = viewModel::close,
        onSelectConnectingRoute = viewModel::pushLine,
        onSelectStop = { viewModel.pushStation(it.toStop()) },
        onDirectionChange = viewModel::selectDirection,
        rise = state,
        bottomInset = bottomInset,
        onPeekHeightChange = viewModel::linePeekHeightChanged,
    )
}
