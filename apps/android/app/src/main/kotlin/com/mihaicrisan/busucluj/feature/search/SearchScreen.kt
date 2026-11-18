package com.mihaicrisan.busucluj.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.LoadState
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.local.toFavorite
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.convex.dto.toStop
import com.mihaicrisan.busucluj.data.prefs.FavoriteStationsStore
import com.mihaicrisan.busucluj.design.SegmentedPills
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.ListSectionHeader
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonLineNumber
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.labelRes
import com.mihaicrisan.busucluj.design.lineNumberStyle
import com.mihaicrisan.busucluj.design.litCard
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.schedules.LineDetailScreen
import com.mihaicrisan.busucluj.feature.schedules.color
import com.mihaicrisan.busucluj.feature.schedules.mode
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoFavoritesStatus
import com.mihaicrisan.busucluj.feature.status.NoMatchStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** The only non-digit prefixes Cluj line short names actually use. */
private val LetterKeys = listOf("B", "M", "N", "P", "S")

private enum class SearchMode { Lines, Stations }

/**
 * Dial-a-line search. A keypad builds a query; matching lines update live above
 * it as tappable cards. Matching is fuzzy and order-independent — typing "31M"
 * finds "M31". Picking a line opens its detail over the list, so closing returns
 * to the query; from there [onShowMap] jumps to the live map. A Lines | Stations
 * switch on top swaps the keypad for a station name search, whose picks go to
 * [onOpenStation].
 */
@Composable
fun SearchScreen(
    repository: TransitDataRepository,
    favorites: FavoriteRouteDao,
    favoriteStations: FavoriteStationsStore,
    onShowMap: (LocalRoute) -> Unit,
    onOpenStation: (PlainStop) -> Unit,
    modifier: Modifier = Modifier,
) {
    val routes by repository.routes.collectAsStateWithLifecycle()
    val routesState by repository.routesState.collectAsStateWithLifecycle()
    val favoriteRows by remember(favorites) { favorites.observeAll() }.collectAsStateWithLifecycle(emptyList())
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val favoriteIds = remember(favoriteRows) { favoriteRows.map { it.routeId }.toSet() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var stack by remember { mutableStateOf(emptyList<LocalRoute>()) }
    var mode by rememberSaveable { mutableStateOf(SearchMode.Lines) }
    val allStops by repository.allStops.collectAsStateWithLifecycle()
    val starred by favoriteStations.stations.collectAsStateWithLifecycle(emptyList())

    // warms the lines per station before Stations is picked
    LaunchedEffect(allStops.size) {
        if (allStops.isNotEmpty()) repository.fetchStopRoutes(allStops.map { it.stopId })
    }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }
    val onSelectLine: (Int) -> Unit = { routeId ->
        repository.route(routeId)?.let {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            stack = stack + it
        }
    }

    val sorted = remember(routes) { routes.sortedWith(compareBy(NaturalOrder) { it.shortName }) }
    val matches = remember(sorted, query) { matchingRoutes(sorted, query) }
    val favoriteRoutes = remember(favoriteRows, routes, override.forceEmpty) {
        if (override.forceEmpty) {
            emptyList()
        } else {
            favoriteRows.mapNotNull { fav -> routes.firstOrNull { it.routeId == fav.routeId } }
        }
    }
    // a query that stays fruitless for a moment is a line people expect but
    // can't find — not every keystroke on the way to a real one
    LaunchedEffect(query, routes.isEmpty(), matches.isEmpty()) {
        if (query.isEmpty() || routes.isEmpty() || matches.isNotEmpty()) return@LaunchedEffect
        delay(NO_RESULTS_DELAY_MS)
        Telemetry.track(AnalyticsEvent.SearchNoResults(query))
    }

    Box(modifier.fillMaxSize().background(Busu.colors.screen)) {
        Column(Modifier.fillMaxSize()) {
            // opaque, so rows the list stops drawing under it never show through
            SegmentedPills(
                options = SearchMode.entries,
                selected = mode,
                color = MaterialTheme.colorScheme.primary,
                label = {
                    stringResource(if (it == SearchMode.Lines) R.string.search_mode_lines else R.string.search_mode_stations)
                },
                onSelect = {
                    if (it != mode) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    mode = it
                },
                modifier = Modifier
                    .background(Busu.colors.screen)
                    .statusBarsPadding()
                    .padding(horizontal = DS.Space.l)
                    .padding(top = DS.Space.s),
            )
            Box(Modifier.weight(1f)) {
                when (mode) {
                    SearchMode.Lines -> SearchContent(
                        query = query,
                        favoriteRoutes = favoriteRoutes,
                        matches = matches,
                        isLoadingRoutes = routes.isEmpty() || override.withholdsLines,
                        routesFailed = routesState == LoadState.FAILED,
                        onRetry = { scope.launch { repository.recover() } },
                        onSelectLine = { routeId ->
                            repository.route(routeId)?.let { Telemetry.track(AnalyticsEvent.SearchLineSelected(query, it.shortName)) }
                            onSelectLine(routeId)
                        },
                        onQueryChange = { query = it },
                    )

                    SearchMode.Stations -> StationSearch(
                        repository = repository,
                        starred = if (override.forceEmpty) emptyList() else starred,
                        onRetry = { scope.launch { repository.recover() } },
                        onSelect = {
                            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onOpenStation(it)
                        },
                    )
                }
            }
        }
        AnimatedContent(
            targetState = stack.lastOrNull(),
            transitionSpec = {
                slideInVertically(DS.Motion.snappy()) { it } + fadeIn(DS.Motion.fade()) togetherWith
                    fadeOut(DS.Motion.fade())
            },
            label = "line-detail",
        ) { route ->
            if (route != null) {
                LineDetailScreen(
                    route = route,
                    initialDirection = 0,
                    repository = repository,
                    isFavorite = route.routeId in favoriteIds,
                    onToggleFavorite = { shapeId ->
                        scope.launch {
                            favorites.toggle(route.toFavorite(shapeId), isFavorite = route.routeId in favoriteIds)
                        }
                    },
                    onSelectRoute = onSelectLine,
                    onSelectStop = { onOpenStation(it.toStop()) },
                    onClose = { stack = stack.dropLast(1) },
                    onShowMap = { onShowMap(route) },
                )
            }
        }
    }
}

