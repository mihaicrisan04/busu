package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.convex.dto.RouteBundle
import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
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
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/**
 * Where the route detail was opened from. Away from the map the action bar
 * offers a "View on map" shortcut back to the live view.
 */
enum class RoutePresentation { Map, Schedules }

/** The line the sheet is showing — identity plus what it takes to colour it. */
@Immutable
data class RouteSheetSelection(
    val routeId: Int,
    val shortName: String,
    val routeType: Int,
)

private typealias LazyListScopeBlock = LazyListScope.() -> Unit

/**
 * The shared line detail — raised by a bus tap on the map and by a route tap in the
 * schedules tab. Shows one direction at a time; a route view (no live bus) flips
 * directions via the title menu or the action bar's swap. Tapping a stop swaps the
 * content for that stop's arrivals in place rather than pushing a screen, and
 * reports the stop through [onFocusStop] so the host can centre the map and light
 * up its pin. [onShowMap] jumps to the live map with this line selected — offered
 * only when the sheet isn't already on the map. In an [AnchoredSheet], [rise]
 * drives the bottom fade, the toolbar and the compact header, and [bottomInset]
 * is the system bar the sheet's bottom edge sits on.
 */
@Composable
fun RouteSheet(
    selection: RouteSheetSelection,
    presentation: RoutePresentation,
    bundle: RouteBundle?,
    route: LocalRoute?,
    vehicle: Vehicle?,
    directionStops: Map<Int, List<PlainStopWithTime>>,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    schedule: List<PlainSchedule>,
    isLoading: Boolean,
    isFavorite: Boolean,
    initialDirection: Int,
    arrivalsFor: (Int) -> Flow<List<StopArrival>>,
    onToggleFavorite: () -> Unit,
    onClose: () -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onFocusStop: (PlainStopWithTime?) -> Unit,
    onSelectArrival: (StopArrival) -> Unit,
    onDirectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onShowMap: (() -> Unit)? = null,
    rise: SheetRise = SheetRise.Open,
    bottomInset: Dp = 0.dp,
    onPeekHeightChange: (Dp) -> Unit = {},
) {
    var selectedStop by remember(selection.routeId) { mutableStateOf<PlainStopWithTime?>(null) }
    var currentDirection by remember(selection.routeId) { mutableIntStateOf(initialDirection) }
    var day by remember(selection.routeId) { mutableStateOf(ServiceDay.current()) }
    var nextBusRequest by remember(selection.routeId) { mutableIntStateOf(0) }
    var scrolled by remember(selection.routeId) { mutableStateOf(false) }

    val mode = transitModeOf(selection.routeType)
    val color = Busu.colors.forLine(mode, selection.shortName)
    val isLiveBus = vehicle != null
    val override by DebugOverrides.state.collectAsStateWithLifecycle()
    val showBuyTickets by rememberUserSettings().showBuyTickets.collectAsStateWithLifecycle(true)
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
    // a live bus follows its own direction, resolved once the bundle lands; a route
    // view follows the title menu
    val displayDirection = if (isLiveBus) {
        bundle?.activeTrip?.directionId ?: initialDirection
    } else {
        currentDirection
    }
    val directions = remember(bundle, directionStops) {
        bundle?.trips?.map { it.directionId }?.distinct()?.sorted()?.takeIf { it.isNotEmpty() }
            ?: directionStops.keys.sorted()
    }
    val fallbackHeadsign = stringResource(mode.labelRes)
    val title: (Int) -> RouteTitle = { dir ->
        directionEndpoints(dir, directionStops[dir].orEmpty(), schedule)
            ?.let { RouteTitle.Endpoints(it) }
            ?: RouteTitle.Headsign(headsign(dir, bundle, directionStops, route) ?: fallbackHeadsign)
    }
    val selectDirection: (Int) -> Unit = {
        currentDirection = it
        onDirectionChange(it)
    }
    val swapDirection: (() -> Unit)? = directions.firstOrNull { it != currentDirection }
        ?.takeIf { !isLiveBus }
        ?.let { other -> { selectDirection(other) } }
    // "Next bus" only when there is one to land on: a departure still to come
    // today in this direction, or the live bus the sheet was opened for
    val now = rememberMinuteOfDay()
    val hasNextBus = isLiveBus ||
        timetable.forDay(ServiceDay.current())?.departures(displayDirection).orEmpty().any { it.minutesOfDay >= now }

    LaunchedEffect(selection.routeId) {
        Telemetry.track(AnalyticsEvent.LineViewed(selection.shortName, presentation.name.lowercase(), liveBus = isLiveBus))
    }
    LaunchedEffect(selectedStop) {
        onFocusStop(selectedStop)
        if (selectedStop != null) Telemetry.track(AnalyticsEvent.StopViewed(AnalyticsEvent.StopViewOrigin.Line))
    }
    // Android back grammar: back pops the in-place stop detail before anything
    // closes the sheet (the host owns that layer)
    BackHandler(enabled = selectedStop != null) { selectedStop = null }

    Column(modifier = modifier.fillMaxSize()) {
        // the two forms cross over the sheet's own opaque surface, switched by
        // how tall the sheet is right now rather than by the anchor it rests at
        Crossfade(targetState = compact, animationSpec = DS.Motion.fade(), label = "route sheet header") { compact ->
            RouteSheetHeader(
                shortName = selection.shortName,
                color = color,
                stopName = selectedStop?.stopName,
                title = title,
                directions = directions,
                displayDirection = displayDirection,
                canSwitchDirection = !isLiveBus && directions.size > 1,
                scrolled = scrolled,
                compact = compact,
                onBack = { selectedStop = null },
                onClose = onClose,
                onSelectDirection = selectDirection,
                modifier = if (compact) Modifier else Modifier.onSizeChanged { headerHeight = it.height },
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            Crossfade(
                targetState = selectedStop to displayDirection,
                modifier = Modifier.fillMaxSize(),
                animationSpec = DS.Motion.fade(),
                label = "route sheet content",
            ) { (stop, direction) ->
                if (stop != null) {
                    StopArrivalsView(
                        stopId = stop.stopId,
                        arrivalsFor = arrivalsFor,
                        onSelectArrival = { arrival ->
                            // clearing matters when the bus is on this same line: the sheet
                            // isn't re-presented, so it has to swap back to route content here
                            selectedStop = null
                            onSelectArrival(arrival)
                        },
                        contentPadding = sheetContentPadding(bottomInset = bottomInset),
                        onScrolledChange = { scrolled = it },
                    )
                } else {
                    RouteContent(
                        selection = selection,
                        mode = mode,
                        color = color,
                        direction = direction,
                        stops = if (override.holdLoading) emptyList() else directionStops[direction].orEmpty(),
                        stopRoutes = stopRoutes,
                        schedule = timetable,
                        vehicle = vehicle,
                        isLoading = isLoading || override.holdLoading,
                        day = day,
                        isFavorite = isFavorite,
                        showBuyTickets = showBuyTickets,
                        bottomInset = bottomInset,
                        nextBusRequest = nextBusRequest,
                        onDayChange = { day = it },
                        onToggleFavorite = onToggleFavorite,
                        onSelectConnectingRoute = onSelectConnectingRoute,
                        onSelectStop = { selectedStop = it },
                        onScrolledChange = { scrolled = it },
                        onTicketsHeightChange = { ticketsHeight = it },
                    )
                }
            }
            if (selectedStop == null) {
                // rows dissolve under the toolbar instead of running into it; at a
                // peek that ends on the ticket tiles there is nothing to dissolve
                val risen by rise.progress(0.dp..FadeRise)
                BottomFade(
                    height = ToolbarFade,
                    bottomInset = bottomInset,
                    strength = { if (showBuyTickets) risen else 1f },
                    risen = { risen },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            RisingToolbar(
                progress = rise.progress(ToolbarRise),
                visible = selectedStop == null,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RouteActionBar(
                    color = color,
                    onSwapDirection = swapDirection,
                    onShowMap = onShowMap?.takeIf { presentation != RoutePresentation.Map },
                    onNextBus = if (hasNextBus) {
                        {
                            day = ServiceDay.current()
                            nextBusRequest++
                        }
                    } else {
                        null
                    },
                    bottomInset = bottomInset,
                )
            }
        }
    }
}

/**
 * The floating toolbar, faded and lifted in with the sheet's rise; gone at
 * the peek, where there is no room for it under the ticket tiles.
 */
@Composable
private fun RisingToolbar(
    progress: State<Float>,
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shown by remember(progress) { derivedStateOf { progress.value > 0f } }
    val lift = if (rememberAnimationsEnabled()) with(LocalDensity.current) { DS.Space.m.toPx() } else 0f
    // qualified: the enclosing Column's scoped overload would win otherwise
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(DS.Motion.fade()),
        exit = fadeOut(DS.Motion.fade()),
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * lift
        },
    ) {
        if (shown) content()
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

/**
 * The sheet's actions, floating over the content: a toolbar of icon actions
 * (swap, map — each only when it applies) and "Next bus" as the line-coloured
 * primary action whenever there is a next bus to jump to. The favourite star
 * lives on the timetable's title row.
 */
@Composable
private fun RouteActionBar(
    color: Color,
    onSwapDirection: (() -> Unit)?,
    onShowMap: (() -> Unit)?,
    onNextBus: (() -> Unit)?,
    bottomInset: Dp,
) {
    val dark = Busu.colors.isDark
    // floats over the content like FABs; the list's bottom padding lets its
    // last rows scroll clear of the buttons
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DS.Space.l)
            .padding(bottom = DS.Space.l + bottomInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onSwapDirection != null || onShowMap != null) {
            Surface(
                shape = CircleShape,
                color = if (dark) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shadowElevation = 6.dp,
                border = if (dark) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
            ) {
                Row(modifier = Modifier.padding(horizontal = DS.Space.xs)) {
                    if (onSwapDirection != null) {
                        ToolbarAction(R.drawable.ic_sheet_swap_vertical, R.string.sheet_swap_direction, onSwapDirection)
                    }
                    if (onShowMap != null) {
                        ToolbarAction(R.drawable.ic_sheet_map, R.string.sheet_view_on_map, onShowMap)
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (onNextBus != null) {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.sheet_next_bus)) },
                icon = { Icon(painterResource(R.drawable.ic_sheet_clock), contentDescription = null) },
                onClick = onNextBus,
                modifier = Modifier.height(ActionBarHeight),
                shape = CircleShape,
                containerColor = color,
                contentColor = readableOn(color, Busu.colors.ink),
            )
        }
    }
}

private val ActionBarHeight = 48.dp
private val ActionBarClearance = ActionBarHeight + DS.Space.l

/** How tall the bottom dissolve stands, from the sheet's bottom edge. */
private val ToolbarFade = 56.dp

/** The dissolve never fully hides a row: it stops this short of opaque. */
private const val FadeFloor = 0.3f

/** The fade is in within the first few dp of rise off the peek: what enters
 *  under the ticket tiles is already dissolving. */
private val FadeRise = DS.Space.xs

/** The toolbar follows once the sheet has risen enough to fit it under the
 *  ticket tiles, and is fully in one toolbar height later. */
private val ToolbarRise = ActionBarClearance..ActionBarClearance + ActionBarHeight

/** Below this much rise off a header-only peek, the header keeps its compact form. */
private val CompactRise = 48.dp

private const val PEEK_SETTLE_MS = 150L

/** White or ink, whichever contrasts more — the line shades go light in dark mode. */
private fun readableOn(background: Color, ink: Color): Color {
    fun contrast(foreground: Color): Float {
        val (light, dark) = listOf(foreground.luminance(), background.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }
    return if (contrast(Color.White) >= contrast(ink)) Color.White else ink
}

@Composable
private fun ToolbarAction(iconRes: Int, descriptionRes: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painter = painterResource(iconRes), contentDescription = stringResource(descriptionRes))
    }
}

