package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The tick band: the thumb's resting height, ticks inset [TickInset] top and bottom. */
private val BandHeight = 24.dp
private val TickInset = 4.dp
private val TickWidth = 1.1.dp
private val LabelGap = 4.dp
private val ThumbWidth = 4.dp
private val ThumbPressedWidth = 7.dp
private val ThumbHeight = 24.dp
private val ThumbPressedHeight = 36.dp
private val ThumbRadius = 2.dp
private val ThumbRing = 2.dp
private val PressHalo = 18.dp
private const val ChipFill = 0.14f

/**
 * The whole day under the timetable's drums: a tick per departure of the
 * selected direction, a thumb on the selected drum's resting departure, hour
 * labels, and a Now chip once the drums leave now. A sideways drag scrubs both
 * drums ([onScrub] per minute the finger lands on), a tap jumps them ([onTap]).
 * One TalkBack node adjusting by whole hours ([onStep]), the Now chip its own
 * button. Twin of iOS `HourRail`.
 */
@Composable
internal fun HourRail(
    range: RailRange,
    /** Departure minutes of the selected direction on the selected day. */
    ticks: List<Int>,
    /** Changes with the day or direction: the ticks crossfade. */
    ticksKey: Any,
    /** Now, on today: earlier ticks are greyed. */
    dimBefore: Int?,
    /** The selected drum's resting departure; null (the dash) hides the thumb. */
    thumb: Int?,
    now: Int,
    showsNow: Boolean,
    color: Color,
    onScrub: (Int) -> Unit,
    onScrubEnd: (Int) -> Unit,
    onTap: (Int) -> Unit,
    onNow: () -> Unit,
    /** TalkBack adjust: the whole hour to jump to. */
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Off, the rail takes no touch and offers no adjust: an invisible rail would still. */
    enabled: Boolean = true,
) {
    val animate = rememberAnimationsEnabled()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val scrub = remember { RailScrub() }
    val thumbX = remember { Animatable(0f) }
    val press = remember { Animatable(0f) }
    val latestThumb by rememberUpdatedState(thumb)
    val latest by rememberUpdatedState(RailCallbacks(onScrub, onScrubEnd, onTap))

    // Turning off mid-drag drops the gesture without a release, so put the thumb back here.
    LaunchedEffect(enabled) {
        if (!enabled) {
            scrub.x = null
            scrub.minute = null
            press.snapTo(0f)
        }
    }

    LaunchedEffect(thumb, scrub.width, range) {
        val width = scrub.width
        if (thumb == null || width <= 0f) return@LaunchedEffect
        val x = range.x(thumb, width)
        if (!scrub.thumbPlaced || !animate || scrub.x != null) {
            thumbX.snapTo(x)
            scrub.thumbPlaced = true
        } else {
            thumbX.animateTo(x, DrumMotion.spin())
        }
    }

    fun scrubTo(x: Float, width: Float) {
        val clamped = x.coerceIn(0f, width)
        scrub.x = clamped
        val minute = range.minute(clamped, width)
        val last = scrub.minute
        if (minute == last) return
        if (last == null) {
            scope.launch { if (animate) press.animateTo(1f, DS.Motion.snappy()) else press.snapTo(1f) }
        } else if (TimetableAnchor.hourCrossings(last, minute) > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
        scrub.minute = minute
        latest.onScrub(minute)
    }

    fun endScrub() {
        val minute = scrub.minute ?: return
        val from = scrub.x
        scrub.minute = null
        latest.onScrubEnd(minute)
        scope.launch {
            from?.let { thumbX.snapTo(it) }
            scrub.x = null
            launch { if (animate) press.animateTo(0f, DS.Motion.snappy()) else press.snapTo(0f) }
            val resting = latestThumb ?: return@launch
            val x = range.x(resting, scrub.width)
            if (animate) thumbX.animateTo(x, DS.Motion.snappy()) else thumbX.snapTo(x)
        }
    }

    fun tapAt(x: Float, width: Float) {
        latest.onTap(range.minute(x.coerceIn(0f, width), width))
        scope.launch {
            delay(DrumMotion.SETTLED_MS)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    val description = stringResource(R.string.timetable_rail_description)
    val screen = Busu.colors.screen
    val showsChip = showsNow && now in range.minutes
    val chip by animateFloatAsState(
        targetValue = if (showsChip) 1f else 0f,
        animationSpec = if (animate) tween(DrumMotion.TICKS_MS) else snap(),
        label = "now chip",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = description
                stateDescription = thumb?.let(::clock).orEmpty()
                val start = range.startHour.toFloat()
                val end = range.endHour.toFloat()
                val current = (thumb ?: now) / 60f
                progressBarRangeInfo = ProgressBarRangeInfo(current.coerceIn(start, end), start..end, steps = range.hours - 1)
                if (enabled) {
                    setProgress { target ->
                        val hour = TimetableAnchor.wholeHour(thumb ?: now, if (target > current) 1 else -1)
                        onStep(hour.coerceIn(range.minutes))
                        true
                    }
                }
            }
            .then(if (enabled) Modifier.railGestures(range, ::scrubTo, ::endScrub, ::tapAt) else Modifier),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(BandHeight)
                    .onSizeChanged { scrub.width = it.width.toFloat() },
            ) {
                AnimatedContent(
                    targetState = RailTicks(ticksKey, ticks, dimBefore),
                    contentKey = { it.key },
                    transitionSpec = {
                        val fade = if (animate) tween<Float>(DrumMotion.TICKS_MS) else snap()
                        fadeIn(fade) togetherWith fadeOut(fade)
                    },
                    label = "rail ticks",
                ) { set ->
                    TickCanvas(range, set, color, Modifier.fillMaxSize())
                }
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val x = scrub.x ?: thumbX.value.takeIf { thumb != null && scrub.thumbPlaced } ?: return@drawBehind
                            drawThumb(x, press.value, color, screen)
                        },
                )
            }
            Spacer(Modifier.height(LabelGap))
            HourLabels(range = range, now = now, chip = { chip }) {
                NowChip(color = color, shown = showsChip && enabled, alpha = { chip }, onClick = onNow)
            }
        }
    }
}

