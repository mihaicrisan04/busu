package com.mihaicrisan.busucluj.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.toFavorite
import com.mihaicrisan.busucluj.feature.map.MapScreen
import com.mihaicrisan.busucluj.feature.map.MapViewModel
import com.mihaicrisan.busucluj.feature.map.RouteSelection
import com.mihaicrisan.busucluj.feature.map.sheet.AnchoredSheet
import com.mihaicrisan.busucluj.feature.map.sheet.RoutePresentation
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheet
import com.mihaicrisan.busucluj.feature.map.sheet.RouteSheetSelection
import com.mihaicrisan.busucluj.feature.map.sheet.SheetAnchor
import com.mihaicrisan.busucluj.feature.map.sheet.StationSheet
import com.mihaicrisan.busucluj.feature.map.sheet.rememberAnchoredSheetState
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.schedules.SchedulesScreen
import com.mihaicrisan.busucluj.feature.search.SearchScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppTab { Map, Schedules, Search }

/** The station sheet slides out before the picked arrival becomes a selection. */
private const val SHEET_HANDOFF_DELAY_MS = 250L

@Composable
fun AppTabHost(
    graph: AppGraph,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(AppTab.Map) }
    val favorites = remember(graph) { graph.database.favoriteRouteDao() }
    val mapViewModel: MapViewModel = viewModel(
        factory = viewModelFactory { initializer { MapViewModel(graph.repository) } },
    )

    // "view on map" from a line detail lands the sheet low so the framed route
    // stays visible; every other selection opens at half
    var sheetAnchorRequest by remember { mutableStateOf(SheetAnchor.Half) }
    val showOnMap: (LocalRoute) -> Unit = { route ->
        mapViewModel.selectLine(route)
        sheetAnchorRequest = SheetAnchor.Peek
        tab = AppTab.Map
    }

    // canonical bottom-nav back behavior: secondary tabs funnel through the
    // start tab before the system takes over
    BackHandler(enabled = tab != AppTab.Map) { tab = AppTab.Map }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            NavigationBar {
                TabItem(AppTab.Map, AppIcons.Map, R.string.tab_map, tab) { tab = it }
                TabItem(AppTab.Schedules, BusuIcons.Clock, R.string.tab_schedules, tab) { tab = it }
                TabItem(AppTab.Search, BusuIcons.Search, R.string.tab_search, tab) { tab = it }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                AppTab.Map -> MapTab(
                    viewModel = mapViewModel,
                    graph = graph,
                    favoritesDao = favorites,
                    sheetAnchorRequest = sheetAnchorRequest,
                    onSheetAnchorHandled = { sheetAnchorRequest = SheetAnchor.Half },
                    onOpenSettings = onOpenSettings,
                )
                AppTab.Schedules -> SchedulesScreen(
                    repository = graph.repository,
                    favorites = favorites,
                    onShowMap = showOnMap,
                    modifier = Modifier.statusBarsPadding(),
                )
                AppTab.Search -> SearchScreen(
                    repository = graph.repository,
                    favorites = favorites,
                    onShowMap = showOnMap,
                )
            }
        }
    }
}

@Composable
private fun MapTab(
    viewModel: MapViewModel,
    graph: AppGraph,
    favoritesDao: FavoriteRouteDao,
    sheetAnchorRequest: SheetAnchor,
    onSheetAnchorHandled: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedRoute by viewModel.selectedRoute.collectAsStateWithLifecycle()
    val selectedVehicle by viewModel.selectedVehicle.collectAsStateWithLifecycle()
    val favorites by favoritesDao.observeAll().collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var station by remember { mutableStateOf<PlainStop?>(null) }
    var pendingArrival by remember { mutableStateOf<StopArrival?>(null) }
    var showLocationAlert by remember { mutableStateOf(false) }
    val routeSheetState = rememberAnchoredSheetState()
    val selection = state.selection

    // back closes the topmost sheet; the route sheet's own handler pops its
    // in-place stop detail first because it registers later
    BackHandler(enabled = station != null || selection != null) {
        if (station != null) station = null else viewModel.clearSelection()
    }

    Box(Modifier.fillMaxSize()) {
        MapScreen(
            viewModel = viewModel,
            onShowStationSheet = { station = it },
            onOpenSettings = onOpenSettings,
            onLocationDenied = { showLocationAlert = true },
        )

        // route sheet — visibility keys off the view model's selection, exactly
        // like iOS; keep the last selection alive so the exit slide has content
        var lastSelection by remember { mutableStateOf<RouteSelection?>(null) }
        if (selection != null) lastSelection = selection
        LaunchedEffect(selection?.routeId) {
            if (selection == null) return@LaunchedEffect
            val anchor = sheetAnchorRequest
            onSheetAnchorHandled()
            routeSheetState.moveTo(anchor)
        }
        // settling at another anchor re-frames the focus for the strip of map
        // the sheet leaves visible
        val sheetAnchor = routeSheetState.currentAnchor
        LaunchedEffect(sheetAnchor) { viewModel.sheetAnchorChanged(sheetAnchor) }

        AnimatedVisibility(
            visible = selection != null && station == null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val sel = lastSelection ?: return@AnimatedVisibility
            AnchoredSheet(state = routeSheetState) {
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
                    arrivalsFor = graph.repository::stopArrivals,
                    onToggleFavorite = {
                        scope.launch {
                            if (favorites.any { it.routeId == sel.routeId }) {
                                favoritesDao.remove(sel.routeId)
                            } else {
                                selectedRoute?.let { favoritesDao.add(it.toFavorite()) }
                            }
                        }
                    },
                    onClose = viewModel::clearSelection,
                    onSelectConnectingRoute = viewModel::selectRoute,
                    onFocusStop = viewModel::focusStop,
                    onSelectArrival = { pendingArrival = it },
                    onDirectionChange = viewModel::selectDirection,
                )
            }
        }

        // station sheet; picking an arrival stashes it and only becomes a
        // selection after this sheet is gone, so the two sheets never fight
        var lastStation by remember { mutableStateOf<PlainStop?>(null) }
        if (station != null) lastStation = station

        AnimatedVisibility(
            visible = station != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val stop = lastStation ?: return@AnimatedVisibility
            AnchoredSheet(state = rememberAnchoredSheetState()) {
                StationSheet(
                    stationName = stop.stopName,
                    stopId = stop.stopId,
                    arrivalsFor = graph.repository::stopArrivals,
                    onArrivalPicked = { arrival ->
                        pendingArrival = arrival
                        station = null
                    },
                    onClose = { station = null },
                )
            }
        }

        LaunchedEffect(pendingArrival, station) {
            val arrival = pendingArrival ?: return@LaunchedEffect
            if (station != null) return@LaunchedEffect
            delay(SHEET_HANDOFF_DELAY_MS)
            val vehicle = graph.repository.vehicles.value.firstOrNull { it.id == arrival.vehicleId }
            if (vehicle != null) viewModel.selectVehicle(vehicle) else viewModel.selectRoute(arrival.routeId)
            pendingArrival = null
        }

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
    )
}
