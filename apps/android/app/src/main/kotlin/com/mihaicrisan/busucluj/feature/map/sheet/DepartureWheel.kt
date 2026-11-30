package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.RollingText
import com.mihaicrisan.busucluj.design.SkeletonBlock
import com.mihaicrisan.busucluj.design.SkeletonText
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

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
    val now = rememberServiceClock().minute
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
    enabled: Boolean = true,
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
            .clickable(enabled = enabled, role = Role.Tab, onClick = onSelect),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

/** One direction's wheel on its next departure (the last, dimmed, once the day is done), or a dash for a day without any. */
@Composable
private fun WheelColumnContent(departures: List<Departure>, now: Int) {
    val next = TimetableAnchor.nowIndex(departures, now)
    if (next != null) {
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
                            alpha = if (departure.serviceMinutes < now) FaintAlpha else 1f,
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
internal fun DepartureWheelSkeleton(
    columns: Int,
    modifier: Modifier = Modifier,
    rows: Int = VisibleRows,
    scalesWithFont: Boolean = false,
) {
    val terminal = MaterialTheme.typography.titleSmall
    val rowHeight = if (scalesWithFont) RowHeight.withFontScale() else RowHeight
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
                    repeat(rows) { row ->
                        Box(Modifier.height(rowHeight), contentAlignment = Alignment.Center) {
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

/** The wheels-only timetable's motion. Twin of iOS `DrumMotion`. */
internal object DrumMotion {
    /** A day switch, a rail tap, the Now chip: settles in about 450 ms, no overshoot past a row. */
    fun <T> spin(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow, visibilityThreshold = visibilityThreshold)

    /** The other direction's drum starts this much after the selected one. */
    const val STAGGER_MS = 40L

    /** When a spin looks landed: the selected drum's haptic. Its sub-pixel tail runs on after. */
    const val SETTLED_MS = 450L

    /** A day switch with Remove animations on: the values crossfade in place. */
    const val CROSSFADE_MS = 150

    /** The rail's ticks on a day or direction switch, and the day-off note. */
    const val TICKS_MS = 200
}

/** How a drum moves to a new resting row on the same day. */
internal enum class DrumJump {
    /** Scrubbing the rail: the drums follow the finger. */
    INSTANT,

    /** A rail tap, the Now chip, TalkBack, the minute tick. */
    SPRING,
}

/** One direction's drum: its departures on the shown day and where it rests (null shows the dash). */
@Immutable
internal data class DrumColumn(val direction: TimetableDirection, val departures: List<Departure>, val resting: Int?)

/** A drum size that grows with the font scale, like the times drawn in it. */
@Composable
private fun Dp.withFontScale(): Dp = with(LocalDensity.current) { value.sp.toDp() }

/**
 * The selected day's departures as side-by-side drums, one per direction, each
 * resting where the anchor rule puts it ([TimetableAnchor]). A day switch spins
 * every drum through a [DayStrip], the selected one first. A fling moves that
 * drum's anchor ([onFling]); tapping a drum or its terminals selects its
 * direction. Each drum is one adjustable TalkBack node. Twin of iOS `DepartureDrums`.
 */
@Composable
internal fun DepartureDrums(
    columns: List<DrumColumn>,
    day: ServiceDay,
    dayLabel: String,
    dimBefore: Int?,
    isOff: Boolean,
    selected: Int,
    jump: DrumJump,
    color: Color,
    onSelect: (Int) -> Unit,
    onFling: (direction: Int, minute: Int) -> Unit,
    onAdjust: (direction: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // an off day's drums are invisible, and an invisible drum would still take a touch
    val enabled = !isOff
    val rowHeight = RowHeight.withFontScale()
    val wheelWidth = WheelWidth.withFontScale()
    val template = stringResource(R.string.timetable_wheel_value)
    val none = stringResource(R.string.timetable_no_more_departures)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DS.Space.s)) {
        columns.forEach { column ->
            key(column.direction.id) {
                val id = column.direction.id
                val isSelected = id == selected
                val select = { onSelect(id) }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
                ) {
                    Terminal(column.direction, origin = true, selected = isSelected, color, select, enabled)
                    Drum(
                        input = DrumInput(day, column.departures, column.resting, dimBefore, isOff),
                        isSelected = isSelected,
                        jump = jump,
                        rowHeight = rowHeight,
                        onFling = { onFling(id, it) },
                        modifier = Modifier
                            .widthIn(max = wheelWidth)
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = enabled,
                                onClick = select,
                            )
                            .clearAndSetSemantics {
                                contentDescription = column.direction.origin
                                val departure = column.resting?.let(column.departures::getOrNull)
                                stateDescription = TimetableAnchor.spokenValue(
                                    template, dayLabel, departure, none,
                                    left = column.resting == column.departures.lastIndex &&
                                        departure != null && dimBefore != null && departure.serviceMinutes < dimBefore,
                                )
                                this.selected = isSelected
                                val last = column.departures.lastIndex
                                if (last > 0 && !isOff) {
                                    progressBarRangeInfo = ProgressBarRangeInfo(
                                        current = (column.resting ?: last).toFloat(),
                                        range = 0f..last.toFloat(),
                                        steps = last - 1,
                                    )
                                    setProgress { target ->
                                        val index = target.roundToInt().coerceIn(0, last)
                                        onAdjust(id, column.departures[index].serviceMinutes)
                                        true
                                    }
                                }
                            },
                    )
                    Terminal(column.direction, origin = false, selected = isSelected, color, select, enabled)
                }
            }
        }
    }
}

@Immutable
private data class DrumInput(
    val day: ServiceDay,
    val departures: List<Departure>,
    val resting: Int?,
    /** Now, on today: earlier rows are dimmed. */
    val dimBefore: Int?,
    /** The line doesn't run on [day]: the drum spins out to nothing. */
    val isOff: Boolean,
)

/**
 * One drum's motion: what it shows ([shown]), the [DayStrip] that stands in for
 * the list while a day switch spins, and the strip's [offset] in rows. [update]
 * runs during composition, so its coroutines wait in [startsAfterApply]. A new
 * day gets a fresh [list] already on its landing row, since the old list would
 * clamp a scroll to the old day's rows.
 */
@Stable
private class DrumMotionState(initial: DrumInput, private val scope: CoroutineScope) {
    var shown by mutableStateOf(initial)
        private set
    var list by mutableStateOf(LazyListState(firstVisibleItemIndex = initial.resting ?: 0))
        private set
    var strip by mutableStateOf(DayStrip())
        private set
    val offset = Animatable(0f)

    // read by the motion, set from the composition every frame it changes
    var rowPx = 1f
    var animate = true
    var isSelected = false
    var jump = DrumJump.SPRING
    var onLanded: () -> Unit = {}

    /** The rider is dragging or the fling is still running; programmatic moves never count. */
    var userDriven = false

    /** Only the newest switch lands. */
    private var generation = 0
    private var listJob: Job? = null

    private val startsAfterApply = mutableListOf<() -> Unit>()

    fun runStartsAfterApply() {
        val starts = startsAfterApply.toList()
        startsAfterApply.clear()
        starts.forEach { it() }
    }

    private fun launchAfterApply(block: suspend CoroutineScope.() -> Unit) {
        startsAfterApply += { scope.launch(block = block) }
    }

    /** The list's position in rows: departure `i` rests at `i`. */
    val rows: Float get() = list.firstVisibleItemIndex + list.firstVisibleItemScrollOffset / rowPx

    /** Runs during composition; what it reads here mustn't subscribe the drum to every scroll or spin frame. */
    fun update(new: DrumInput) = Snapshot.withoutReadObservation {
        val old = shown
        if (new != old) startsAfterApply.clear()
        when {
            new == old -> Unit
            new.day != old.day || new.isOff != old.isOff -> switchDay(old, new)
            new.departures != old.departures -> {
                // a refreshed timetable rolls its changed times in place
                shown = new
                if (!userDriven) restartList(new.resting)
            }

            else -> {
                shown = new
                if (new.resting != old.resting) follow(new.resting, wasDash = old.resting == null)
            }
        }
    }

    /** The anchor moved on the same day: a scrub jumps, a tap springs. A fling's own anchor writes land here and stay put. */
    private fun follow(resting: Int?, wasDash: Boolean) {
        if (resting == null || userDriven) return
        if (strip.isSpinning) {
            settleNow()
        } else if (resting == rows.roundToInt() && !wasDash) {
            return
        }
        val springs = jump == DrumJump.SPRING && animate && !wasDash
        moveList {
            if (springs) list.animateScrollBy((resting - rows) * rowPx, DrumMotion.spin())
            list.scrollToItem(resting)
        }
    }

    /**
     * Spins the strip from what's on screen (mid-fling included) to the new day's
     * landing rows. A switch in flight retargets: the offset keeps its velocity.
     */
    private fun switchDay(old: DrumInput, new: DrumInput) {
        val id = ++generation
        userDriven = false
        val spin = DaySpin.of(old.day, new.day)
        if (spin == null || old.isOff) {
            // leaving a day the line doesn't run: the wheels fade in where they land
            settleNow()
            shown = new
            restartList(new.resting)
            return
        }
        var current = DayStrip.dash
        var drift = 0f
        if (old.resting != null && old.departures.isNotEmpty()) {
            val rows = rows
            val index = rows.roundToInt().coerceIn(0, old.departures.lastIndex)
            current = DayStrip.window(old.departures, index, old.dimBefore)
            drift = rows - index
        }
        val next = when {
            new.isOff -> DayStrip.empty
            new.resting != null -> DayStrip.window(new.departures, new.resting, new.dimBefore)
            else -> DayStrip.dash
        }
        val fresh = !strip.isSpinning
        val rest = strip.target
        strip = strip.spin(if (animate) spin else null, current, if (animate) drift else 0f, next, drawn = offset.value)
        shown = new
        // a fling in flight stops; the hidden list waits on the landing row
        restartList(new.resting)
        val target = strip.target
        val animate = animate
        val leads = isSelected
        launchAfterApply {
            if (fresh) {
                // a fresh strip is laid out from where the offset rests; the spin's clock
                // starts once the switch's own frame is out, so a slow one can't eat the start
                offset.snapTo(rest)
                withFrameNanos {}
            }
            if (animate && !leads) delay(DrumMotion.STAGGER_MS)
            launch {
                delay(if (animate) DrumMotion.SETTLED_MS else DrumMotion.CROSSFADE_MS.toLong())
                if (id == generation && leads) onLanded()
            }
            // a newer switch preempts this one mid-flight and keeps the velocity
            offset.animateTo(target, if (animate) DrumMotion.spin(0.002f) else tween(DrumMotion.CROSSFADE_MS))
            if (id == generation) strip = strip.settle()
        }
    }

    /** Ends a spin before it lands (a rail tap mid-spin, leaving a day off): the offset rests at once. */
    private fun settleNow() {
        generation++
        strip = strip.settle()
        val rest = strip.target
        launchAfterApply { offset.snapTo(rest) }
    }

    private fun restartList(resting: Int?) {
        val old = list
        startsAfterApply += { listJob?.cancel() }
        launchAfterApply { old.stopScroll() }
        list = LazyListState(firstVisibleItemIndex = resting ?: 0)
    }

    private fun moveList(move: suspend () -> Unit) {
        startsAfterApply += {
            listJob?.cancel()
            listJob = scope.launch { move() }
        }
    }
}

/**
 * One direction's drum: a snapping list of the day's departures, the dash once
 * the day is done, and the [DayStrip] that stands in for both while a day switch
 * is in flight. Rows: a spacer, the departures, three spacers, all one height,
 * so with departure `i` first in the viewport it rests second from the top.
 */
@Composable
private fun Drum(
    input: DrumInput,
    isSelected: Boolean,
    jump: DrumJump,
    rowHeight: Dp,
    onFling: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val motion = remember { DrumMotionState(input, scope) }
    val animate = rememberAnimationsEnabled()
    val haptics = LocalHapticFeedback.current
    val rowPx = with(LocalDensity.current) { rowHeight.roundToPx() }.toFloat()
    motion.rowPx = rowPx
    motion.animate = animate
    motion.isSelected = isSelected
    motion.jump = jump
    motion.onLanded = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    motion.update(input)
    SideEffect { motion.runStartsAfterApply() }
    val list = motion.list
    DrumFlings(motion, list, onFling)

    val shown = motion.shown
    val strip = motion.strip
    val showsList = !strip.isSpinning && shown.resting != null
    Box(
        modifier = modifier
            .height(rowHeight * DayStrip.ROWS)
            .clipToBounds()
            .drumMask(),
    ) {
        LazyColumn(
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list, SnapPosition.Start),
            userScrollEnabled = showsList,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (showsList) 1f else 0f },
        ) {
            item(key = "lead") { Box(Modifier.height(rowHeight)) }
            // keyed by position, so a refreshed time rolls instead of swapping rows
            items(shown.departures.size, key = { it }) { index ->
                val departure = shown.departures[index]
                DrumRowText(
                    row = DrumRow.Time(departure, isPast = shown.dimBefore?.let { departure.serviceMinutes < it } ?: false),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .drumFalloff(animate, distance = { index - motion.rows }),
                )
            }
            items(DayStrip.ROWS - 2, key = { "trail-$it" }) { Box(Modifier.height(rowHeight)) }
        }
        if (!strip.isSpinning && shown.resting == null && !shown.isOff) {
            DrumRowText(DrumRow.Dash, Modifier.fillMaxWidth().height(rowHeight).offset(y = rowHeight))
        }
        if (strip.isSpinning) StripRows(strip, motion.offset, rowHeight, rowPx, animate)
    }
}

