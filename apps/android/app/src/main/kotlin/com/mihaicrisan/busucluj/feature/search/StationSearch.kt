package com.mihaicrisan.busucluj.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.BusStrip
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.ListSectionHeader
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.litCard
import com.mihaicrisan.busucluj.feature.map.sheet.ConnectingRouteChip
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoStationStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import com.mihaicrisan.busucluj.station.FollowStations
import com.mihaicrisan.busucluj.station.LiveStationsFeed
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance

/**
 * Search's Stations mode. Until a name is typed: the stations nearest the phone
 * (when location is already allowed) and the starred ones, each with its next
 * buses live, then every station with the lines that stop there. Typed, the
 * first [LIVE_MATCHES] matches show their buses live too and where they go,
 * the rest their lines. The name field floats over the bottom edge, on the
 * keyboard; scrolling the results puts the keyboard away. Picking a station
 * hands it to [onSelect]. Twin of iOS `StationSearchView`.
 */
@Composable
internal fun StationSearch(
    repository: TransitDataRepository,
    /** Null until read: the list follows its stations only once it knows them all. */
    starred: List<FavoriteStation>?,
    onRetry: () -> Unit,
    onSelect: (PlainStop) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StationSearchViewModel = viewModel(factory = StationSearchViewModel.factory(repository)),
) {
    val stops by repository.allStops.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    // lines per stop for every station, in one batch the repository caches; null until asked, empty if that failed
    val lines by produceState<Map<Int, List<ConnectingRoute>>?>(null, stops.size) {
        if (stops.isNotEmpty()) value = repository.fetchStopRoutes(stops.map { it.stopId }).orEmpty()
    }
    val all = remember(stops, lines) { StationMatching.results(StationMatching.sortedByName(stops), lines.orEmpty()) }
    val matches = remember(stops, lines, query) {
        if (query.isBlank()) emptyList() else StationMatching.results(StationMatching.filter(stops, query), lines.orEmpty())
    }
    val starredResults = remember(starred, all) {
        starred.orEmpty().mapNotNull { fav -> all.firstOrNull { it.stop.stopId == fav.stopId } }
    }
    FollowWalkOrigin(viewModel.origin)
    val origin by viewModel.origin
    val nearby = remember(all, origin) {
        origin?.let { from -> all.sortedBy { Walk.between(from, it.stop.coordinate).meters }.take(NEARBY_COUNT) }.orEmpty()
    }
    val liveMatches = matches.take(LIVE_MATCHES)
    val liveStopIds = remember(query.isBlank(), nearby, starredResults, liveMatches) {
        (if (query.isBlank()) nearby + starredResults else liveMatches).map { it.stop.stopId }.distinct()
    }
    // the rows settle once the lines and starred stations are read: a station missing from a first
    // guess would count as gone and load again from nothing; and ones typed past never subscribe
    if (lines != null && starred != null) FollowStations(viewModel.feed, liveStopIds, LIVE_DELAY)

    val offline = LocalLiveStatus.current.isOffline
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) { focus.requestFocus() }
    var scrolled by remember { mutableStateOf(false) }
    OnQueryChange(query) { listState.scrollToItem(0) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect {
            scrolled = true
            focusManager.clearFocus()
        }
    }
    // a fix landing after the list is up puts Nearby above where it rests: bring it in unless the list was moved
    var hadNearby by remember { mutableStateOf(nearby.isNotEmpty()) }
    LaunchedEffect(nearby.isNotEmpty()) {
        if (nearby.isNotEmpty() && !hadNearby && !scrolled) listState.scrollToItem(0)
        hadNearby = nearby.isNotEmpty()
    }

    Box(modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().searchResultsFade(SearchChrome.QueryBoxHeight),
            contentPadding = PaddingValues(
                start = DS.Space.l,
                end = DS.Space.l,
                top = SearchChrome.ResultsTopInset,
                bottom = SearchChrome.resultsBottomInset(SearchChrome.QueryBoxHeight),
            ),
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            val linesLoading = lines.isNullOrEmpty()
            val feed = viewModel.feed
            when {
                stops.isEmpty() && offline -> item(key = "offline") { OfflineStatus(onRetry) }
                stops.isEmpty() -> stationRowsSkeleton()
                query.isBlank() -> {
                    if (nearby.isNotEmpty()) {
                        item(key = "header-nearby") { ListSectionHeader(stringResource(R.string.search_nearby)) }
                        liveRows(nearby, "nearby", feed, origin, onSelect)
                    }
                    if (starredResults.isNotEmpty()) {
                        item(key = "header-favorites") {
                            ListSectionHeader(
                                stringResource(R.string.schedules_favorites),
                                Modifier.padding(top = if (nearby.isEmpty()) 0.dp else DS.Space.s),
                            )
                        }
                        liveRows(starredResults, "favorites", feed, origin, onSelect)
                    }
                    if (nearby.isNotEmpty() || starredResults.isNotEmpty()) {
                        item(key = "header-all") {
                            ListSectionHeader(stringResource(R.string.search_all_stations), Modifier.padding(top = DS.Space.s))
                        }
                    }
                    stationRows(all, "all", linesLoading, onSelect)
                }
                matches.isEmpty() -> item(key = "no-station-$query") { NoStationStatus(query) }
                else -> {
                    liveRows(liveMatches, "live", feed, origin, onSelect, showsDestinations = true)
                    stationRows(matches.drop(LIVE_MATCHES), "results", linesLoading, onSelect)
                }
            }
        }
        QueryBox(
            query = query,
            onQueryChange = {
                if (it != query) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                query = it
            },
            placeholder = stringResource(R.string.search_station_placeholder),
            focus = focus,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = DS.Space.l)
                .padding(bottom = SearchChrome.QueryBarInset),
        )
    }
}

