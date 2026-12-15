package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.Vehicle
import com.mihaicrisan.busucluj.data.local.LocalRoute
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.LineNumber
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.labelRes
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.tips.TipStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/** The line the sheet is showing — identity plus what it takes to colour it. */
@Immutable
data class RouteSheetSelection(
    val routeId: Int,
    val shortName: String,
    val routeType: Int,
)

private typealias LazyListScopeBlock = LazyListScope.() -> Unit

/**
 * A line in the map's sheet — opened by a bus, a station's row or a connection on
 * the map, or a pick in Schedules or Search. Shows one direction at a time; a route
 * view (no live bus) flips directions via the title menu, the timetable's swap or
 * its wheel, each asking the host through [onDirectionChange] to show another
 * [direction]. A tapped stop goes to [onSelectStop], which opens that station.
 * [onBack] leads the header on a screen pushed onto another. In an [AnchoredSheet], [rise]
 * drives the bottom fade and the compact header, and [bottomInset]
 * is the system bar the sheet's bottom edge sits on.
 */
@Composable
fun RouteSheet(
    selection: RouteSheetSelection,
    bundle: RouteBundle?,
    route: LocalRoute?,
    vehicle: Vehicle?,
    /** Minutes until [vehicle] reaches each stop still ahead of it, by stop id: the map's stop labels' numbers. */
    stopMinutes: Map<Int, Int>,
    directionStops: Map<Int, List<PlainStopWithTime>>,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    schedule: List<PlainSchedule>,
    isLoading: Boolean,
    isFavorite: Boolean,
    /** The direction on show: a live bus's own, else the one picked last. */
    direction: Int,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
    onDirectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    rise: SheetRise = SheetRise.Open,
    bottomInset: Dp = 0.dp,
    onPeekHeightChange: (Dp) -> Unit = {},
) {
    // saved, so a line covered by another screen comes back on the day it was left at;
    // null follows now, onto the new service day at 03:00
    var pickedDay by rememberSaveable(selection.routeId) { mutableStateOf<ServiceDay?>(null) }
    val today = rememberServiceDay()
    val day = pickedDay ?: today
    // where each direction's drum rests; read only inside the timetable, so a scrub recomposes nothing here
    val anchors = rememberSaveable(selection.routeId, stateSaver = TimetableAnchorsSaver) { mutableStateOf(emptyMap<Int, Int>()) }
    var scrolled by remember(selection.routeId) { mutableStateOf(false) }

    val mode = transitMode(selection.routeType)
    val color = Busu.colors.forLine(mode, selection.shortName)
    val isLiveBus = vehicle != null
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val showBuyTickets by rememberUserSettings().showBuyTickets.collectAsState()
    var headerHeight by remember { mutableIntStateOf(0) }
    var ticketsHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    // the peek is the header and the ticket tiles, ending one inset under them;
    // with the tiles off it is the compact header alone. The title can re-wrap as
    // the line loads, so the anchor only moves once the size has settled
    LaunchedEffect(headerHeight, ticketsHeight, showBuyTickets, bottomInset, density) {
        val peek = if (showBuyTickets) {
            if (headerHeight == 0 || ticketsHeight == 0) return@LaunchedEffect
            with(density) { headerHeight.toDp() + ticketsHeight.toDp() } +
                sheetContentPadding().calculateTopPadding() + DS.Space.l
        } else {
            CompactHeaderHeight
        }
        delay(PEEK_SETTLE_MS)
        onPeekHeightChange(peek + bottomInset)
    }
    val compactPx = with(density) { CompactRise.toPx() }
    val compact by remember(rise, showBuyTickets, compactPx) {
        derivedStateOf { !showBuyTickets && rise.rise < compactPx }
    }
    val timetable = if (override.holdLoading || override.forceEmpty) emptyList() else schedule
    val directions = remember(bundle, directionStops) {
        bundle?.trips?.map { it.directionId }?.distinct()?.sorted()?.takeIf { it.isNotEmpty() }
            ?: directionStops.keys.sorted()
    }
    val fallbackHeadsign = stringResource(mode.labelRes)
    val title: (Int) -> RouteTitle = { dir ->
        directionEndpoints(dir, directionStops[dir].orEmpty(), schedule)
            ?.let { if (it.origin == it.destination) RouteTitle.Loop(it.origin) else RouteTitle.Endpoints(it) }
            ?: RouteTitle.Headsign(headsign(dir, bundle, directionStops, route) ?: fallbackHeadsign)
    }
    val timetableDirections = remember(isLiveBus, direction, directions, schedule, directionStops, bundle, route, fallbackHeadsign) {
        timetableDirections(
            directions = if (isLiveBus) listOf(direction) else directions.ifEmpty { listOf(0, 1) },
            schedule = schedule,
            endpoints = { dir -> directionEndpoints(dir, directionStops[dir].orEmpty(), schedule) },
            headsign = { dir -> headsign(dir, bundle, directionStops, route) ?: fallbackHeadsign },
        )
    }

    // the title menu, the swap button and the wheels alike retire the tip that teaches the swap
    val changeDirection: (Int) -> Unit = { picked ->
        if (picked != direction) TipStore.directionChanged()
        onDirectionChange(picked)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // the two forms cross over the sheet's own opaque surface, switched by
        // how tall the sheet is right now rather than by the anchor it rests at
        Crossfade(targetState = compact, animationSpec = DS.Motion.fade(), label = "route sheet header") { compact ->
            RouteSheetHeader(
                shortName = selection.shortName,
                color = color,
                title = title,
                directions = directions,
                displayDirection = direction,
                canSwitchDirection = !isLiveBus && directions.size > 1,
                scrolled = scrolled,
                compact = compact,
                onBack = onBack,
                onClose = onClose,
                onSelectDirection = changeDirection,
                modifier = if (compact) Modifier else Modifier.onSizeChanged { headerHeight = it.height },
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            // a direction flip crossfades the rows inside the list (they're keyed
            // by direction), so the wheel and the scroll position stay put
            RouteContent(
                selection = selection,
                mode = mode,
                color = color,
                direction = direction,
                directions = timetableDirections,
                stops = if (override.holdLoading) emptyList() else directionStops[direction].orEmpty(),
                stopRoutes = stopRoutes,
                schedule = timetable,
                vehicle = vehicle,
                stopMinutes = stopMinutes,
                isLoading = isLoading || override.holdLoading,
                day = day,
                anchors = { anchors.value },
                isFavorite = isFavorite,
                showBuyTickets = showBuyTickets,
                bottomInset = bottomInset,
                onDayChange = { pickedDay = it.takeIf { it != today } },
                onAnchorsChange = { anchors.value = it },
                onToggleFavorite = onToggleFavorite,
                onSelectDirection = changeDirection,
                onSelectConnectingRoute = onSelectConnectingRoute,
                onSelectStop = onSelectStop,
                onScrolledChange = { scrolled = it },
                onTicketsHeightChange = { ticketsHeight = it },
            )
            // rows dissolve into the sheet's bottom edge; at a peek that ends
            // on the ticket tiles there is nothing to dissolve
            val risen by rise.progress(0.dp..FadeRise)
            BottomFade(
                height = BottomFadeHeight,
                bottomInset = bottomInset,
                strength = { if (showBuyTickets) risen else 1f },
                risen = { risen },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * A dissolve into the sheet's surface along its bottom edge, running on
 * through the system bar's [bottomInset], at [strength] 0…1. Until the sheet
 * has [risen] off its peek the inset is solid surface: the peek shows the
 * header and tiles, and nothing of what waits under them. Both read at draw time.
 */
@Composable
private fun BottomFade(
    height: Dp,
    bottomInset: Dp,
    strength: () -> Float,
    risen: () -> Float,
    modifier: Modifier = Modifier,
) {
    val surface = Busu.colors.screen
    val brush = remember(surface) {
        Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface.copy(alpha = 1f - FadeFloor)))
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height + bottomInset)
            .drawBehind {
                drawRect(brush, alpha = strength())
                val inset = bottomInset.toPx()
                drawRect(surface, topLeft = Offset(0f, size.height - inset), alpha = 1f - risen())
            },
    )
}

/** How tall the bottom dissolve stands, from the sheet's bottom edge. */
private val BottomFadeHeight = 56.dp

/** The dissolve never fully hides a row: it stops this short of opaque. */
private const val FadeFloor = 0.3f

/** The fade is in within the first few dp of rise off the peek: what enters
 *  under the ticket tiles is already dissolving. */
internal val FadeRise = DS.Space.xs

private const val PEEK_SETTLE_MS = 150L

/**
 * A lazy scope that counts the items emitted through it and, while [inset] is on,
 * gives each one the sheet's horizontal padding — so the timetable can bleed full
 * width while every other section keeps the inset.
 */
private class SheetLazyListScope(private val scope: LazyListScope) : LazyListScope by scope {
    var count = 0
        private set
    var inset = true
    var fades = true

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        count++
        val inset = inset
        val fades = fades
        scope.item(key, contentType) { SheetInset(inset, fades, raised = contentType === RaisedItem) { content() } }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        this.count += count
        val inset = inset
        val fades = fades
        scope.items(count, key, contentType) { index ->
            SheetInset(inset, fades, raised = contentType(index) === RaisedItem) { itemContent(index) }
        }
    }

    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) {
        count++
        val inset = inset
        val fades = fades
        scope.stickyHeader(key, contentType) { index -> SheetInset(inset, fades, raised = false) { content(index) } }
    }
}

