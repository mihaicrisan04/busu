package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/**
 * A direction of the line as the timetable shows it: the terminal its departures
 * leave from, the way Cluj's printed timetables label them, and where it ends.
 */
@Immutable
internal data class TimetableDirection(val id: Int, val origin: String, val destination: String)

@Immutable
internal data class WheelColumn(val direction: TimetableDirection, val departures: List<Departure>)

private val RowHeight = 44.dp
private val WheelWidth = 112.dp
private const val VisibleRows = 4

/**
 * Today's departures as side-by-side wheels, one per direction, each settled on
 * that direction's next departure: one past departure above it, two upcoming
 * below. Each wheel hangs between the terminal its times leave from and the one
 * the direction ends at. The wheels are narrow and centred so the page still
 * scrolls from the space around them. Tapping a wheel or its terminals selects
 * that direction. Twin of iOS `DepartureWheel`.
 */
@Composable
internal fun DepartureWheel(
    columns: List<WheelColumn>,
    selected: Int,
    color: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = rememberMinuteOfDay()
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        columns.forEach { column ->
            val select = { onSelect(column.direction.id) }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
            ) {
                Terminal(column.direction, origin = true, selected = column.direction.id == selected, color, select)
                Box(
                    modifier = Modifier
                        .width(WheelWidth)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = select),
                ) {
                    WheelColumnContent(column.departures, now)
                }
                Terminal(column.direction, origin = false, selected = column.direction.id == selected, color, select)
            }
        }
    }
}

/**
 * The selected direction's origin in the line colour and its destination in grey
 * beneath the wheel; the other direction's both fainter.
 */
@Composable
private fun Terminal(
    direction: TimetableDirection,
    origin: Boolean,
    selected: Boolean,
    color: Color,
    onSelect: () -> Unit,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val tint by animateColorAsState(
        when {
            selected && origin -> color
            selected -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> onSurface.copy(alpha = FaintAlpha)
        },
        DS.Motion.snappy(),
        label = "wheel terminal",
    )
    Text(
        text = if (origin) "${direction.origin} →" else direction.destination,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Tab, onClick = onSelect),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

/** One direction's wheel, or a dash in the next departure's place once its day is done. */
@Composable
private fun WheelColumnContent(departures: List<Departure>, now: Int) {
    val next = departures.indexOfFirst { it.minutesOfDay >= now }
    if (next >= 0) {
        WheelScroll(departures, now, next)
    } else {
        Box(Modifier.fillMaxWidth().height(RowHeight * VisibleRows), contentAlignment = Alignment.TopCenter) {
            Text(
                text = "–",
                modifier = Modifier.padding(top = RowHeight).height(RowHeight),
                style = WheelStyle,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = FaintAlpha),
            )
        }
    }
}

/**
 * A spacer row, the departures, then two spacer rows, all one height: with
 * departure `i` at the top of the viewport's first row, departure `i` sits
 * second from the top, where the next departure rests. Snaps to whole rows.
 */
@Composable
private fun WheelScroll(departures: List<Departure>, now: Int, next: Int) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = next)
    val animate = rememberAnimationsEnabled()
    val latestNext by rememberUpdatedState(next)
    LaunchedEffect(state) {
        snapshotFlow { latestNext }.drop(1).collect { target ->
            if (!state.isScrollInProgress) {
                if (animate) state.animateScrollToItem(target) else state.scrollToItem(target)
            }
        }
    }
    WheelTicks(state)
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight * VisibleRows)
            .edgeFade(),
    ) {
        item(key = "lead") { Box(Modifier.height(RowHeight)) }
        // keyed by position, so a changed time rolls instead of swapping rows
        items(departures.size, key = { it }) { index ->
            val departure = departures[index]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RowHeight)
                    .graphicsLayer {
                        // rows turn away from the next departure like a drum: smaller, tilted, fainter
                        val position = index + 1 - state.firstVisibleItemIndex - state.firstVisibleItemScrollOffset / rowPx
                        val distance = position - 1f
                        val falloff = abs(distance).coerceAtMost(3f)
                        if (animate) {
                            val scale = 1f - falloff * 0.08f
                            scaleX = scale
                            scaleY = scale
                            rotationX = -distance * 18f
                            cameraDistance = 6f * density
                        }
                        alpha = 1f - falloff * 0.3f
                    },
                contentAlignment = Alignment.Center,
            ) {
                RollingText(departure.text) { text ->
                    Text(
                        text = text,
                        style = WheelStyle,
                        color = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = if (departure.minutesOfDay < now) FaintAlpha else 1f,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        items(VisibleRows - 2, key = { "trail-$it" }) { Box(Modifier.height(RowHeight)) }
    }
}

/** A selection tick each time the user turns the wheel onto another row. */
@Composable
private fun WheelTicks(state: LazyListState) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { if (state.isScrollInProgress) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
}

/** Rows dissolve at both ends instead of cutting off at the wheel's edge. */
private fun Modifier.edgeFade(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.25f to Color.Black,
                0.6f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/**
 * [DepartureWheel]'s geometry in blocks while the timetable loads: the two
 * terminals and the next departure, with the rows around it fainter.
 */
@Composable
internal fun DepartureWheelSkeleton(columns: Int, modifier: Modifier = Modifier) {
    val terminal = MaterialTheme.typography.titleSmall
    Row(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        repeat(columns) { column ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
            ) {
                SkeletonText(style = terminal, height = 10.dp, width = if (column == 0) 96.dp else 80.dp)
                Column(Modifier.width(WheelWidth), horizontalAlignment = Alignment.CenterHorizontally) {
                    repeat(VisibleRows) { row ->
                        Box(Modifier.height(RowHeight), contentAlignment = Alignment.Center) {
                            SkeletonBlock(
                                modifier = Modifier
                                    .size(width = 84.dp, height = 22.dp)
                                    .graphicsLayer { alpha = if (row == 1) 1f else 0.5f },
                                shape = RoundedCornerShape(8.dp),
                            )
                        }
                    }
                }
                SkeletonText(style = terminal, height = 10.dp, width = if (column == 0) 72.dp else 88.dp)
            }
        }
    }
}

private const val FaintAlpha = 0.38f

private val WheelStyle
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum")