/** A fling's resting row writes the drum's anchor and ticks once per row, only while the rider drives it. */
@Composable
private fun DrumFlings(motion: DrumMotionState, list: LazyListState, onFling: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val latestFling by rememberUpdatedState(onFling)
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) motion.userDriven = true }
    }
    LaunchedEffect(list) {
        // a drag hands over to its fling with a frame between them
        snapshotFlow { list.isScrollInProgress }.collectLatest { scrolling ->
            if (!scrolling) {
                delay(FlingHandOffMs)
                motion.userDriven = false
            }
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { motion.rows.roundToInt() }
            .distinctUntilChanged()
            .drop(1)
            .collect { index ->
                if (!motion.userDriven) return@collect
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                motion.shown.departures.getOrNull(index)?.let { latestFling(it.serviceMinutes) }
            }
    }
}

private const val FlingHandOffMs = 80L

/**
 * The rows of a day switch in flight, positioned by the animated offset and
 * turned with the same falloff as the list's rows. Composed once per switch;
 * every frame only re-places and redraws them, over at most 15 rows.
 */
@Composable
private fun StripRows(strip: DayStrip, offset: Animatable<Float, *>, rowHeight: Dp, rowPx: Float, animate: Boolean) {
    Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        strip.groups.forEach { group ->
            key(group.id) {
                group.rows.forEachIndexed { index, row ->
                    if (row != null) {
                        DrumRowText(
                            row = row,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowHeight)
                                .offset { IntOffset(0, (group.slot(index, offset.value) * rowPx).roundToInt()) }
                                .drumFalloff(
                                    animate,
                                    distance = { group.slot(index, offset.value) - 1f },
                                    fade = { group.alpha(offset.value) },
                                ),
                        )
                    }
                }
            }
        }
    }
}

/** One drum row: a departure, dimmed once gone on today, or the dash. */
@Composable
private fun DrumRowText(row: DrumRow, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(modifier, contentAlignment = Alignment.Center) {
        when (row) {
            is DrumRow.Time -> RollingText(
                text = row.departure.text,
                style = WheelStyle,
                color = ink.copy(alpha = if (row.isPast) FaintAlpha else 1f),
                minScale = 0.6f,
            )

            DrumRow.Dash -> Text(text = "–", style = WheelStyle, color = ink.copy(alpha = FaintAlpha))
        }
    }
}

/** [DrumFalloff] at [distance] rows from the resting row, read per frame; Remove animations keeps only the fade. */
private fun Modifier.drumFalloff(animate: Boolean, distance: () -> Float, fade: () -> Float = { 1f }): Modifier =
    graphicsLayer {
        val falloff = DrumFalloff.at(distance())
        if (animate) {
            scaleX = falloff.scale
            scaleY = falloff.scale
            rotationX = falloff.rotationX
            cameraDistance = 6f * density
        }
        alpha = falloff.alpha * fade()
    }

/** Rows dissolve at both ends instead of cutting off at the drum's edge (board stops). */
private fun Modifier.drumMask(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                0.18f to Color.Black,
                0.59f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }
