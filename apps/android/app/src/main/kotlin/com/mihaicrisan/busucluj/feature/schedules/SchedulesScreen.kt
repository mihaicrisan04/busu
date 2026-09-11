package com.mihaicrisan.busucluj.feature.schedules

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS

/** A tapped line + the direction its row was showing, so the detail opens on the matching page. */
@Immutable
private data class LineEntry(val route: LocalRoute, val direction: Int)

/**
 * Schedules tab — a Transit-style list of every line with its next scheduled
 * departure per direction (swipe a row to flip direction). Favourites sit in
 * their own section on top, then all other lines; lines with nothing left today
 * fold behind a toggle. Tapping a line opens its full detail + timetable over the
 * list, from where [onShowMap] jumps to the live map.
 */
@Composable
fun SchedulesScreen(
    repository: TransitDataRepository,
    favorites: FavoriteRouteDao,
    onShowMap: (LocalRoute) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SchedulesViewModel = viewModel(factory = SchedulesViewModel.factory(repository, favorites)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nowMinutes by viewModel.nowMinutes.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    var stack by remember { mutableStateOf(emptyList<LineEntry>()) }
    var showNotRunning by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.loadAll() }
    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }

    Box(modifier.fillMaxSize().background(Busu.colors.screen)) {
        if (state.isLoadingRoutes) {
            LoadingLines()
        } else {
            SchedulesList(
                state = state,
                nowMinutes = nowMinutes,
                showNotRunning = showNotRunning,
                onToggleNotRunning = {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    showNotRunning = !showNotRunning
                },
                onRowAppear = viewModel::load,
                onSelect = { route, direction ->
                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    stack = stack + LineEntry(route, direction)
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
    nowMinutes: Int,
    showNotRunning: Boolean,
    onToggleNotRunning: () -> Unit,
    onRowAppear: (LocalRoute) -> Unit,
    onSelect: (LocalRoute, Int) -> Unit,
) {
    LazyColumn(contentPadding = PaddingValues(bottom = DS.Space.xl)) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.schedules_title),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(horizontal = DS.Space.l, vertical = DS.Space.m),
            )
        }
        if (state.favorites.isNotEmpty()) {
            sectionHeader("favorites", R.string.schedules_favorites)
            scheduleRows(state.favorites, "fav", nowMinutes, onRowAppear, onSelect)
            sectionHeader("all", R.string.schedules_all_lines)
        }
        scheduleRows(state.running, "all", nowMinutes, onRowAppear, onSelect)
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
                scheduleRows(state.notRunning, "done", nowMinutes, onRowAppear, onSelect)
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
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = DS.Space.l,
                end = DS.Space.l,
                top = DS.Space.l,
                bottom = DS.Space.s,
            ),
        )
    }
}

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
            )
            HorizontalDivider(color = Busu.colors.cardBorder)
        }
    }
}

@Composable
private fun LoadingLines() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = BusuIcons.Clock,
            contentDescription = null,
            modifier = Modifier.size(44.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.schedules_loading),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = DS.Space.m),
        )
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
                nowMinutes = 9 * 60,
                showNotRunning = true,
                onToggleNotRunning = {},
                onRowAppear = {},
                onSelect = { _, _ -> },
            )
        }
    }
}