/** Fast ease-out for the dial show/hide — it keeps up with the gesture instead of trailing it. */
private val DialMotion = tween<Float>(DS.Motion.QuickMillis, easing = EaseOut)

/** A downward flick this fast tucks the dial regardless of distance. */
private const val DialFlingDpPerSecond = 500f

/** A short upward pull on the query bar raises a hidden dial. */
private val DialRaisePull = 24.dp

@Composable
private fun SearchContent(
    query: String,
    favoriteRoutes: List<LocalRoute>,
    matches: List<LocalRoute>,
    onSelectLine: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    isLoadingRoutes: Boolean = false,
    routesFailed: Boolean = false,
    onRetry: () -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val offline = LocalLiveStatus.current.isOffline
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // scrolling the results tucks the dial away (keyboard-style) so the list
    // gets the height; tapping the query bar or clearing the query brings it back
    var dialHidden by remember { mutableStateOf(false) }
    val dialReveal = remember { Animatable(1f) }
    var dialHeight by remember { mutableIntStateOf(0) }
    var dragPastBreakpoint by remember { mutableStateOf(false) }
    var raisedByDrag by remember { mutableStateOf(false) }

    // the list keeps its scroll anchor across filtering, which can leave the
    // best match parked above the fold — snap back to the top on every keystroke
    LaunchedEffect(query) {
        listState.scrollToItem(0)
        if (query.isEmpty()) dialHidden = false
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions
            .filterIsInstance<DragInteraction.Start>()
            .filter { listState.canScrollForward || listState.canScrollBackward }
            .collect { dialHidden = true }
    }
    var settledHidden by remember { mutableStateOf(dialHidden) }
    LaunchedEffect(dialHidden) {
        if (dialHidden != settledHidden) {
            settledHidden = dialHidden
            haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
        }
        dialReveal.animateTo(if (dialHidden) 0f else 1f, DialMotion)
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().searchResultsFade(SearchChrome.QueryBarHeight),
                contentPadding = PaddingValues(
                    start = DS.Space.l,
                    end = DS.Space.l,
                    top = SearchChrome.ResultsTopInset,
                    bottom = SearchChrome.resultsBottomInset(SearchChrome.QueryBarHeight),
                ),
                verticalArrangement = Arrangement.spacedBy(DS.Space.s),
            ) {
                if (isLoadingRoutes && (offline || routesFailed)) {
                    item(key = "offline") {
                        OfflineStatus(onRetry)
                    }
                } else if (isLoadingRoutes) {
                    lineCardsSkeleton()
                } else if (query.isEmpty()) {
                    sectionHeader("favorites", R.string.schedules_favorites)
                    if (favoriteRoutes.isEmpty()) {
                        item(key = "favorites-hint") {
                            NoFavoritesStatus()
                        }
                    } else {
                        lineCards(favoriteRoutes, "favorites", onSelectLine)
                    }
                    sectionHeader("all", R.string.schedules_all_lines)
                    lineCards(matches, "all", onSelectLine)
                } else if (matches.isEmpty()) {
                    // keyed on the query so each new miss replays the entrance
                    item(key = "no-matches-$query") {
                        NoMatchStatus(query)
                    }
                } else {
                    lineCards(matches, "results", onSelectLine)
                }
            }
            QueryBar(
                query = query,
                dialHidden = dialHidden,
                onClear = { onQueryChange("") },
                onTap = { dialHidden = false },
                onDrag = { translation ->
                    if (dialHidden) {
                        if (translation < -with(density) { DialRaisePull.toPx() }) {
                            dialHidden = false
                            raisedByDrag = true
                        }
                    } else if (dialHeight > 0 && !raisedByDrag) {
                        val drag = translation.coerceAtLeast(0f)
                        val pastBreakpoint = drag > dialHeight / 2f
                        if (pastBreakpoint != dragPastBreakpoint) {
                            dragPastBreakpoint = pastBreakpoint
                            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                        scope.launch { dialReveal.snapTo(1f - (drag / dialHeight).coerceAtMost(1f)) }
                    }
                },
                onDragEnd = { velocity ->
                    if (!dialHidden && !raisedByDrag) {
                        val flungDown = velocity > with(density) { DialFlingDpPerSecond.dp.toPx() }
                        if (dragPastBreakpoint || flungDown) {
                            dialHidden = true
                        } else {
                            scope.launch { dialReveal.animateTo(1f, DialMotion) }
                        }
                    }
                    dragPastBreakpoint = false
                    raisedByDrag = false
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        // the slot shrinks with the reveal while the pad stays anchored to its
        // top: keys track the finger 1:1, the overflow clips at the bottom edge,
        // and the freed height goes back to the results live
        Box(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .then(if (dialHidden) Modifier.clearAndSetSemantics {} else Modifier)
                .layout { measurable, constraints ->
                    val pad = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                    layout(pad.width, (pad.height * dialReveal.value).roundToInt()) { pad.place(0, 0) }
                },
        ) {
            DialPad(
                letterKeys = LetterKeys,
                onKey = { onQueryChange(query + it) },
                onDelete = { onQueryChange(query.dropLast(1)) },
                onDismiss = { dialHidden = true },
                modifier = Modifier
                    .onSizeChanged { dialHeight = it.height }
                    .padding(horizontal = DS.Space.l)
                    .padding(bottom = DS.Space.s),
            )
        }
    }
}

/**
 * Tapping the bar raises a hidden dial; dragging it moves the dial like the
 * system keyboard. Translation is measured in root coordinates: the bar itself
 * moves with the shrinking layout, so a local-space delta would feed back into
 * itself and jitter.
 */
@Composable
private fun QueryBar(
    query: String,
    dialHidden: Boolean,
    onClear: () -> Unit,
    onTap: () -> Unit,
    onDrag: (translation: Float) -> Unit,
    onDragEnd: (velocity: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var barTop by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = dialHidden,
                onClickLabel = stringResource(R.string.search_show_keypad),
                onClick = onTap,
            )
            .onGloballyPositioned { barTop = it.positionInRoot().y }
            .pointerInput(Unit) {
                val tracker = VelocityTracker()
                var startY = 0f
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        tracker.resetTracking()
                        startY = barTop + offset.y
                    },
                    onDragEnd = { onDragEnd(tracker.calculateVelocity().y) },
                    onDragCancel = { onDragEnd(0f) },
                ) { change, _ ->
                    val rootY = barTop + change.position.y
                    tracker.addPosition(change.uptimeMillis, Offset(0f, rootY))
                    onDrag(rootY - startY)
                }
            }
            // the bottom inset stays inside the hit area: rows faded out beneath
            // the bar must never catch a tap
            .padding(start = DS.Space.l, end = DS.Space.l, bottom = SearchChrome.QueryBarInset)
            .height(SearchChrome.QueryBarHeight),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = query.ifEmpty { stringResource(R.string.search_placeholder) },
            fontSize = SearchChrome.QueryFontSize,
            fontWeight = FontWeight.SemiBold,
            color = if (query.isEmpty()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 44.dp),
        )
        if (query.isNotEmpty()) {
            Icon(
                imageVector = BusuIcons.ClearCircle,
                contentDescription = stringResource(R.string.search_clear),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .clickable(onClick = onClear)
                    .padding(DS.Space.xs)
                    .size(24.dp),
            )
        }
    }
}

