package com.mihaicrisan.busucluj.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.devtools.WhatsNewDebug
import com.mihaicrisan.busucluj.feature.map.MapScreen
import com.mihaicrisan.busucluj.feature.map.MapViewModel
import com.mihaicrisan.busucluj.feature.map.RouteSelection
import com.mihaicrisan.busucluj.feature.map.sheet.AnchoredSheet
import com.mihaicrisan.busucluj.feature.map.sheet.AnchoredSheetState
import com.mihaicrisan.busucluj.feature.map.sheet.RoutePresentation
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheet
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetPeekHeight
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetSelection
import com.mihaicrisan.busucluj.feature.map.sheet.StationSheet
import com.mihaicrisan.busucluj.feature.map.sheet.rememberAnchoredSheetState
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.schedules.SchedulesScreen
import com.mihaicrisan.busucluj.feature.search.SearchScreen
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.rememberLiveStatus
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewSheet
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private enum class AppTab { Map, Schedules, Search }

/** The station sheet slides out before the picked arrival becomes a selection. */
private const val SHEET_HANDOFF_DELAY_MS = 250L

@Composable
fun AppTabHost(
    graph: AppGraph,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Settings or onboarding is drawn over the tabs. */
    isCovered: Boolean = false,
    /** A station tapped on its widget: it opens over Schedules, where starred stations live. */
    stationToOpen: FavoriteStation? = null,
    onStationOpened: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(AppTab.Map) }
    val favorites = remember(graph) { graph.database.favoriteRouteDao() }
    val mapViewModel: MapViewModel = viewModel(
        factory = viewModelFactory { initializer { MapViewModel(graph.repository) } },
    )

    val showOnMap: (LocalRoute) -> Unit = { route ->
        mapViewModel.selectLine(route)
        tab = AppTab.Map
    }
    // a station opened from Favorites or Search; a bus picked in it is shown on
    // the map once the sheet has gone
    var tabStation by remember { mutableStateOf<Pair<PlainStop, AnalyticsEvent.StopViewOrigin>?>(null) }
    val scope = rememberCoroutineScope()
    val showArrival: (StopArrival) -> Unit = { arrival ->
        tabStation = null
        scope.launch {
            delay(SHEET_HANDOFF_DELAY_MS)
            mapViewModel.selectArrival(arrival, graph.repository.vehicles.value)
            tab = AppTab.Map
        }
    }

    // the sheet outlives the map tab so leaving and coming back keeps its detent;
    // it opens where each selection asks and its settled anchor re-frames the map
    val routeSheetState = rememberAnchoredSheetState()
    LaunchedEffect(mapViewModel) {
        mapViewModel.sheetOpenRequests.collect(routeSheetState::moveTo)
    }
    LaunchedEffect(routeSheetState) {
        snapshotFlow { routeSheetState.currentAnchor }.drop(1).collect(mapViewModel::sheetAnchorChanged)
    }

    // the route sheet takes the bottom edge while it is up: the bar slides away
    // with it and comes back as soon as the sheet starts to leave
    var routeSheetUp by remember { mutableStateOf(false) }
    var navBarHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    // canonical bottom-nav back behavior: secondary tabs funnel through the
    // start tab before the system takes over
    BackHandler(enabled = tab != AppTab.Map) { tab = AppTab.Map }
    // a station asked for while switching tabs waits for the switch, which closes any other
    var stationAfterSwitch by remember { mutableStateOf<PlainStop?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow { tab }.drop(1).collect {
            tabStation = stationAfterSwitch?.let { stop -> stop to AnalyticsEvent.StopViewOrigin.Widget }
            stationAfterSwitch = null
            Telemetry.track(AnalyticsEvent.TabViewed(it.name.lowercase()))
        }
    }
    LaunchedEffect(stationToOpen) {
        val stop = stationToOpen?.toStop(graph.repository.allStops.value) ?: return@LaunchedEffect
        if (tab == AppTab.Schedules) {
            tabStation = stop to AnalyticsEvent.StopViewOrigin.Widget
        } else {
            stationAfterSwitch = stop
            tab = AppTab.Schedules
        }
        onStationOpened()
    }

    // tabs draw under the status bar (the map goes edge to edge); each screen
    // insets its own top content
    CompositionLocalProvider(LocalLiveStatus provides rememberLiveStatus(graph.repository)) {
        Scaffold(
            modifier = modifier,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                AnimatedVisibility(
                    visible = !(tab == AppTab.Map && routeSheetUp),
                    enter = slideInVertically(DS.Motion.snappy()) { it },
                    exit = slideOutVertically(DS.Motion.snappy()) { it },
                ) {
                    NavigationBar(
                        containerColor = Busu.colors.screen,
                        tonalElevation = 0.dp,
                        modifier = Modifier.onSizeChanged { navBarHeight = with(density) { it.height.toDp() } },
                    ) {
                        TabItem(AppTab.Map, AppIcons.Map, R.string.tab_map, tab) { tab = it }
                        TabItem(AppTab.Schedules, BusuIcons.Clock, R.string.tab_schedules, tab) { tab = it }
                        TabItem(AppTab.Search, BusuIcons.Search, R.string.tab_search, tab) { tab = it }
                    }
                }
            },
        ) { padding ->
            // the map runs under the bar, so neither it nor its logo resizes as
            // the bar comes and goes
            val tabPadding = if (tab == AppTab.Map) PaddingValues() else padding
            // consumed, so a screen padding for the keyboard only adds what the bar doesn't already cover
            Box(Modifier.fillMaxSize().padding(tabPadding).consumeWindowInsets(tabPadding)) {
                when (tab) {
                    AppTab.Map -> MapTab(
                        viewModel = mapViewModel,
                        graph = graph,
                        favoritesDao = favorites,
                        routeSheetState = routeSheetState,
                        onOpenSettings = onOpenSettings,
                        isCovered = isCovered,
                        navBarHeight = navBarHeight,
                        onRouteSheetUpChange = { routeSheetUp = it },
                    )
                    AppTab.Schedules -> SchedulesScreen(
                        repository = graph.repository,
                        favorites = favorites,
                        favoriteStations = graph.favoriteStations,
                        onShowMap = showOnMap,
                        onOpenStation = { favorite ->
                            tabStation = favorite.toStop(graph.repository.allStops.value) to
                                AnalyticsEvent.StopViewOrigin.Favorites
                        },
                    )
                    AppTab.Search -> SearchScreen(
                        repository = graph.repository,
                        favorites = favorites,
                        favoriteStations = graph.favoriteStations,
                        onShowMap = showOnMap,
                        onOpenStation = { tabStation = it to AnalyticsEvent.StopViewOrigin.Search },
                    )
                }
                if (tab != AppTab.Map) {
                    BackHandler(enabled = tabStation != null) { tabStation = null }
                    StationSheetLayer(
                        station = tabStation?.first,
                        origin = tabStation?.second ?: AnalyticsEvent.StopViewOrigin.Favorites,
                        graph = graph,
                        onArrivalPicked = showArrival,
                        onClose = { tabStation = null },
                    )
                }
            }
        }
    }
}

