package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.ConnectingRoute
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.model.BusProgress
import com.mihaicrisan.busucluj.data.model.Coordinate
import com.mihaicrisan.busucluj.data.model.busProgress
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.baseline
import com.mihaicrisan.busucluj.design.Skeleton
import com.mihaicrisan.busucluj.design.SkeletonRow
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.TabularDigits
import com.mihaicrisan.busucluj.design.TransitMode
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.design.transitMode
import com.mihaicrisan.busucluj.map.BusDot
import com.mihaicrisan.busucluj.map.BusDotSize
import com.mihaicrisan.busucluj.map.darkened
import com.mihaicrisan.busucluj.station.shortMinutes

private const val CollapsedChipCount = 4
private val DotSize = 22.dp
private val RailLineWidth = 10.dp
private val DotCenterY = 12.dp
private val RowMinHeight = 46.dp
private val PassedRowMinHeight = 34.dp
private val BusGapHeight = 56.dp
private val PillMinHeight = 38.dp
private const val FoldBlurRadius = 6

/** Items of this content type draw above their neighbours: the bus marker rides down onto the next stop's dot. */
internal object RaisedItem

/** A live bus on the timeline: its line number, where it is along the stops, and its minutes to the stops ahead. */
@Stable
internal class TimelineBus(
    val label: String,
    val progress: BusProgress,
    val stopMinutes: Map<Int, Int>,
    val fold: PassedFold,
)

/** Whether the stops behind the bus are unfolded. */
@Stable
internal class PassedFold {
    var isOpen by mutableStateOf(false)
}

/** Where the bus last was, for [busProgress] to continue from: a plain field, written as each position is placed. */
private class SettledProgress(var progress: BusProgress? = null)

/** The bus last on the timeline: a plain field, written as each bus is placed. */
private class LastBus(var id: String? = null)

/**
 * The bus [id] labelled [label] at [coordinate] along [stops], continuing from where it was at the last position; null
 * without one. Another bus starts from its own position and fold; the same bus back after a gap in the feed keeps both.
 */
@Composable
internal fun rememberTimelineBus(
    stops: List<PlainStopWithTime>,
    id: String?,
    label: String?,
    coordinate: Coordinate?,
    stopMinutes: Map<Int, Int>,
): TimelineBus? {
    val lastBus = remember(stops) { LastBus() }
    if (id != null) lastBus.id = id
    val busId = lastBus.id
    val settled = remember(stops, busId) { SettledProgress() }
    val fold = remember(stops, busId) { PassedFold() }
    val progress = remember(stops, busId, coordinate) {
        coordinate?.let { stops.busProgress(it, previous = settled.progress).also { settled.progress = it } }
    }
    if (label == null || progress == null) return null
    return TimelineBus(label, progress, stopMinutes, fold)
}

/**
 * The line's stops as a vertical timeline on a line-coloured rail. A plain route shows every stop with its scheduled
 * time. A live [bus] sits on the rail between the stops it left behind (grey, one item, folded after the first) and
 * the ones ahead, which carry its ETAs. Emitted as lazy items so a long line stays cheap while the sheet is dragged;
 * as the bus moves a stop only ever leaves the top of the ones ahead, and no item changes place.
 */