/**
 * A sideways drag scrubs ([scrubTo] per move, [endScrub] on release), a tap jumps
 * ([tap]); both get the rail's width. Only horizontal movement past the touch
 * slop is claimed, so a vertical drag still scrolls the sheet.
 */
private fun Modifier.railGestures(
    range: RailRange,
    scrubTo: (x: Float, width: Float) -> Unit,
    endScrub: () -> Unit,
    tap: (x: Float, width: Float) -> Unit,
): Modifier = pointerInput(range) {
    detectHorizontalDragGestures(
        onDragStart = { scrubTo(it.x, size.width.toFloat()) },
        onDragEnd = endScrub,
        onDragCancel = endScrub,
        onHorizontalDrag = { change, _ ->
            change.consume()
            scrubTo(change.position.x, size.width.toFloat())
        },
    )
}.pointerInput(range) {
    detectTapGestures(onTap = { tap(it.x, size.width.toFloat()) })
}

/** The finger's state while it scrubs, read by the gestures and the thumb's draw pass, never by composition. */
@Stable
private class RailScrub {
    var x by mutableStateOf<Float?>(null)
    var width by mutableFloatStateOf(0f)
    var minute: Int? = null
    var thumbPlaced = false
}

@Immutable
private data class RailCallbacks(val onScrub: (Int) -> Unit, val onScrubEnd: (Int) -> Unit, val onTap: (Int) -> Unit)

@Immutable
private data class RailTicks(val key: Any, val minutes: List<Int>, val dimBefore: Int?)

/** One round-capped stroke per departure, all in one pass: greyed before now on today, the line colour after. */
@Composable
private fun TickCanvas(range: RailRange, ticks: RailTicks, color: Color, modifier: Modifier = Modifier) {
    val past = MaterialTheme.colorScheme.outline
    Canvas(modifier) {
        val top = TickInset.toPx()
        val bottom = size.height - TickInset.toPx()
        val stroke = TickWidth.toPx()
        ticks.minutes.forEach { minute ->
            val x = range.x(minute, size.width)
            val isPast = ticks.dimBefore != null && minute < ticks.dimBefore
            drawLine(if (isPast) past else color, Offset(x, top), Offset(x, bottom), stroke, StrokeCap.Round)
        }
    }
}