/**
 * Every row that [fades] fades in and out as it comes and goes — a direction flip crossfades the rows keyed by it.
 * A [raised] row draws above its neighbours.
 */
@Composable
private fun LazyItemScope.SheetInset(inset: Boolean, fades: Boolean, raised: Boolean, content: @Composable () -> Unit) {
    val fade = if (fades) DS.Motion.fade<Float>() else null
    Box(
        Modifier
            .then(if (raised) Modifier.zIndex(1f) else Modifier)
            .animateItem(fadeInSpec = fade, placementSpec = null, fadeOutSpec = fade)
            .then(if (inset) Modifier.padding(horizontal = DS.Space.l) else Modifier),
    ) { content() }
}

@Composable
private fun RouteContent(
    selection: RouteSheetSelection,
    mode: TransitMode,
    color: Color,
    direction: Int,
    stops: List<PlainStopWithTime>,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    schedule: List<PlainSchedule>,
    vehicle: Vehicle?,
    stopMinutes: Map<Int, Int>,
    isLoading: Boolean,
    day: ServiceDay,
    anchors: () -> Map<Int, Int>,
    isFavorite: Boolean,
    showBuyTickets: Boolean,
    bottomInset: Dp,
    directions: List<TimetableDirection>,
    onDayChange: (ServiceDay) -> Unit,
    onAnchorsChange: (Map<Int, Int>) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectDirection: (Int) -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
    onScrolledChange: (Boolean) -> Unit,
    onTicketsHeightChange: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    ReportScrolled(listState, onScrolledChange)
    val ticketsBlock: LazyListScopeBlock = {
        buyTicketsSection(
            shortName = selection.shortName,
            mode = mode,
            color = color,
            onHeightChange = onTicketsHeightChange,
        )
    }
    val bus = rememberTimelineBus(stops, vehicle?.id, vehicle?.routeShortName, vehicle?.coordinate, stopMinutes)
    val stopsBlock: LazyListScopeBlock = {
        when {
            stops.isNotEmpty() -> stopsTimelineSection(
                stops = stops,
                color = color,
                routeId = selection.routeId,
                bus = bus,
                stopRoutes = stopRoutes,
                onSelectConnectingRoute = onSelectConnectingRoute,
                onSelectStop = onSelectStop,
            )

            isLoading -> stopsSkeletonSection()
        }
    }
    val timetableBlock: LazyListScopeBlock = {
        timetableSection(
            schedule = schedule,
            isLoading = isLoading,
            directionId = direction,
            directions = directions,
            shortName = selection.shortName,
            color = color,
            day = day,
            isFavorite = isFavorite,
            onDayChange = onDayChange,
            onToggleFavorite = onToggleFavorite,
            onSelectDirection = onSelectDirection,
            anchors = anchors,
            onAnchorsChange = onAnchorsChange,
        )
    }

    // tickets lead, then the timetable, the stops rail last; empty
    // sections drop out entirely so they don't leave a gap behind
    val blocks = buildList {
        if (showBuyTickets) add(ticketsBlock)
        add(timetableBlock)
        if (stops.isNotEmpty() || isLoading) add(stopsBlock)
    }

    val padding = sheetContentPadding(clearFade = true, bottomInset = bottomInset)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
    ) {
        val sheet = SheetLazyListScope(this)
        blocks.forEachIndexed { index, block ->
            sheet.inset = block !== timetableBlock
            // a stop the bus leaves swaps over to the passed ones in place: a fade would ghost
            sheet.fades = block !== stopsBlock || bus == null
            sheet.block()
            sheet.inset = true
            sheet.fades = true
            if (index != blocks.lastIndex) sheet.item(key = "gap-$index") { SectionGap() }
        }
        vehicle?.timestamp?.let { timestamp ->
            sheet.item(key = "last-updated") { LastUpdatedFooter(timestamp) }
        }
    }
}