internal fun LazyListScope.stopsTimelineSection(
    stops: List<PlainStopWithTime>,
    color: Color,
    routeId: Int,
    bus: TimelineBus?,
    stopRoutes: Map<Int, List<ConnectingRoute>>,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: (PlainStopWithTime) -> Unit,
) {
    item(key = "stops-header") { StopsHeader(stops.size) }
    val last = stops.lastIndex
    val row: @Composable (Int, RowState, RailLook) -> Unit = { index, state, rail ->
        val stop = stops[index]
        val passed = state == RowState.PASSED
        StopTimelineRow(
            stop = stop,
            color = color,
            state = state,
            rail = rail,
            trailing = if (passed) "" else stopTrailingText(stops, index, bus),
            connections = if (passed) emptyList() else connections(stopRoutes[stop.stopId], routeId),
            onSelectConnectingRoute = onSelectConnectingRoute,
            onSelectStop = { onSelectStop(stop) },
        )
    }
    if (bus == null) {
        items(stops.size, key = { stops[it].id }) { index ->
            row(
                index,
                RowState.UPCOMING,
                RailLook(
                    above = if (index == 0) Segment.NONE else Segment.AHEAD,
                    below = if (index == last) Segment.NONE else Segment.AHEAD,
                    dot = if (index == 0 || index == last) Dot.FILLED else Dot.HOLLOW,
                ),
            )
        }
        return
    }
    val passed = bus.progress.passedCount.coerceAtMost(stops.size)
    val atStop = bus.progress == BusProgress.At(passed)
    if (passed > 0) {
        item(key = "stops-passed") {
            PassedStops(0 until passed, bus.fold) { index ->
                row(index, RowState.PASSED, RailLook(Segment.NONE, Segment.NONE, if (index == 0) Dot.ORIGIN else Dot.PASSED))
            }
        }
    }
    item(key = "stops-bus", contentType = RaisedItem) {
        BusGap(bus.label, busDescription(stops, bus), color, atStop)
    }
    items(stops.size - passed, key = { stops[passed + it].id }) { offset ->
        val index = passed + offset
        val isNext = index == passed
        row(
            index,
            if (isNext) RowState.NEXT else RowState.UPCOMING,
            RailLook(
                above = when {
                    index == 0 -> Segment.NONE
                    isNext && atStop -> Segment.TRAVELLED
                    else -> Segment.AHEAD
                },
                below = if (index == last) Segment.NONE else Segment.AHEAD,
                dot = if (isNext || index == last) Dot.FILLED else Dot.HOLLOW,
            ),
        )
    }
}

/** "Stops" with how many there are right after it, in a lighter tone. */
@Composable
private fun StopsHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = DS.Space.s),
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        SectionTitle(stringResource(R.string.sheet_stops), Modifier.alignBy(FirstBaseline))
        Text(
            text = count.toString(),
            modifier = Modifier.alignBy(FirstBaseline),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TabularDigits),
            color = TertiaryText,
        )
    }
}

private val TertiaryText: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

@Composable
private fun busDescription(stops: List<PlainStopWithTime>, bus: TimelineBus): String = when (val progress = bus.progress) {
    is BusProgress.At -> stringResource(R.string.sheet_bus_at_stop, bus.label, stops[progress.index].stopName)
    is BusProgress.Between ->
        stringResource(R.string.sheet_bus_between_stops, bus.label, stops[progress.after].stopName, stops[progress.after + 1].stopName)
}

/** The rail and stops in blocks, below the real title, while the bundle loads. */
internal fun LazyListScope.stopsSkeletonSection(count: Int = 6) {
    item(key = "stops-header") {
        SectionTitle(stringResource(R.string.sheet_stops), Modifier.padding(bottom = DS.Space.s))
    }
    items(count, key = { "stop-skeleton-$it" }) { index ->
        SkeletonRow(index, Modifier.animateItem()) {
            StopSkeletonRow(index, isFirst = index == 0, isLast = index == count - 1)
        }
    }
}