/** Matches past these show their lines, not live buses, so typing keeps the live subscriptions few. */
private const val LIVE_MATCHES = 6
private const val NEARBY_COUNT = 3
private val LIVE_DELAY = 250.milliseconds

/**
 * Starred stations also appear under "All stations"; the section prefix keeps
 * every key in the one lazy list unique.
 */
private fun LazyListScope.stationRows(
    results: List<StationResult>,
    section: String,
    linesLoading: Boolean,
    onSelect: (PlainStop) -> Unit,
) {
    items(results, key = { "$section-${it.stop.stopId}" }) { result ->
        StationResultRow(result, linesLoading, Modifier.animateItem()) { onSelect(result.stop) }
    }
}

/** Rows whose buses [feed] holds, so they keep their times scrolled away and back. */
private fun LazyListScope.liveRows(
    results: List<StationResult>,
    section: String,
    feed: LiveStationsFeed,
    origin: Coordinate?,
    onSelect: (PlainStop) -> Unit,
    showsDestinations: Boolean = false,
) {
    items(results, key = { "$section-${it.stop.stopId}" }) { result ->
        LiveStationRow(
            stop = result.stop,
            lines = feed.flow(result.stop.stopId),
            walk = origin?.let { Walk.between(it, result.stop.coordinate) },
            showsDestinations = showsDestinations,
            modifier = Modifier.animateItem(),
        ) { onSelect(result.stop) }
    }
}

/**
 * A station with its next buses live ([BusStrip]), starred lines first: its
 * name and how far a walk it is, or, for a typed match, its name over where its
 * buses go, so same-named stops on either side of the street tell apart. The
 * list's [LiveStationsFeed] keeps the station subscribed, so a row scrolled
 * away and back still has its times.
 */
@Composable
private fun LiveStationRow(
    stop: PlainStop,
    lines: StateFlow<List<StationLine>?>,
    walk: Walk?,
    showsDestinations: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val current by lines.collectAsStateWithLifecycle()
    StationCard(modifier.clickable(onClick = onClick)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
            if (showsDestinations) {
                StationName(stop.stopName)
                DestinationsLine(current.orEmpty(), walk)
            } else {
                NameAndWalk(stop.stopName, walk?.descriptions().orEmpty())
            }
            BusStrip(current)
        }
        Chevron()
    }
}

/** "to Clăbucet, Bucium, VIVO · 2 min walk", a line tall even while empty. */
@Composable
private fun DestinationsLine(lines: List<StationLine>, walk: Walk?) {
    val destinations = StationLine.destinations(lines)
    val parts = listOfNotNull(
        destinations.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.search_station_to, it.joinToString(", ")) },
        walk?.short(),
    )
    StationDetail(parts.joinToString(" · "))
}

/**
 * The name, then the longest of the walk's [descriptions] that fits beside it on
 * their shared baseline. When even the shortest doesn't, the name gives way:
 * how far away it is matters more than the end of a long name.
 */