@Composable
private fun MapTab(
    viewModel: MapViewModel,
    graph: AppGraph,
    favoritesDao: FavoriteRouteDao,
    routeSheetState: AnchoredSheetState,
    onOpenSettings: () -> Unit,
    isCovered: Boolean,
    navBarHeight: Dp,
    onRouteSheetUpChange: (Boolean) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedRoute by viewModel.selectedRoute.collectAsStateWithLifecycle()
    val selectedVehicle by viewModel.selectedVehicle.collectAsStateWithLifecycle()
    val favorites by remember(favoritesDao) { favoritesDao.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var station by remember { mutableStateOf<PlainStop?>(null) }
    var pendingArrival by remember { mutableStateOf<StopArrival?>(null) }
    var showLocationAlert by remember { mutableStateOf(false) }
    var routePeekHeight by remember { mutableStateOf(RouteSheetPeekHeight) }
    val selection = state.selection
    val whatsNew by WhatsNewStore.presented.collectAsStateWithLifecycle()
    val gateChecking by graph.appGate.isChecking.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    // What's New waits for a calm map: nothing over it, no sheet, alert or status check
    val isSettledForWhatsNew = !isCovered && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && selection == null &&
        station == null && !showLocationAlert && !gateChecking
    LaunchedEffect(isSettledForWhatsNew) {
        if (!isSettledForWhatsNew) return@LaunchedEffect
        delay(WhatsNewDebug.tuning.value.showDelayMillis.toLong())
        WhatsNewStore.presentPending()
    }

    // back closes the topmost sheet; the route sheet's own handler pops its
    // in-place stop detail first because it registers later
    BackHandler(enabled = station != null || selection != null) {
        if (station != null) station = null else viewModel.clearSelection()
    }

    val routeSheetUp = selection != null && station == null
    val latestRouteSheetUpChange by rememberUpdatedState(onRouteSheetUpChange)
    LaunchedEffect(routeSheetUp) { latestRouteSheetUpChange(routeSheetUp) }
    DisposableEffect(Unit) { onDispose { latestRouteSheetUpChange(false) } }

    Box(Modifier.fillMaxSize()) {
        MapScreen(
            viewModel = viewModel,
            isCovered = isCovered || whatsNew != null,
            ornamentsBottomInset = navBarHeight,
            onShowStationSheet = { station = it },
            openStationId = station?.stopId,
            onOpenSettings = onOpenSettings,
            onLocationDenied = { showLocationAlert = true },
        )

        // route sheet — visibility keys off the view model's selection, exactly
        // like iOS; keep the last selection alive so the exit slide has content
        var lastSelection by remember { mutableStateOf<RouteSelection?>(null) }
        if (selection != null) lastSelection = selection

        AnimatedVisibility(
            visible = routeSheetUp,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val sel = lastSelection ?: return@AnimatedVisibility
            AnchoredSheet(state = routeSheetState, peekHeight = routePeekHeight) {
                RouteSheet(
                    selection = RouteSheetSelection(sel.routeId, sel.shortName, sel.routeType),
                    presentation = RoutePresentation.Map,
                    bundle = state.bundle,
                    route = selectedRoute,
                    vehicle = selectedVehicle,
                    directionStops = state.directionStops,
                    stopRoutes = state.stopRoutes,
                    schedule = state.schedule,
                    isLoading = state.isLoadingDetails,
                    isFavorite = favorites.any { it.routeId == sel.routeId },
                    initialDirection = state.activeDirection,
                    linesFor = graph.repository::stationLines,
                    onToggleFavorite = {
                        val favorite = FavoriteRoute(
                            routeId = sel.routeId,
                            shortName = sel.shortName,
                            routeColor = sel.routeColorHex,
                            routeType = sel.routeType,
                            shapeId = state.bundle?.activeTrip?.shapeId,
                            addedAt = System.currentTimeMillis(),
                        )
                        scope.launch { favoritesDao.toggle(favorite, isFavorite = favorites.any { it.routeId == sel.routeId }) }
                    },
                    onClose = viewModel::clearSelection,
                    onSelectConnectingRoute = viewModel::selectRoute,
                    onFocusStop = viewModel::focusStop,
                    onSelectArrival = { pendingArrival = it },
                    onDirectionChange = viewModel::selectDirection,
                    rise = routeSheetState,
                    bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                    onPeekHeightChange = {
                        routePeekHeight = it
                        viewModel.peekHeightChanged(it.value)
                    },
                )
            }
        }

        // station sheet; picking an arrival stashes it and only becomes a
        // selection after this sheet is gone, so the two sheets never fight.
        // It keeps the bar under it
        StationSheetLayer(
            station = station,
            origin = AnalyticsEvent.StopViewOrigin.MapStation,
            graph = graph,
            onArrivalPicked = { arrival ->
                pendingArrival = arrival
                station = null
            },
            onClose = { station = null },
            modifier = Modifier.padding(bottom = navBarHeight),
        )

        LaunchedEffect(pendingArrival, station) {
            val arrival = pendingArrival ?: return@LaunchedEffect
            if (station != null) return@LaunchedEffect
            delay(SHEET_HANDOFF_DELAY_MS)
            viewModel.selectArrival(arrival, graph.repository.vehicles.value)
            pendingArrival = null
        }

        whatsNew?.let { WhatsNewSheet(it, onDismiss = WhatsNewStore::dismiss) }

        if (showLocationAlert) {
            AlertDialog(
                onDismissRequest = { showLocationAlert = false },
                title = { Text(stringResource(R.string.location_denied_title)) },
                text = { Text(stringResource(R.string.location_denied_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        showLocationAlert = false
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }) { Text(stringResource(R.string.location_denied_open_settings)) }
                },
                dismissButton = {
                    TextButton(onClick = { showLocationAlert = false }) {
                        Text(stringResource(R.string.location_denied_cancel))
                    }
                },
            )
        }
    }
}

/** A station's sheet, sliding up over whatever is beneath while [station] is set. */
@Composable
private fun BoxScope.StationSheetLayer(
    station: PlainStop?,
    origin: AnalyticsEvent.StopViewOrigin,
    graph: AppGraph,
    onArrivalPicked: (StopArrival) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // keep the last station alive so the exit slide has content
    var lastStation by remember { mutableStateOf<PlainStop?>(null) }
    if (station != null) lastStation = station
    val starred by graph.favoriteStations.stations.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    AnimatedVisibility(
        visible = station != null,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier.align(Alignment.BottomCenter),
    ) {
        val stop = lastStation ?: return@AnimatedVisibility
        AnchoredSheet(state = rememberAnchoredSheetState()) {
            StationSheet(
                stationName = stop.stopName,
                stopId = stop.stopId,
                linesFor = graph.repository::stationLines,
                isFavorite = starred.any { it.stopId == stop.stopId },
                onToggleFavorite = { scope.launch { graph.favoriteStations.toggle(stop.stopId, stop.stopName) } },
                onArrivalPicked = onArrivalPicked,
                onClose = onClose,
                origin = origin,
            )
        }
    }
}

/** A starred station's stop: the loaded one, or one made from what the favourite kept. */
private fun FavoriteStation.toStop(stops: List<PlainStop>): PlainStop =
    stops.firstOrNull { it.stopId == stopId } ?: PlainStop(id = "", stopId = stopId, stopName = name, stopLat = 0.0, stopLon = 0.0)

@Composable
private fun RowScope.TabItem(
    tab: AppTab,
    icon: ImageVector,
    @StringRes label: Int,
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    NavigationBarItem(
        selected = selected == tab,
        onClick = { onSelect(tab) },
        icon = { Icon(icon, contentDescription = null) },
        label = { Text(stringResource(label)) },
        // the selected tab in the brand purple, not Material's stock lavender
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.primary,
            selectedTextColor = MaterialTheme.colorScheme.primary,
            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
        ),
    )
}