/** [StopTimelineRow]'s geometry in the skeleton tone: rail, dot, name and time. */
@Composable
private fun StopSkeletonRow(index: Int, isFirst: Boolean, isLast: Boolean) {
    val fill = Busu.colors.skeletonFill
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = RowMinHeight)
            .drawBehind {
                // one path, so the translucent dot and rail don't darken where they overlap
                val centerX = DotSize.toPx() / 2f
                val dotY = DotCenterY.toPx()
                val lineWidth = RailLineWidth.toPx()
                val rail = Path().apply {
                    addRect(
                        Rect(
                            left = centerX - lineWidth / 2f,
                            top = if (isFirst) dotY else 0f,
                            right = centerX + lineWidth / 2f,
                            bottom = if (isLast) dotY else size.height,
                        ),
                    )
                }
                val dot = Path().apply { addOval(Rect(Offset(centerX, dotY), DotSize.toPx() / 2f)) }
                drawPath(Path.combine(PathOperation.Union, rail, dot), fill)
            }
            .padding(start = DotSize + DS.Space.card, bottom = DS.Space.m),
        verticalAlignment = Alignment.Top,
    ) {
        SkeletonText(
            MaterialTheme.typography.titleMedium,
            height = 11.dp,
            modifier = Modifier.weight(1f),
            widthFraction = Skeleton.width(index),
        )
        Spacer(Modifier.width(DS.Space.s))
        SkeletonText(MaterialTheme.typography.bodyMedium, height = 10.dp, width = 36.dp)
    }
}

/**
 * Live bus → its minutes to the stop, or without them the gap between the stop's scheduled time and that of the
 * stop it's at or just left. Plain route → the clock time.
 */
@Composable
private fun stopTrailingText(stops: List<PlainStopWithTime>, index: Int, bus: TimelineBus?): String {
    val resources = LocalResources.current
    bus?.stopMinutes?.get(stops[index].stopId)?.let { return resources.shortMinutes(it) }
    val base = bus?.let { serviceMinutes(stops[it.progress.leg.coerceAtMost(stops.lastIndex)].arrivalTime) }
    val target = serviceMinutes(stops[index].arrivalTime)
    if (base == null || target == null) return clockText(stops[index].arrivalTime)
    return resources.shortMinutes((target - base).coerceAtLeast(0))
}

/** Other lines at a stop — this one dropped, tram/trolley before bus, then by name. */
private fun connections(all: List<ConnectingRoute>?, routeId: Int): List<ConnectingRoute> =
    all.orEmpty()
        .filter { it.routeId != routeId }
        .sortedWith(compareBy({ it.routeType }, { it.routeShortName }))

private enum class RowState {
    PASSED,

    /** The stop the bus is at or heading to: its time takes the line's colour. */
    NEXT,
    UPCOMING,
}

/** A row's piece of rail: behind the bus it's grey, ahead of it (or on a plain route) the line's colour. */
private enum class Segment { NONE, TRAVELLED, AHEAD }

private enum class Dot {
    /** The first stop, once the bus has left it. */
    ORIGIN,
    PASSED,

    /** The next stop and the termini. */
    FILLED,
    HOLLOW,
    NONE,
}

/** One row's piece of the rail: the line above and below its dot, and the dot. */
private data class RailLook(val above: Segment, val below: Segment, val dot: Dot)

private class RailColors(val line: Color, val travelled: Color, val passedDot: Color, val background: Color)

@Composable
private fun railColors(line: Color) = RailColors(
    line = line,
    travelled = Busu.colors.railTravelled,
    passedDot = MaterialTheme.colorScheme.outline,
    background = Busu.colors.cardInterior,
)

/** Draws [look] down the row's full height, its dot [DotCenterY] from the top. Decorative: no semantics. */
private fun DrawScope.drawRail(look: RailLook, colors: RailColors) {
    val centerX = DotSize.toPx() / 2f
    val dotY = DotCenterY.toPx()
    val lineWidth = RailLineWidth.toPx()
    fun segment(segment: Segment, top: Float, bottom: Float) {
        val fill = when (segment) {
            Segment.NONE -> return
            Segment.TRAVELLED -> colors.travelled
            Segment.AHEAD -> colors.line
        }
        drawRect(fill, topLeft = Offset(centerX - lineWidth / 2f, top), size = Size(lineWidth, bottom - top))
    }
    segment(look.above, 0f, dotY)
    segment(look.below, dotY, size.height)
    val center = Offset(centerX, dotY)
    fun ring(diameter: Dp, stroke: Color) {
        val radius = diameter.toPx() / 2f
        val width = 4.dp.toPx()
        drawCircle(colors.background, radius, center)
        drawCircle(stroke, radius - width / 2f, center, style = Stroke(width))
    }
    when (look.dot) {
        Dot.NONE -> Unit
        Dot.ORIGIN -> ring(18.dp, colors.passedDot)
        Dot.PASSED -> drawCircle(colors.passedDot, 7.dp.toPx(), center)
        Dot.FILLED -> {
            drawCircle(colors.line, DotSize.toPx() / 2f, center)
            drawCircle(colors.background, 4.dp.toPx(), center)
        }
        Dot.HOLLOW -> ring(18.dp, colors.line)
    }
}