/**
 * A lazy scope that counts the items emitted through it and, while [inset] is on,
 * gives each one the sheet's horizontal padding — so the timetable can bleed full
 * width while every other section keeps the inset.
 */
private class SheetLazyListScope(private val scope: LazyListScope) : LazyListScope by scope {
    var count = 0
        private set
    var inset = true

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        count++
        val inset = inset
        scope.item(key, contentType) { SheetInset(inset) { content() } }
    }

    override fun items(
        count: Int,
        key: ((index: Int) -> Any)?,
        contentType: (index: Int) -> Any?,
        itemContent: @Composable LazyItemScope.(index: Int) -> Unit,
    ) {
        this.count += count
        val inset = inset
        scope.items(count, key, contentType) { index -> SheetInset(inset) { itemContent(index) } }
    }

    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) {
        count++
        val inset = inset
        scope.stickyHeader(key, contentType) { index -> SheetInset(inset) { content(index) } }
    }
}

@Composable
private fun SheetInset(inset: Boolean, content: @Composable () -> Unit) {
    if (inset) Box(Modifier.padding(horizontal = DS.Space.l)) { content() } else content()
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
    isLoading: Boolean,
    day: ServiceDay,
    isFavorite: Boolean,
    showBuyTickets: Boolean,
    bottomInset: Dp,
    nextBusRequest: Int,
    onDayChange: (ServiceDay) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
    onScrolledChange: (Boolean) -> Unit,
    onTicketsHeightChange: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    ReportScrolled(listState, onScrolledChange, dividerKey = TimetableLegendKey)
    val rowHalfHeight = with(LocalDensity.current) { 23.dp.roundToPx() }
    // resolved while the list content is emitted, so sections ahead of the
    // timetable can come and go without moving the scroll target
    var timetableHeaderIndex by remember { mutableIntStateOf(0) }
    // "Next bus": the host has already flipped the day tab to today; centre the
    // hour row holding today's next departure, or land on the timetable title
    // when today's service is done. Only a fresh tap scrolls — a crossfade
    // re-creating this content must not replay the last request
    var handledRequest by remember { mutableIntStateOf(nextBusRequest) }
    LaunchedEffect(nextBusRequest) {
        if (nextBusRequest == handledRequest) return@LaunchedEffect
        handledRequest = nextBusRequest
        val today = schedule.forDay(ServiceDay.current())?.departures(direction).orEmpty()
        val now = minuteOfDayNow()
        val hours = today.map { it.hour }.distinct().sorted()
        val position = today.firstOrNull { it.minutesOfDay >= now }?.let { hours.indexOf(it.hour) }
        if (position == null) {
            listState.animateScrollToItem(timetableHeaderIndex)
        } else {
            val centre = listState.layoutInfo.viewportSize.height / 2 - rowHalfHeight
            listState.animateScrollToItem(timetableHeaderIndex + TimetableHourRowsOffset + position, -centre)
        }
    }

    val ticketsBlock: LazyListScopeBlock = {
        buyTicketsSection(
            shortName = selection.shortName,
            mode = mode,
            color = color,
            onHeightChange = onTicketsHeightChange,
        )
    }
    val stopsBlock: LazyListScopeBlock = {
        when {
            stops.isNotEmpty() -> stopsTimelineSection(
                stops = stops,
                color = color,
                routeId = selection.routeId,
                vehicleCoordinate = vehicle?.coordinate,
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
            shortName = selection.shortName,
            mode = mode,
            color = color,
            day = day,
            isFavorite = isFavorite,
            onDayChange = onDayChange,
            onToggleFavorite = onToggleFavorite,
        )
    }

    // tickets lead, then the timetable, the stops rail last; empty
    // sections drop out entirely so they don't leave a gap behind
    val blocks = buildList {
        if (showBuyTickets) add(ticketsBlock)
        add(timetableBlock)
        if (stops.isNotEmpty() || isLoading) add(stopsBlock)
    }

    val padding = sheetContentPadding(clearActionBar = true, bottomInset = bottomInset)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
    ) {
        val sheet = SheetLazyListScope(this)
        blocks.forEachIndexed { index, block ->
            if (block === timetableBlock) timetableHeaderIndex = sheet.count
            sheet.inset = block !== timetableBlock
            sheet.block()
            sheet.inset = true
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

/** How the header names a direction: its endpoints, or a headsign before stops load. */
private sealed interface RouteTitle {
    data class Endpoints(val endpoints: DirectionEndpoints) : RouteTitle
    data class Headsign(val text: String) : RouteTitle
}

@Composable
private fun RouteTitle.text(): AnnotatedString = when (this) {
    is RouteTitle.Headsign -> AnnotatedString(text)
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
    is RouteTitle.Endpoints -> {
        val to = stringResource(R.string.sheet_route_to)
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append("$to ") }
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(endpoints.destination) }
        }
    }
}

