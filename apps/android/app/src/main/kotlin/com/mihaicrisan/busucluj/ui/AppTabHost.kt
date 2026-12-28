package com.mihaicrisan.busucluj.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.mihaicrisan.busucluj.StationToOpen
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.data.prefs.UserSettings
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.feature.status.LockScreenAnnouncement
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatches
import com.mihaicrisan.busucluj.plus.PlusStore
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.devtools.WhatsNewDebug
import com.mihaicrisan.busucluj.feature.map.MapScreen
import com.mihaicrisan.busucluj.feature.map.MapViewModel
import com.mihaicrisan.busucluj.feature.map.sheet.AnchoredSheetState
import com.mihaicrisan.busucluj.feature.map.sheet.MapSheet
import com.mihaicrisan.busucluj.feature.map.sheet.rememberAnchoredSheetState
import com.mihaicrisan.busucluj.design.BusuIcons
import com.mihaicrisan.busucluj.feature.schedules.SchedulesScreen
import com.mihaicrisan.busucluj.feature.search.SearchMode
import com.mihaicrisan.busucluj.feature.search.SearchScreen
import com.mihaicrisan.busucluj.data.LocalLiveStatus
import com.mihaicrisan.busucluj.data.rememberLiveStatus
import com.mihaicrisan.busucluj.feature.tips.LocalTipsCovered
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewSheet
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

private enum class AppTab { Map, Schedules, Search }