/**
 * The thumb at [x], [pressed] 0…1: a small bar on the tick band that grows under
 * the finger, a ring of sheet background cutting it out of the ticks, and a
 * faint halo while held.
 */
private fun DrawScope.drawThumb(x: Float, pressed: Float, color: Color, ring: Color) {
    val center = size.height / 2
    if (pressed > 0f) {
        drawCircle(color.copy(alpha = ChipFill * pressed), radius = PressHalo.toPx() * pressed, center = Offset(x, center))
    }
    val width = lerp(ThumbWidth.toPx(), ThumbPressedWidth.toPx(), pressed)
    val height = lerp(ThumbHeight.toPx(), ThumbPressedHeight.toPx(), pressed)
    val inset = ThumbRing.toPx()
    drawRoundRect(
        color = ring,
        topLeft = Offset(x - width / 2 - inset, center - height / 2 - inset),
        size = Size(width + inset * 2, height + inset * 2),
        cornerRadius = CornerRadius(ThumbRadius.toPx() + inset),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(x - width / 2, center - height / 2),
        size = Size(width, height),
        cornerRadius = CornerRadius(ThumbRadius.toPx()),
    )
}

/**
 * Hour labels every 3 h, or every 6 h once the text is too wide for 3, centred
 * on their hour; the Now chip centred on now, kept clear of the ends. A label
 * the chip would touch fades out with it.
 */
@Composable
private fun HourLabels(range: RailRange, now: Int, chip: () -> Float, nowChip: @Composable () -> Unit) {
    val hours = range.labelHours(3)
    Layout(
        content = {
            hours.forEach { hour ->
                Text(
                    text = "%02d".format(hour % 24),
                    modifier = Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            nowChip()
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val loose = Constraints()
        val labels = measurables.dropLast(1).map { it.measure(loose) }
        val nowChipPlaceable = measurables.last().measure(loose)
        val height = labels.maxOfOrNull { it.height } ?: nowChipPlaceable.height
        val widest = labels.maxOfOrNull { it.width } ?: 0
        val stride = if (width / range.hours.toFloat() * 3 >= widest + DS.Space.s.toPx()) 3 else 6
        val half = nowChipPlaceable.width / 2f
        val chipCenter = range.x(now, width.toFloat()).coerceIn(half, maxOf(width - half, half))
        layout(width, height) {
            labels.forEachIndexed { index, label ->
                val hour = hours[index]
                if (hour % stride != 0) return@forEachIndexed
                val center = range.x(hour * 60, width.toFloat())
                val covered = abs(center - chipCenter) < (nowChipPlaceable.width + label.width) / 2f + DS.Space.xs.toPx()
                label.placeWithLayer((center - label.width / 2f).roundToInt(), 0) {
                    alpha = if (covered) 1f - chip() else 1f
                }
            }
            nowChipPlaceable.place((chipCenter - half).roundToInt(), (height - nowChipPlaceable.height) / 2)
        }
    }
}

/**
 * "● Now" in a capsule of the line colour; a button back to today and now while
 * [shown]. Its touch area reaches [DS.Space.m] above and below the 20 dp capsule,
 * so a near miss doesn't fall through to the rail and jump the drums instead.
 */
@Composable
private fun NowChip(color: Color, shown: Boolean, alpha: () -> Float, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .graphicsLayer { this.alpha = alpha() }
            .then(
                if (shown) {
                    Modifier.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .padding(vertical = DS.Space.m)
            .clip(CircleShape)
            .background(color.copy(alpha = ChipFill))
            .heightIn(min = 20.dp)
            .padding(horizontal = DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DS.Space.xs),
    ) {
        Box(Modifier.size(5.dp).background(color, CircleShape))
        Text(
            text = stringResource(R.string.timetable_now),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
        )
    }
}

private fun clock(minute: Int): String = "%02d:%02d".format(minute / 60 % 24, minute % 60)
