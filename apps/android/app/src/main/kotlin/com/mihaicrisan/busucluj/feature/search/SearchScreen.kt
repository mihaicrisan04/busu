package com.mihaicrisan.busucluj.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.TransitDataRepository
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.schedules.LineDetailScreen
import com.mihaicrisan.busucluj.feature.schedules.color
import com.mihaicrisan.busucluj.feature.schedules.labelRes
import com.mihaicrisan.busucluj.feature.schedules.mode
import kotlinx.coroutines.launch

/** The only non-digit prefixes Cluj line short names actually use. */
private val LetterKeys = listOf("B", "M", "N", "P", "S")

/**
 * Dial-a-line search. A keypad builds a query; matching lines update live above
 * it as tappable cards. Matching is fuzzy and order-independent — typing "31M"
 * finds "M31". Picking a line opens its detail over the list, so closing returns
 * to the query; from there [onShowMap] jumps to the live map.
 */
@Composable
fun SearchScreen(
    repository: TransitDataRepository,
    favorites: FavoriteRouteDao,
    onShowMap: (LocalRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val routes by repository.routes.collectAsStateWithLifecycle()
    val favoriteRows by favorites.observeAll().collectAsStateWithLifecycle(emptyList())
    val favoriteIds = remember(favoriteRows) { favoriteRows.map { it.routeId }.toSet() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var stack by remember { mutableStateOf(emptyList<LocalRoute>()) }

    BackHandler(enabled = stack.isNotEmpty()) { stack = stack.dropLast(1) }
    val onSelectLine: (Int) -> Unit = { routeId ->
        repository.route(routeId)?.let {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            stack = stack + it
        }
    }

    val sorted = remember(routes) { routes.sortedWith(compareBy(NaturalOrder) { it.shortName }) }
    val matches = remember(sorted, query) { matchingRoutes(sorted, query) }
    val favoriteRoutes = remember(favoriteRows, routes) {
        favoriteRows.mapNotNull { fav -> routes.firstOrNull { it.routeId == fav.routeId } }
    }

    Box(modifier.fillMaxSize().background(Busu.colors.screen)) {
        SearchContent(query, favoriteRoutes, matches, onSelectLine) { query = it }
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
                            if (route.routeId in favoriteIds) favorites.remove(route.routeId) else favorites.add(route.toFavorite(shapeId))
                        }
                    },
                    onSelectRoute = onSelectLine,
                    onClose = { stack = stack.dropLast(1) },
                    onShowMap = { onShowMap(route) },
                )
            }
        }
    }
}

private fun LocalRoute.toFavorite(shapeId: String?) = FavoriteRoute(
    routeId = routeId,
    shortName = shortName,
    routeColor = routeColor,
    routeType = routeType,
    shapeId = shapeId,
    addedAt = System.currentTimeMillis(),
)

@Composable
private fun SearchContent(
    query: String,
    favoriteRoutes: List<LocalRoute>,
    matches: List<LocalRoute>,
    onSelectLine: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        SearchHeader()
        val listState = rememberLazyListState()
        // the list keeps its scroll anchor across filtering, which can leave the
        // best match parked above the fold — snap back to the top on every keystroke
        LaunchedEffect(query) { listState.scrollToItem(0) }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.s),
        ) {
            if (query.isEmpty()) {
                if (favoriteRoutes.isNotEmpty()) {
                    sectionHeader("favorites", R.string.schedules_favorites)
                    lineCards(favoriteRoutes, "favorites", onSelectLine)
                    sectionHeader("all", R.string.schedules_all_lines)
                }
                lineCards(matches, "all", onSelectLine)
            } else if (matches.isEmpty()) {
                item(key = "no-matches") { NoMatches(query) }
            } else {
                lineCards(matches, "results", onSelectLine)
            }
        }
        HorizontalDivider(color = Busu.colors.cardBorder)
        QueryBar(query) { onQueryChange("") }
        DialPad(
            letterKeys = LetterKeys,
            onKey = { onQueryChange(query + it) },
            onDelete = { onQueryChange(query.dropLast(1)) },
            modifier = Modifier.padding(horizontal = DS.Space.l).padding(bottom = DS.Space.m),
        )
    }
}

@Composable
private fun SearchHeader() {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = DS.Space.s)) {
        Text(
            text = stringResource(R.string.search_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun QueryBar(query: String, onClear: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = DS.Space.l, vertical = DS.Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = query.ifEmpty { stringResource(R.string.search_placeholder) },
            fontSize = 24.sp,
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
    item(key = "header-$key") {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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

/** Tappable line card — coloured number + long name on a flat card surface. */
@Composable
private fun LineCard(route: LocalRoute, onClick: () -> Unit) {
    val label = stringResource(R.string.line_card_content_description, route.shortName, route.longName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .background(Busu.colors.cardInterior)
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

@Composable
private fun NoMatches(query: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        Icon(
            imageVector = BusuIcons.Search,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.search_no_line, query),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.search_no_line_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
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
            QueryBar("M3") {}
        }
    }
}