/**
 * The bus on the rail, just above the stop it's heading to or standing at: the map's selected bus marker. On its way
 * it sits in the middle of an empty stretch of rail; at the stop the stretch closes and the marker rides down onto
 * the stop's dot, the same marker all along.
 */
@Composable
private fun BusGap(label: String, description: String, color: Color, atStop: Boolean) {
    val spec: FiniteAnimationSpec<Dp> = if (rememberAnimationsEnabled()) DS.Motion.snappy() else tween(DS.Motion.QuickMillis)
    val height by animateDpAsState(if (atStop) 0.dp else BusGapHeight, spec, label = "busGapHeight")
    val markerY by animateDpAsState(if (atStop) DotCenterY else BusGapHeight / 2, spec, label = "busMarkerY")
    val travelled = Busu.colors.railTravelled
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .zIndex(1f)
            .fillMaxWidth()
            .height(height)
            .drawBehind {
                val centerX = DotSize.toPx() / 2f
                val lineWidth = RailLineWidth.toPx()
                val half = size.height / 2f
                drawRect(travelled, Offset(centerX - lineWidth / 2f, 0f), Size(lineWidth, half))
                drawRect(color, Offset(centerX - lineWidth / 2f, half), Size(lineWidth, size.height - half))
            },
    ) {
        BusDot(
            shortName = label,
            ring = color.darkened(0.14f),
            core = color,
            content = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .offset {
                    with(density) {
                        IntOffset(
                            ((DotSize - BusDotSize) / 2).roundToPx(),
                            (markerY - BusDotSize / 2).roundToPx(),
                        )
                    }
                }
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .shadow(4.dp, CircleShape)
                .clearAndSetSemantics { contentDescription = description },
        )
    }
}

/**
 * The stops behind the bus on one grey rail: the first, then the rest, which fold behind an "N stops passed" pill
 * once there are two or more. One item with one piece of rail, so the rail grows and shrinks with its stops.
 */
@Composable
private fun PassedStops(stops: IntRange, fold: PassedFold, row: @Composable (Int) -> Unit) {
    val folded = stops.drop(1)
    val animated = rememberAnimationsEnabled()
    // a stop the bus has only now left is simply there, where it was as a stop ahead
    val shown = remember { IntRangeRef(stops) }
    val busMoved = shown.range != stops
    SideEffect { shown.range = stops }
    val travelled = Busu.colors.railTravelled
    Column(
        modifier = Modifier.fillMaxWidth().drawBehind {
            val centerX = DotSize.toPx() / 2f
            val lineWidth = RailLineWidth.toPx()
            val top = DotCenterY.toPx()
            drawRect(travelled, Offset(centerX - lineWidth / 2f, top), Size(lineWidth, size.height - top))
        },
    ) {
        row(stops.first)
        AnimatedVisibility(
            visible = folded.size >= 2,
            // folding stops slide in and out under the pill, so a quick second tap still reaches it
            modifier = Modifier.zIndex(1f),
            enter = fadeIn(DS.Motion.fade()),
            exit = fadeOut(DS.Motion.fade()),
        ) {
            PassedPill(folded.size, fold.isOpen) { fold.isOpen = !fold.isOpen }
        }
        AnimatedVisibility(
            visible = folded.size == 1 || fold.isOpen,
            enter = when {
                busMoved -> EnterTransition.None
                animated -> expandVertically(foldSpring(), expandFrom = Alignment.Top, clip = false)
                else -> expandVertically(snap(), clip = false) + fadeIn(tween(DS.Motion.QuickMillis))
            },
            exit = when {
                busMoved -> ExitTransition.None
                animated -> shrinkVertically(foldSpring(), shrinkTowards = Alignment.Top, clip = false)
                else -> fadeOut(tween(DS.Motion.QuickMillis)) + shrinkVertically(snap(), clip = false)
            },
        ) {
            Column {
                folded.forEachIndexed { position, index ->
                    key(index) {
                        FoldReveal(if (animated) PassedRowMinHeight * (position + 1) else 0.dp, animated) { row(index) }
                    }
                }
            }
        }
    }
}

