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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStop
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.ListSectionHeader
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.litCard
import com.mihaicrisan.busucluj.feature.map.sheet.ConnectingRouteChip
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.feature.status.NoStationStatus
import com.mihaicrisan.busucluj.feature.status.OfflineStatus
import kotlinx.coroutines.flow.filterIsInstance

/**
 * Search's Stations mode: starred stations then every station until a name is
 * typed, then the matches, each with the lines that stop there. The name field
 * floats over the bottom edge, on the keyboard; scrolling the results puts the
 * keyboard away. Picking a station hands it to [onSelect]. Twin of iOS
 * `StationSearchView`.
 */
@Composable
internal fun StationSearch(
    repository: TransitDataRepository,
    starred: List<FavoriteStation>,
    onRetry: () -> Unit,
    onSelect: (PlainStop) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stops by repository.allStops.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    // lines per stop for every station, in one batch the repository caches
    val lines by produceState(emptyMap<Int, List<ConnectingRoute>>(), stops.size) {
        if (stops.isNotEmpty()) repository.fetchStopRoutes(stops.map { it.stopId })?.let { value = it }
    }
    val all = remember(stops, lines) { StationMatching.results(StationMatching.sortedByName(stops), lines) }
    val matches = remember(stops, lines, query) {
        if (query.isBlank()) emptyList() else StationMatching.results(StationMatching.filter(stops, query), lines)
    }
    val starredResults = remember(starred, all) { starred.mapNotNull { fav -> all.firstOrNull { it.stop.stopId == fav.stopId } } }
    val offline = LocalLiveStatus.current.isOffline
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query) { listState.scrollToItem(0) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect { focusManager.clearFocus() }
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
            val linesLoading = lines.isEmpty()
            when {
                stops.isEmpty() && offline -> item(key = "offline") { OfflineStatus(onRetry) }
                stops.isEmpty() -> stationRowsSkeleton()
                query.isBlank() -> {
                    if (starredResults.isNotEmpty()) {
                        item(key = "header-favorites") { ListSectionHeader(stringResource(R.string.schedules_favorites)) }
                        stationRows(starredResults, "favorites", linesLoading, onSelect)
                        item(key = "header-all") {
                            ListSectionHeader(stringResource(R.string.search_all_stations), Modifier.padding(top = DS.Space.s))
                        }
                    }
                    stationRows(all, "all", linesLoading, onSelect)
                }
                matches.isEmpty() -> item(key = "no-station-$query") { NoStationStatus(query) }
                else -> stationRows(matches, "results", linesLoading, onSelect)
            }
        }
        StationQueryField(
            query = query,
            onQueryChange = {
                if (it != query) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                query = it
            },
            focus = focus,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** A text field in a box, set like the line query, floating over the list's bottom edge. */
@Composable
private fun StationQueryField(
    query: String,
    onQueryChange: (String) -> Unit,
    focus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val style = TextStyle(
        fontFamily = Nunito,
        fontWeight = FontWeight.SemiBold,
        fontSize = SearchChrome.QueryFontSize,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DS.Space.l)
            .padding(bottom = SearchChrome.QueryBarInset)
            .height(SearchChrome.QueryBoxHeight)
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
            .padding(horizontal = DS.Space.card),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(focus),
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_station_placeholder),
                            style = style,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    field()
                }
            },
        )
        if (query.isNotEmpty()) {
            Icon(
                imageVector = BusuIcons.ClearCircle,
                contentDescription = stringResource(R.string.search_clear),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
                    .padding(DS.Space.xs)
                    .size(24.dp),
            )
        }
    }
}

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
            Text(
                text = result.stop.stopName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (linesLoading && result.lines.isEmpty()) {
                ChipsSkeleton(result.stop.stopId)
            } else {
                OneRow {
                    result.lines.forEach { ConnectingRouteChip(it) }
                }
            }
        }
        Icon(
            imageVector = BusuIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(16.dp),
        )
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
