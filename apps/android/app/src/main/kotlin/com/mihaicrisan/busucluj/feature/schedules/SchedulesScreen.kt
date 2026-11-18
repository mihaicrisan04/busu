package com.mihaicrisan.busucluj.feature.schedules

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LoadState
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.data.prefs.FavoriteStationsStore
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.ListSectionHeader
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.topFade
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoFavoritesStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import kotlinx.coroutines.launch

/** A tapped line + the direction its row was showing, so the detail opens on the matching page. */
@Immutable
private data class LineEntry(val route: LocalRoute, val direction: Int)

/**
 * Schedules tab — a Transit-style list of every line with its next scheduled
 * departure per direction (swipe a row to flip direction). Favourites sit in
 * their own section on top (starred stations as live rows, then lines), then all
 * other lines; lines with nothing left today fold behind a toggle. Tapping a line
 * opens its full detail + timetable over the list, from where [onShowMap] jumps
 * to the live map; tapping a station hands it to [onOpenStation].
 */
@Composable
fun SchedulesScreen(
    repository: TransitDataRepository,
    favorites: FavoriteRouteDao,
    favoriteStations: FavoriteStationsStore,
    onShowMap: (LocalRoute) -> Unit,
    onOpenStation: (FavoriteStation) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SchedulesViewModel = viewModel(
        factory = SchedulesViewModel.factory(repository, favorites, favoriteStations.stations),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val stations by viewModel.stations.collectAsStateWithLifecycle()
    val routesState by repository.routesState.collectAsStateWithLifecycle()
    val nowMinutes by viewModel.nowMinutes.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var stack by remember { mutableStateOf(emptyList<LineEntry>()) }
    var showNotRunning by rememberSaveable { mutableStateOf(false) }
    val settings = rememberUserSettings()
    val scope = rememberCoroutineScope()
    // bumped when the board's first row should nudge its pager; played once each
    var peekRequest by remember { mutableIntStateOf(0) }
    var playedPeek by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (settings.countSchedulesVisit()) peekRequest++
        viewModel.loadAll()
    }
    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    Box(modifier.fillMaxSize().background(Busu.colors.screen)) {
        if (state.isLoadingRoutes && (LocalLiveStatus.current.isOffline || routesState == LoadState.FAILED)) {
            OfflineStatus(
                onRetry = {
                    scope.launch {
                        repository.recover()
                        viewModel.loadAll()
                    }
                },
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            SchedulesList(
                state = state,
                stations = stations,
                nowMinutes = nowMinutes,
                showNotRunning = showNotRunning,
                onToggleNotRunning = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    showNotRunning = !showNotRunning
                },
                onRowAppear = viewModel::load,
                peekRequest = peekRequest.takeIf { it != playedPeek },
                onPeekPlayed = { playedPeek = peekRequest },
                onReplayPeek = { peekRequest++ },
                onCarouselDiscovered = { scope.launch { settings.setCarouselDiscovered() } },
                onSelect = { route, direction ->
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    stack = stack + LineEntry(route, direction)
                },
                onSelectStation = {
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onOpenStation(it)
                },
            )
        }
        AnimatedContent(
            targetState = stack.lastOrNull(),
            transitionSpec = {
                slideInVertically(DS.Motion.snappy()) { it } + fadeIn(DS.Motion.fade()) togetherWith
                    fadeOut(DS.Motion.fade())
            },
            label = "line-detail",
        ) { entry ->
            if (entry != null) {
                LineDetailScreen(
                    route = entry.route,
                    initialDirection = entry.direction,
                    repository = repository,
                    isFavorite = entry.route.routeId in state.favoriteIds,
                    onToggleFavorite = { shapeId -> viewModel.toggleFavorite(entry.route, shapeId) },
                    onSelectRoute = { routeId ->
                        repository.route(routeId)?.let { stack = stack + LineEntry(it, 0) }
                    },
                    onSelectStop = { onOpenStation(FavoriteStation(it.stopId, it.stopName)) },
                    onClose = { stack = stack.dropLast(1) },
                    onShowMap = { onShowMap(entry.route) },
                )
            }
        }
    }
}