private class IntRangeRef(var range: IntRange)

/** The fold's slightly bouncy spring: iOS's `spring(duration: 0.45, bounce: 0.25)`. */
private fun <T> foldSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)

/** A passed stop unfolding from the pill: it starts [distance] above its place, faded and blurred, and settles into its row. */
@Composable
private fun AnimatedVisibilityScope.FoldReveal(distance: Dp, animated: Boolean, content: @Composable () -> Unit) {
    val shown by transition.animateFloat(
        transitionSpec = { if (animated) foldSpring() else tween(DS.Motion.QuickMillis) },
        label = "foldReveal",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val hidden = 1f - shown
    val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
    Box(
        Modifier
            .graphicsLayer {
                alpha = shown.coerceIn(0f, 1f)
                translationY = -distance.toPx() * hidden
            }
            .then(if (animated && hidden > 0.01f) Modifier.blur((FoldBlurRadius * hidden.coerceIn(0f, 1f)).dp) else Modifier)
            .then(if (settled) Modifier else Modifier.swallowTouches()),
    ) { content() }
}

/** Takes every touch on the area before its content sees it: a stop still folding isn't where it looks. */
private fun Modifier.swallowTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

/** "N stops passed" with a chevron that turns as the stops unfold. */
@Composable
private fun PassedPill(count: Int, isOpen: Boolean, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, DS.Motion.snappy(), label = "passedChevron")
    val content = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PillMinHeight)
            .padding(start = DotSize + DS.Space.card - 2.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .semantics {
                    val toggle = { onClick(); true }
                    if (isOpen) collapse(action = toggle) else expand(action = toggle)
                }
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(horizontal = DS.Space.m, vertical = DS.Space.xs),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RollingText(pluralStringResource(R.plurals.sheet_stops_passed, count, count)) {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TabularDigits),
                    fontWeight = FontWeight.Bold,
                    color = content,
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_sheet_chevron_down),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(12.dp).rotate(turn),
            )
        }
    }
}

/**
 * One stop: a bold continuous rail with its dot painted behind the row, the tappable name with its time and chevron
 * hugging it, and chips for the other lines serving it. A stop behind the bus is a quieter grey row.
 */