@Composable
private fun SectionGap() {
    Spacer(Modifier.fillMaxWidth().height(DS.Space.l))
}

/** How the header names a direction: its endpoints, where a loop starts, or a headsign before stops load. */
internal sealed interface RouteTitle {
    data class Endpoints(val endpoints: DirectionEndpoints) : RouteTitle
    data class Loop(val origin: String) : RouteTitle
    data class Headsign(val text: String) : RouteTitle
}

@Composable
internal fun RouteTitle.text(): AnnotatedString = when (this) {
    is RouteTitle.Headsign -> AnnotatedString(text)
    is RouteTitle.Loop -> loopText(origin)
    is RouteTitle.Endpoints -> {
        val to = stringResource(R.string.sheet_route_to)
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(endpoints.origin) }
            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" $to ") }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(endpoints.destination) }
        }
    }
}

/** "to Destination", for the compact header's single line; the headsign alone before the stops load. */
@Composable
private fun RouteTitle.destinationText(): AnnotatedString = when (this) {
    is RouteTitle.Headsign -> AnnotatedString(text)
    is RouteTitle.Loop -> loopText(origin)
    is RouteTitle.Endpoints -> {
        val to = stringResource(R.string.sheet_route_to)
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("$to ") }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(endpoints.destination) }
        }
    }
}