@Composable
private fun SchedulesList(
    state: SchedulesUiState,
    stations: List<StationRow>,
    nowMinutes: Int,
    showNotRunning: Boolean,
    onToggleNotRunning: () -> Unit,
    onRowAppear: (LocalRoute) -> Unit,
    onSelect: (LocalRoute, Int) -> Unit,
    onSelectStation: (FavoriteStation) -> Unit = {},
    peekRequest: Int? = null,
    onPeekPlayed: () -> Unit = {},
    onReplayPeek: () -> Unit = {},
    onCarouselDiscovered: () -> Unit = {},
) {
    val peekRouteId = (state.favorites.firstOrNull() ?: state.running.firstOrNull())?.route?.routeId
    val peek = PeekHint(peekRouteId, peekRequest, onPeekPlayed, onCarouselDiscovered)
    // headerless like Search: rows dissolve under the status bar instead of
    // collapsing the title into a top app bar
    LazyColumn(
        modifier = Modifier.fillMaxSize().topFade(Busu.colors.screen),
        contentPadding = PaddingValues(
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            bottom = DS.Space.xl,
        ),
    ) {
        item(key = "title") { SchedulesTitle(onReplayPeek) }
        if (state.isLoadingRoutes) {
            // the favourites are known on the phone, so the section above "All
            // lines" already has its final shape while lines sync
            favoritesSection(stations, hasLines = state.favoriteIds.isNotEmpty(), onSelectStation) {
                scheduleRowsSkeleton(count = state.favoriteIds.size, section = "fav")
            }
            sectionHeader("all", R.string.schedules_all_lines)
            scheduleRowsSkeleton()
            return@LazyColumn
        }
        favoritesSection(stations, hasLines = state.favorites.isNotEmpty(), onSelectStation) {
            scheduleRows(state.favorites, "fav", nowMinutes, onRowAppear, onSelect, peek)
        }
        sectionHeader("all", R.string.schedules_all_lines)
        scheduleRows(state.running, "all", nowMinutes, onRowAppear, onSelect, peek)
        if (state.notRunning.isNotEmpty()) {
            item(key = "not-running-toggle") {
                NotRunningToggle(
                    count = state.notRunning.size,
                    expanded = showNotRunning,
                    onToggle = onToggleNotRunning,
                    modifier = Modifier.animateItem(),
                )
            }
            if (showNotRunning) {
                scheduleRows(state.notRunning, "done", nowMinutes, onRowAppear, onSelect, peek)
            }
        }
    }
}

@Composable
private fun SchedulesTitle(onReplayPeek: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = DS.Space.l, end = DS.Space.s, top = DS.Space.s, bottom = DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.schedules_title),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (BuildConfig.DEBUG) {
            TextButton(onClick = onReplayPeek) { Text(stringResource(R.string.schedules_debug_replay_hint)) }
        }
    }
}

/**
 * Starred stations, then the favourite [lines], or the hint when nothing is
 * starred: the same shape whether the lines have synced or not.
 */
private fun LazyListScope.favoritesSection(
    stations: List<StationRow>,
    hasLines: Boolean,
    onSelectStation: (FavoriteStation) -> Unit,
    lines: LazyListScope.() -> Unit,
) {
    sectionHeader("favorites", R.string.schedules_favorites)
    items(stations, key = { "station-${it.station.stopId}" }) { row ->
        Column(Modifier.animateItem()) {
            FavoriteStationRow(row.station, row.lines, onSelect = { onSelectStation(row.station) })
            HorizontalDivider(color = Busu.colors.cardBorder)
        }
    }
    when {
        hasLines -> lines()
        stations.isEmpty() -> item(key = "favorites-hint") {
            NoFavoritesStatus(Modifier.padding(horizontal = DS.Space.l).animateItem())
        }
    }
}