@Composable
private fun StopTimelineRow(
    stop: PlainStopWithTime,
    color: Color,
    state: RowState,
    rail: RailLook,
    trailing: String,
    connections: List<ConnectingRoute>,
    onSelectConnectingRoute: (Int) -> Unit,
    onSelectStop: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val passed = state == RowState.PASSED
    val railColors = railColors(color)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (passed) PassedRowMinHeight else RowMinHeight)
            .drawBehind { drawRail(rail, railColors) }
            .padding(start = DotSize + DS.Space.card, bottom = if (passed) DS.Space.s else DS.Space.m),
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        val nameStyle = if (passed) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium) else MaterialTheme.typography.titleMedium
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = if (passed) DotCenterY * 2 else 0.dp)
                .clickable(onClick = onSelectStop),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = if (passed) Alignment.CenterVertically else Alignment.Top,
        ) {
            val nameLayout = remember { TextLayoutHolder() }
            Text(
                text = stop.stopName,
                modifier = Modifier.weight(1f, fill = false).hugLines(nameLayout).alignBy(FirstBaseline),
                style = nameStyle,
                color = if (passed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { nameLayout.result = it },
            )
            if (trailing.isNotEmpty()) {
                val etaStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TabularDigits, fontWeight = FontWeight.SemiBold)
                RollingText(trailing, Modifier.alignBy(FirstBaseline).baseline(etaStyle)) {
                    Text(
                        text = it,
                        style = etaStyle,
                        color = if (state == RowState.NEXT) color else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (!passed) {
                // centred on the name's first line, so a wrapped name doesn't drag it down
                Box(
                    modifier = Modifier.height(with(LocalDensity.current) { nameStyle.lineHeight.toDp() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sheet_chevron_right),
                        contentDescription = null,
                        tint = TertiaryText,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        if (connections.isNotEmpty()) {
            val shown = if (expanded) connections else connections.take(CollapsedChipCount)
            val overflow = connections.size - shown.size
            FlowRow(
                modifier = Modifier.fillMaxWidth().animateContentSize(DS.Motion.snappy()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shown.forEach { route ->
                    ConnectingRouteChip(route) { onSelectConnectingRoute(route.routeId) }
                }
                if (overflow > 0 || expanded) {
                    MoreChip(expanded = expanded, overflow = overflow) { expanded = !expanded }
                }
            }
        }
    }
}

/** A line serving a stop — its number in the line's colour on a soft tint; tappable with [onClick]. */
@Composable
internal fun ConnectingRouteChip(route: ConnectingRoute, onClick: (() -> Unit)? = null) {
    TintChip(
        text = route.routeShortName,
        label = stringResource(R.string.line_content_description, route.routeShortName),
        color = Busu.colors.forLine(transitMode(route.routeType), route.routeShortName),
        fillAlpha = 0.14f,
        borderAlpha = 0.28f,
        onClick = onClick,
    )
}

/** The "+N" / "less" expander for a stop's overflowing connecting lines. */
@Composable
private fun MoreChip(expanded: Boolean, overflow: Int, onClick: () -> Unit) {
    TintChip(
        text = if (expanded) stringResource(R.string.sheet_less) else "+$overflow",
        label = stringResource(if (expanded) R.string.sheet_show_fewer_lines else R.string.sheet_show_more_lines),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fillAlpha = 0.16f,
        borderAlpha = 0.25f,
        onClick = onClick,
    )
}

/** A capsule of [color] text on a tint of it, read out as [label]. */
@Composable
private fun TintChip(text: String, label: String, color: Color, fillAlpha: Float, borderAlpha: Float, onClick: (() -> Unit)?) {
    Text(
        text = text,
        modifier = Modifier
            .clearAndSetSemantics { contentDescription = label }
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(color.copy(alpha = fillAlpha), CircleShape)
            .border(1.dp, color.copy(alpha = borderAlpha), CircleShape)
            .padding(horizontal = DS.Space.s, vertical = DS.Space.xs),
        color = color,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
    )
}

@Composable
private fun StopsTimelinePreview(busAt: Coordinate?) {
    BusuTheme {
        val color = Busu.colors.forLine(TransitMode.TROLLEYBUS, "31")
        val bus = rememberTimelineBus(previewStops, "preview", "31", busAt, mapOf(previewStops[4].stopId to 3, previewStops[5].stopId to 9))
        LazyColumn(modifier = Modifier.background(Busu.colors.screen).padding(DS.Space.l)) {
            stopsTimelineSection(
                stops = previewStops,
                color = color,
                routeId = PreviewRouteId,
                bus = bus,
                stopRoutes = previewStopRoutes,
                onSelectConnectingRoute = {},
                onSelectStop = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun StopsTimelineRoutePreview() {
    StopsTimelinePreview(busAt = null)
}

@PreviewLightDark
@Composable
private fun StopsTimelineLivePreview() {
    StopsTimelinePreview(busAt = previewStops[3].coordinate)
}