/** "Loop from Origin", for a direction that ends where it starts. */
@Composable
private fun loopText(origin: String): AnnotatedString {
    val loopFrom = stringResource(R.string.sheet_route_loop_from)
    return buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("$loopFrom ") }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(origin) }
    }
}

/**
 * "Origin to / Destination" for a route too long for two lines: the
 * destination keeps a line of its own and the origin gives way in the middle,
 * so where the bus is headed is never cut.
 */
@Composable
private fun TrimmedRouteTitle(endpoints: DirectionEndpoints, color: Color, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleLarge
    val to = stringResource(R.string.sheet_route_to)
    val originLayout = remember { TextLayoutHolder() }
    Column(modifier) {
        Row {
            Text(
                text = endpoints.origin,
                modifier = Modifier.weight(1f, fill = false).hugLines(originLayout),
                style = style,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
                onTextLayout = { originLayout.result = it },
            )
            Text(text = " $to", style = style, fontWeight = FontWeight.Normal, color = color, maxLines = 1, softWrap = false)
        }
        Text(
            text = endpoints.destination,
            style = style,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(style.fontSize * 0.7f, style.fontSize, 1.sp),
        )
    }
}

/** Whether [text] needs more than the header title's two lines at [widthPx]. */
@Composable
private fun overflowsTwoLines(text: AnnotatedString, widthPx: Int): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    return remember(measurer, text, widthPx, style) {
        measurer.measure(text, style, maxLines = 2, constraints = Constraints(maxWidth = widthPx)).hasVisualOverflow
    }
}

/**
 * Back (when pushed onto another screen) · line number · "Origin to
 * Destination" · close. A route view with two directions makes the whole title
 * the direction menu.
 */