@Composable
fun AppTabHost(
    graph: AppGraph,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** Settings or onboarding is drawn over the tabs. */
    isCovered: Boolean = false,
    /** A station tapped on its widget or live notification: it opens on the map once the stops load. */
    stationToOpen: StationToOpen? = null,
    onStationOpened: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(AppTab.Map) }
    val favorites = remember(graph) { graph.database.favoriteRouteDao() }
    val context = LocalContext.current.applicationContext
    val settings = rememberUserSettings()
    val mapViewModel: MapViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                MapViewModel(
                    repository = graph.repository,
                    linesOnMap = settings.stationLinesOnMap.flow,
                    openOnLockScreen = { stop -> openOnLockScreen(context, settings, graph.plus, stop) },
                )
            }
        },
    )

    // everything opens on the map
    val showLine: (LocalRoute, Int?, AnalyticsEvent.LineViewOrigin) -> Unit = { route, direction, origin ->
        mapViewModel.openLine(route, origin, direction)
        tab = AppTab.Map
    }
    val showStation: (PlainStop, AnalyticsEvent.StopViewOrigin) -> Unit = { stop, origin ->
        mapViewModel.openStation(stop, origin)
        tab = AppTab.Map
    }
    val tabStates = rememberSaveableStateHolder()
    var searchMode by remember { mutableStateOf<SearchMode?>(null) }
    // a count rather than a flag, so every tap is new; not saved, so none replays
    var searchRetaps by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        AppRequests.stationSearch.collect {
            searchMode = SearchMode.Stations
            tab = AppTab.Search
        }
    }

    // the sheet outlives the map tab so leaving and coming back keeps its detent;
    // it opens where each selection asks and its settled anchor re-frames the map
    val routeSheetState = rememberAnchoredSheetState()
    LaunchedEffect(mapViewModel) {
        mapViewModel.sheetOpenRequests.collect {
            if (it.animated) routeSheetState.moveTo(it.anchor) else routeSheetState.snapTo(it.anchor)
        }
    }
    LaunchedEffect(routeSheetState) {
        snapshotFlow { routeSheetState.currentAnchor }.drop(1).collect(mapViewModel::sheetAnchorChanged)
    }

    // the map's sheet takes the bottom edge while it is up: the bar slides away
    // with it and comes back as soon as the sheet starts to leave
    var mapSheetUp by remember { mutableStateOf(false) }
    var navBarHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    // canonical bottom-nav back behavior: secondary tabs funnel through the
    // start tab before the system takes over
    BackHandler(enabled = tab != AppTab.Map) { tab = AppTab.Map }
    LaunchedEffect(Unit) {
        snapshotFlow { tab }.drop(1).collect { Telemetry.track(AnalyticsEvent.TabViewed(it.name.lowercase())) }
    }
    LaunchedEffect(stationToOpen) {
        val (stopId, origin) = stationToOpen ?: return@LaunchedEffect
        tab = AppTab.Map
        // it opens, centred, once the stops hold it: on a cold start the saved ones, for a new station the refreshed ones
        launch { graph.repository.refreshStopsIfMissing(stopId) }
        val stop = graph.repository.allStops.mapNotNull { stops -> stops.firstOrNull { it.stopId == stopId } }.first()
        showStation(stop, origin)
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
                    visible = !(tab == AppTab.Map && mapSheetUp),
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
                        TabItem(AppTab.Search, BusuIcons.Search, R.string.tab_search, tab) {
                            if (tab == AppTab.Search) searchRetaps++
                            tab = it
                        }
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
                        sheetState = routeSheetState,
                        onOpenSettings = onOpenSettings,
                        isCovered = isCovered,
                        navBarHeight = navBarHeight,
                        onSheetUpChange = { mapSheetUp = it },
                    )
                    // Schedules and Search keep their state for the way back; the map's lives in its
                    // view model, and Mapbox's saved camera would land over what was opened meanwhile
                    AppTab.Schedules -> tabStates.SaveableStateProvider(tab) {
                        CompositionLocalProvider(LocalTipsCovered provides isCovered) {
                            SchedulesScreen(
                                repository = graph.repository,
                                favorites = favorites,
                                favoriteStations = graph.favoriteStations,
                                onShowLine = { route, direction -> showLine(route, direction, AnalyticsEvent.LineViewOrigin.Schedules) },
                                onShowStation = { favorite ->
                                    showStation(favorite.toStop(graph.repository.allStops.value), AnalyticsEvent.StopViewOrigin.Favorites)
                                },
                            )
                        }
                    }
                    AppTab.Search -> tabStates.SaveableStateProvider(tab) {
                        SearchScreen(
                            repository = graph.repository,
                            favorites = favorites,
                            favoriteStations = graph.favoriteStations,
                            onShowLine = { showLine(it, null, AnalyticsEvent.LineViewOrigin.Search) },
                            onShowStation = { showStation(it, AnalyticsEvent.StopViewOrigin.Search) },
                            requestedMode = searchMode,
                            onModeRequestHandled = { searchMode = null },
                            retaps = searchRetaps,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MapTab(
    viewModel: MapViewModel,
    graph: AppGraph,
    sheetState: AnchoredSheetState,
    onOpenSettings: () -> Unit,
    isCovered: Boolean,
    navBarHeight: Dp,
    onSheetUpChange: (Boolean) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showLocationAlert by remember { mutableStateOf(false) }
    val whatsNew by WhatsNewStore.presented.collectAsStateWithLifecycle()
    val plusAccess by graph.plus.access.collectAsStateWithLifecycle()
    val gateChecking by graph.appGate.isChecking.collectAsStateWithLifecycle()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    // What's New waits for a calm map: nothing over it, no sheet, alert or status check
    val isSettledForWhatsNew = !isCovered && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && state.path.isEmpty() &&
        !showLocationAlert && !gateChecking
    LaunchedEffect(isSettledForWhatsNew) {
        if (!isSettledForWhatsNew) return@LaunchedEffect
        delay(WhatsNewDebug.tuning.value.showDelayMillis.toLong())
        graph.plus.entitled.first() // the saved purchase is in, so a buyer never reads the gift's copy
        WhatsNewStore.presentPending()
    }

    // back pops the sheet's top screen; at the root it closes the sheet
    BackHandler(enabled = state.path.isNotEmpty(), onBack = viewModel::pop)

    val sheetUp = state.path.isNotEmpty()
    val latestSheetUpChange by rememberUpdatedState(onSheetUpChange)
    LaunchedEffect(sheetUp) { latestSheetUpChange(sheetUp) }
    DisposableEffect(Unit) { onDispose { latestSheetUpChange(false) } }

    // the one definition of "something is over the map" for its tips
    val tipsCovered = isCovered || whatsNew != null || showLocationAlert
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTipsCovered provides tipsCovered) {
            MapScreen(
                viewModel = viewModel,
                isCovered = isCovered || whatsNew != null,
                isHidden = isCovered,
                ornamentsBottomInset = navBarHeight,
                onOpenSettings = onOpenSettings,
                onLocationDenied = { showLocationAlert = true },
            )
        }

        // keep the last path alive so the exit slide has content
        var lastPath by remember { mutableStateOf(state.path) }
        if (sheetUp) lastPath = state.path

        // starts down: the tab bar hides while the sheet is up, so a sheet already up
        // as the tab comes in was opened from another tab, and slides up as from the map
        val sheetVisibility = remember { MutableTransitionState(false) }
        sheetVisibility.targetState = sheetUp
        AnimatedVisibility(
            visibleState = sheetVisibility,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            CompositionLocalProvider(LocalTipsCovered provides tipsCovered) {
                MapSheet(path = lastPath, viewModel = viewModel, graph = graph, state = sheetState)
            }
        }

        whatsNew?.let { WhatsNewSheet(it, plusAccess, onDismiss = WhatsNewStore::dismiss) }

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
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

/** Puts a station just opened on the lock screen, Settings, Busu+ and notifications allowing, and the map says so. */
private suspend fun openOnLockScreen(context: Context, settings: UserSettings, plus: PlusStore, stop: PlainStop) {
    val station = LiveWatch.Station(stop.stopId, stop.stopName)
    val enabled = settings.stationOnLockScreen.flow.first()
    if (LiveWatches.startOnOpen(context, station, enabled, entitled = plus.isEntitled())) {
        LockScreenAnnouncement.show(station)
    }
}

/** A starred station's stop: the loaded one, or one made from what the favourite kept. */
private fun FavoriteStation.toStop(stops: List<PlainStop>): PlainStop =
    stops.firstOrNull { it.stopId == stopId } ?: PlainStop.unlocated(stopId, name)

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