/** The board's rows before the lines sync: enough to overflow the screen, so the page scrolls as it will. */
internal fun LazyListScope.scheduleRowsSkeleton(count: Int = 12, section: String = "all") {
    items(count, key = { "skeleton-$section-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            Column {
                ScheduleRowSkeleton(index)
                HorizontalDivider(color = Busu.colors.cardBorder)
            }
        }
    }
}

@Composable
private fun NotRunningToggle(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, DS.Motion.snappy(), label = "chevron")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = DS.Space.l, vertical = DS.Space.l),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.schedules_not_running_today, count),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Icon(
            painter = painterResource(R.drawable.ic_sheet_chevron_down),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp).rotate(rotation),
        )
    }
}

private fun LazyListScope.sectionHeader(key: String, titleRes: Int) {
    item(key = "header-$key") {
        ListSectionHeader(
            text = stringResource(titleRes),
            modifier = Modifier.padding(start = DS.Space.l, end = DS.Space.l, top = DS.Space.l, bottom = DS.Space.s),
        )
    }
}

/** The swipe hint: which row plays it, the pending request, and the callbacks. */
private class PeekHint(
    val routeId: Int?,
    val request: Int?,
    val onPlayed: () -> Unit,
    val onDiscovered: () -> Unit,
)

/**
 * Favourites also appear under "All lines", so a bare routeId would repeat inside
 * one lazy list — duplicate keys crash it. The section prefix keeps them unique.
 */
private fun LazyListScope.scheduleRows(
    rows: List<ScheduleRow>,
    section: String,
    nowMinutes: Int,
    onRowAppear: (LocalRoute) -> Unit,
    onSelect: (LocalRoute, Int) -> Unit,
    peek: PeekHint,
) {
    items(rows.size, key = { "$section-${rows[it].route.routeId}" }) { index ->
        val row = rows[index]
        LaunchedEffect(row.route.routeId) { onRowAppear(row.route) }
        Column(Modifier.animateItem()) {
            ScheduleRouteRow(
                route = row.route,
                summary = row.summary,
                isLoaded = row.isLoaded,
                nowMinutes = nowMinutes,
                onSelect = { direction -> onSelect(row.route, direction) },
                peekRequest = peek.request.takeIf { row.route.routeId == peek.routeId },
                onPeekPlayed = peek.onPlayed,
                onSwiped = peek.onDiscovered,
            )
            HorizontalDivider(color = Busu.colors.cardBorder)
        }
    }
}

@PreviewLightDark
@Composable
private fun SchedulesListPreview() {
    fun route(id: Int, short: String, type: Int) =
        LocalRoute(id, 2, short, "Linia $short", type, lastSyncedAt = 0)

    val state = remember {
        SchedulesUiState(
            favorites = listOf(
                ScheduleRow(
                    route(1, "25", 11),
                    RouteScheduleSummary(
                        listOf(
                            DirectionSchedule(0, "Bucium", "Gara", listOf(Departure(9, 8))),
                            DirectionSchedule(1, "Gara", "Bucium", listOf(Departure(9, 30))),
                        ),
                    ),
                    isLoaded = true,
                ),
            ),
            running = listOf(
                ScheduleRow(
                    route(2, "101", 0),
                    RouteScheduleSummary(listOf(DirectionSchedule(0, "Piața Unirii", "Mănăștur", listOf(Departure(10, 5))))),
                    isLoaded = true,
                ),
            ),
            notRunning = listOf(
                ScheduleRow(route(3, "M31", 3), RouteScheduleSummary(emptyList()), isLoaded = true),
            ),
            isLoadingRoutes = false,
        )
    }
    BusuTheme {
        Box(Modifier.background(Busu.colors.screen)) {
            SchedulesList(
                state = state,
                stations = emptyList(),
                nowMinutes = 9 * 60,
                showNotRunning = true,
                onToggleNotRunning = {},
                onRowAppear = {},
                onSelect = { _, _ -> },
            )
        }
    }
}