@Composable
private fun RouteSheetHeader(
    shortName: String,
    color: Color,
    title: (Int) -> RouteTitle,
    directions: List<Int>,
    displayDirection: Int,
    canSwitchDirection: Boolean,
    scrolled: Boolean,
    compact: Boolean,
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onSelectDirection: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    SheetHeader(
        modifier = modifier,
        scrolled = scrolled,
        compact = compact,
        onBack = onBack,
        onClose = onClose,
        leading = { LineNumber(shortName = shortName, color = color, size = 28.sp) },
    ) {
        DirectionTitle(
            title = title,
            directions = directions,
            displayDirection = displayDirection,
            canSwitch = canSwitchDirection,
            compact = compact,
            color = color,
            onSelectDirection = onSelectDirection,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun DirectionTitle(
    title: (Int) -> RouteTitle,
    directions: List<Int>,
    displayDirection: Int,
    canSwitch: Boolean,
    compact: Boolean,
    color: Color,
    onSelectDirection: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        // two lines tall whatever the title, so a direction flip never resizes
        // the header; a one-line title sits centred in that height
        if (!compact) {
            SheetTitle(
                text = AnnotatedString(" "),
                modifier = Modifier.alpha(0f).clearAndSetSemantics {},
                maxLines = 2,
                minLines = 2,
            )
        }
        // the title wraps over two lines on its own; the chevron keeps a slot at
        // the end, centred on the title like the line number and the close button
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(DS.Radii.pill))
                .clickable(enabled = canSwitch, role = Role.DropdownList) { expanded = true },
            horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val current = title(displayDirection)
            val text = if (compact) current.destinationText() else current.text()
            // the width the chevron leaves, exactly as the Row hands it out
            BoxWithConstraints(Modifier.weight(1f, fill = false)) {
                if (!compact && current is RouteTitle.Endpoints && overflowsTwoLines(text, constraints.maxWidth)) {
                    TrimmedRouteTitle(current.endpoints, color)
                } else {
                    val titleLayout = remember { TextLayoutHolder() }
                    SheetTitle(
                        text = text,
                        modifier = Modifier.hugLines(titleLayout),
                        color = color,
                        maxLines = if (compact) 1 else 2,
                        onTextLayout = { titleLayout.result = it },
                    )
                }
            }
            if (canSwitch) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_chevron_down),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            directions.forEach { direction ->
                val selected = direction == displayDirection
                DropdownMenuItem(
                    text = {
                        Text(
                            text = title(direction).text(),
                            color = if (selected) color else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectDirection(direction)
                    },
                )
            }
        }
    }
}

@Composable
private fun LastUpdatedFooter(timestamp: String) {
    val time = remember(timestamp) {
        runCatching {
            Instant.parse(timestamp).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
        }.getOrNull()
    } ?: return
    Text(
        text = stringResource(R.string.sheet_updated_at, time),
        modifier = Modifier.fillMaxWidth().padding(top = DS.Space.card),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
    )
}

private fun headsign(
    direction: Int,
    bundle: RouteBundle?,
    directionStops: Map<Int, List<PlainStopWithTime>>,
    route: LocalRoute?,
): String? = bundle?.trips?.firstOrNull { it.directionId == direction }?.tripHeadsign
    ?: directionStops[direction]?.lastOrNull()?.stopName
    ?: bundle?.route?.routeLongName
    ?: route?.longName

/**
 * The sheet's scrolling content padding — with [clearFade], enough room under
 * the last row for it to scroll clear of the bottom dissolve — plus the
 * [bottomInset] of a system bar the sheet sits on.
 */
internal fun sheetContentPadding(clearFade: Boolean = false, bottomInset: Dp = 0.dp) = PaddingValues(
    start = DS.Space.l,
    end = DS.Space.l,
    top = DS.Space.s,
    bottom = bottomInset + if (clearFade) BottomFadeHeight + DS.Space.s else DS.Space.xl,
)

/**
 * The wheel's columns. A line whose timetable has a single column gets a single
 * wheel; both are assumed until it loads, so the wheels don't rearrange after.
 * Before the stops load, a direction leaves from where the other one ends.
 */
private fun timetableDirections(
    directions: List<Int>,
    schedule: List<PlainSchedule>,
    endpoints: (Int) -> DirectionEndpoints?,
    headsign: (Int) -> String,
): List<TimetableDirection> {
    val timed = directions.filter { dir -> schedule.any { it.departures(dir, fallingBack = false).isNotEmpty() } }
    return timed.ifEmpty { directions }.map { dir ->
        val ends = endpoints(dir)
        TimetableDirection(
            id = dir,
            origin = ends?.origin ?: headsign(if (dir == 0) 1 else 0),
            destination = ends?.destination ?: headsign(dir),
        )
    }
}

@PreviewLightDark
@Composable
private fun RouteSheetBusPreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            bundle = previewBundle,
            route = null,
            vehicle = previewVehicle,
            stopMinutes = emptyMap(),
            directionStops = mapOf(0 to previewStops),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = true,
            direction = 0,
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onSelectStop = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}

@PreviewLightDark
@Composable
private fun RouteSheetRoutePreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            bundle = previewBundle,
            route = null,
            vehicle = null,
            stopMinutes = emptyMap(),
            directionStops = mapOf(0 to previewStops, 1 to previewStops.reversed()),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = false,
            direction = 0,
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onSelectStop = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