private fun LazyListScope.sectionHeader(key: String, titleRes: Int) {
    item(key = "header-$key") { ListSectionHeader(stringResource(titleRes)) }
}

/**
 * Favourites also appear under "All lines", so a bare routeId would repeat inside
 * one lazy list — duplicate keys crash it. The section prefix keeps them unique.
 */
private fun LazyListScope.lineCards(routes: List<LocalRoute>, section: String, onSelect: (Int) -> Unit) {
    items(routes.size, key = { "$section-${routes[it].routeId}" }) { index ->
        LineCard(routes[index]) { onSelect(routes[index].routeId) }
    }
}

/** Tappable line card — coloured number + long name on a lit card surface. */
/** [LineCard]'s geometry in blocks — what Search shows until the lines sync. */
internal fun LazyListScope.lineCardsSkeleton(count: Int = 8) {
    items(count, key = { "card-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DS.Radii.card))
                    .background(Busu.colors.cardInterior)
                    .litCard()
                    .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
                horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonLineNumber(lineNumberStyle(28.sp), capHeight = 20.dp, index = index, Modifier.width(64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SkeletonText(MaterialTheme.typography.titleSmall, height = 10.dp, widthFraction = Skeleton.width(index))
                    SkeletonText(MaterialTheme.typography.bodySmall, height = 8.dp, width = if (index % 2 == 0) 40.dp else 64.dp)
                }
                // the chevron's slot, so the card is as tall and wide as a loaded one
                Spacer(Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun LineCard(route: LocalRoute, onClick: () -> Unit) {
    val label = stringResource(R.string.line_card_content_description, route.shortName, route.longName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .litCard()
            .clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
            .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineNumber(
            shortName = route.shortName,
            color = route.color(),
            modifier = Modifier.width(64.dp),
            size = 28.sp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = route.longName,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(route.mode.labelRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = BusuIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** [LocalRoute] is a Room entity, so it reaches the shared matcher through this adapter. */
private data class MatchableLocalRoute(val route: LocalRoute) : MatchableRoute {
    override val shortName: String get() = route.shortName
}

private fun matchingRoutes(routes: List<LocalRoute>, query: String): List<LocalRoute> =
    RouteMatching.filter(routes.map(::MatchableLocalRoute), query).map { it.route }

@PreviewLightDark
@Composable
private fun SearchContentPreview() {
    val routes = listOf(
        LocalRoute(1, 2, "25", "Bucium - Gara", 11, lastSyncedAt = 0),
        LocalRoute(2, 2, "101", "Mănăștur - Piața Unirii", 0, lastSyncedAt = 0),
    )
    BusuTheme {
        Column(Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            routes.forEach { LineCard(it) {} }
            Spacer(Modifier.height(DS.Space.l))
            QueryBar("M3", dialHidden = false, onClear = {}, onTap = {}, onDrag = {}, onDragEnd = {})
        }
    }
}

private const val NO_RESULTS_DELAY_MS = 2_000L