@Composable
private fun NameAndWalk(name: String, descriptions: List<String>) {
    Layout(
        content = {
            StationName(name)
            descriptions.forEach { StationDetail(it) }
        },
    ) { measurables, constraints ->
        val gap = DS.Space.s.roundToPx()
        val loose = constraints.copy(minWidth = 0)
        val options = measurables.drop(1).map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val nameWidth = measurables[0].maxIntrinsicWidth(Constraints.Infinity)
        val walk = options.firstOrNull { nameWidth + gap + it.width <= constraints.maxWidth } ?: options.lastOrNull()
        val walkSpace = walk?.let { it.width + gap } ?: 0
        val title = measurables[0].measure(loose.copy(maxWidth = (constraints.maxWidth - walkSpace).coerceAtLeast(0)))
        val baseline = title[FirstBaseline]
        val walkTop = walk?.let { baseline - it[FirstBaseline] } ?: 0
        val height = maxOf(title.height, walk?.let { walkTop + it.height } ?: 0)
        layout(constraints.maxWidth, height) {
            title.placeRelative(0, 0)
            walk?.placeRelative(title.width + gap, walkTop)
        }
    }
}

@Composable
private fun StationName(name: String) {
    Text(
        text = name,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A station's small grey second word: the walk, where its buses go. */
@Composable
private fun StationDetail(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun Chevron() {
    Icon(
        imageVector = BusuIcons.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.outline,
        modifier = Modifier.size(16.dp),
    )
}

/**
 * A station result: its name and as many of the lines that stop there as fit one
 * row, so every result is the same height.
 */
@Composable
private fun StationResultRow(
    result: StationResult,
    linesLoading: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(
        R.string.station_result_content_description,
        result.stop.stopName,
        result.lines.joinToString(", ") { it.routeShortName },
    )
    StationCard(
        modifier = modifier
            .clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
            StationName(result.stop.stopName)
            if (linesLoading && result.lines.isEmpty()) {
                ChipsSkeleton(result.stop.stopId)
            } else {
                OneRow {
                    result.lines.forEach { ConnectingRouteChip(it) }
                }
            }
        }
        Chevron()
    }
}

@Composable
private fun StationCard(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .litCard()
            .then(modifier)
            .padding(horizontal = DS.Space.card, vertical = DS.Space.m),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Lays its children out on one line and drops whichever don't fit whole. */
@Composable
private fun OneRow(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth().heightIn(min = ChipHeight).clipToBounds()) { measurables, constraints ->
        val gap = ChipSpacing.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        var used = 0
        val shown = placeables.takeWhile { chip ->
            val start = if (used == 0) 0 else used + gap
            (start + chip.width <= constraints.maxWidth).also { fits -> if (fits) used = start + chip.width }
        }
        val height = maxOf(shown.maxOfOrNull { it.height } ?: 0, constraints.minHeight)
        layout(constraints.maxWidth, height) {
            var x = 0
            shown.forEach { chip ->
                chip.placeRelative(x, (height - chip.height) / 2)
                x += chip.width + gap
            }
        }
    }
}

/** A result's line chips as blocks, a few of varying width. */
@Composable
private fun ChipsSkeleton(index: Int) {
    Row(Modifier.heightIn(min = ChipHeight), horizontalArrangement = Arrangement.spacedBy(ChipSpacing), verticalAlignment = Alignment.CenterVertically) {
        repeat(2 + index.mod(3)) { chip ->
            SkeletonText(
                MaterialTheme.typography.labelLarge,
                height = 14.dp,
                width = if (chip % 2 == 0) 34.dp else 44.dp,
                shape = RoundedCornerShape(7.dp),
            )
        }
    }
}

/** [StationResultRow]'s geometry in blocks, until the stop list loads. */
internal fun LazyListScope.stationRowsSkeleton(count: Int = 6) {
    items(count, key = { "station-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            StationCard {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DS.Space.s)) {
                    SkeletonText(MaterialTheme.typography.titleMedium, height = 11.dp, widthFraction = Skeleton.width(index))
                    ChipsSkeleton(index)
                }
                // the chevron's slot, so the card is as tall and wide as a loaded one
                Box(Modifier.size(16.dp))
            }
        }
    }
}

private val ChipHeight = 30.dp
private val ChipSpacing = 6.dp