/**
 * Line number · "Origin to Destination" · close; while a stop is open, back ·
 * stop name · close. A route view with two directions makes the whole title the
 * direction menu.
 */
@Composable
private fun RouteSheetHeader(
    shortName: String,
    color: Color,
    stopName: String?,
    title: (Int) -> RouteTitle,
    directions: List<Int>,
    displayDirection: Int,
    canSwitchDirection: Boolean,
    scrolled: Boolean,
    compact: Boolean,
    onBack: () -> Unit,
    onClose: () -> Unit,
    onSelectDirection: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val titleLines = if (compact) 1 else 2
    SheetHeader(
        modifier = modifier,
        scrolled = scrolled,
        compact = compact,
        onClose = onClose,
        leading = {
            if (stopName != null) {
                IconButton(onClick = onBack, modifier = Modifier.padding(start = DS.Space.s)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sheet_arrow_back),
                        contentDescription = stringResource(R.string.sheet_back_to_line),
                    )
                }
            } else {
                LineNumber(
                    shortName = shortName,
                    color = color,
                    size = 28.sp,
                    modifier = Modifier.padding(start = DS.Space.l),
                )
            }
        },
    ) {
        if (stopName != null) {
            SheetTitle(stopName, Modifier.weight(1f), maxLines = titleLines)
        } else {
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
    Box(modifier = modifier) {
        // the title wraps over two lines on its own; the chevron keeps a slot at
        // the end, centred on the title like the line number and the close button
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(DS.Radii.pill))
                .clickable(enabled = canSwitch, role = Role.DropdownList) { expanded = true },
            horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val titleLayout = remember { TextLayoutHolder() }
            val text = title(displayDirection).let { if (compact) it.destinationText() else it.text() }
            SheetTitle(
                text = text,
                modifier = Modifier.weight(1f, fill = false).hugLines(titleLayout),
                color = color,
                maxLines = if (compact) 1 else 2,
                onTextLayout = { titleLayout.result = it },
            )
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
 * The sheet's scrolling content padding — with [clearActionBar], enough room
 * under the last row for it to scroll clear of the action bar — plus the
 * [bottomInset] of a system bar the sheet sits on.
 */
internal fun sheetContentPadding(clearActionBar: Boolean = false, bottomInset: Dp = 0.dp) = PaddingValues(
    start = DS.Space.l,
    end = DS.Space.l,
    top = DS.Space.s,
    bottom = bottomInset + if (clearActionBar) ActionBarClearance + DS.Space.l else DS.Space.xl,
)

@PreviewLightDark
@Composable
private fun RouteSheetMapPreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            presentation = RoutePresentation.Map,
            bundle = previewBundle,
            route = null,
            vehicle = previewVehicle,
            directionStops = mapOf(0 to previewStops),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = true,
            initialDirection = 0,
            arrivalsFor = { previewArrivalsFlow },
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onFocusStop = {},
            onSelectArrival = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}

@PreviewLightDark
@Composable
private fun RouteSheetSchedulesPreview() {
    BusuTheme {
        RouteSheet(
            selection = previewSelection,
            presentation = RoutePresentation.Schedules,
            bundle = previewBundle,
            route = null,
            vehicle = null,
            directionStops = mapOf(0 to previewStops, 1 to previewStops.reversed()),
            stopRoutes = previewStopRoutes,
            schedule = previewSchedule,
            isLoading = false,
            isFavorite = false,
            initialDirection = 0,
            arrivalsFor = { previewArrivalsFlow },
            onToggleFavorite = {},
            onClose = {},
            onSelectConnectingRoute = {},
            onFocusStop = {},
            onSelectArrival = {},
            onDirectionChange = {},
            modifier = Modifier.background(Busu.colors.screen),
        )
    }
}
