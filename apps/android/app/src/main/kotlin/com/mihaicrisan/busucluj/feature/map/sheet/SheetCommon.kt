package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.stationTime
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.parseDeparture
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.TransitMode
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.ceil

/** Feed route types: 0 tram, 11 trolleybus, everything else a bus. */
internal fun transitModeOf(routeType: Int): TransitMode = when (routeType) {
    0 -> TransitMode.TRAM
    11 -> TransitMode.TROLLEYBUS
    else -> TransitMode.BUS
}

/** Minutes since midnight, re-emitted on every wall-clock minute. */
@Composable
internal fun rememberMinuteOfDay(): Int = produceState(minuteOfDayNow()) {
    while (true) {
        delay(millisToNextMinute())
        value = minuteOfDayNow()
    }
}.value

internal fun minuteOfDayNow(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

private fun millisToNextMinute(): Long = LocalTime.now().let {
    60_000L - (it.second * 1_000L + it.nano / 1_000_000L)
}

internal fun List<PlainSchedule>.forDay(day: ServiceDay): PlainSchedule? =
    firstOrNull { it.serviceDay == day.raw }

internal fun minutesOfDay(time: String?): Int? = time?.let(::parseDeparture)?.minutesOfDay

internal fun clockText(time: String?): String = time?.let(::parseDeparture)?.text.orEmpty()

/**
 * A station row's time in the sheet: short minutes while its bus is fresh, else
 * the station wording every surface shares: "~22:58" for an aging bus or an
 * approximate pass, "22:58" for the published departure.
 */
@Composable
internal fun stationRowTime(time: StationTimes.Time): String =
    if (time is StationTimes.Time.Minutes) shortMinutes(time.minutes) else LocalResources.current.stationTime(time)

/**
 * Every live number rolls: the outgoing value slides away and the incoming one
 * slides in from the direction it is travelling (down when counting down).
 */
@Composable
internal fun RollingNumber(
    value: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val descending = targetState < initialState
            val enter = slideInVertically(DS.Motion.snappy()) { if (descending) it else -it } +
                fadeIn(DS.Motion.fade())
            val exit = slideOutVertically(DS.Motion.snappy()) { if (descending) -it else it } +
                fadeOut(DS.Motion.fade())
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "rolling number",
    ) { content(it) }
}

/** The same roll for a value that carries its unit ("4 min", "12:35"). */
@Composable
internal fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            val enter = slideInVertically(DS.Motion.snappy()) { it } + fadeIn(DS.Motion.fade())
            val exit = slideOutVertically(DS.Motion.snappy()) { -it } + fadeOut(DS.Motion.fade())
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "rolling text",
    ) { content(it) }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text = text, modifier = modifier, style = MaterialTheme.typography.titleLarge)
}

/** "4m", "1h 05m", or "now" — the terse ETA voice of the sheet. */
@Composable
internal fun shortMinutes(minutes: Int): String = when {
    minutes <= 0 -> stringResource(R.string.sheet_now)
    minutes < 60 -> stringResource(R.string.sheet_minutes_short, minutes)
    else -> stringResource(R.string.sheet_hours_minutes_short, minutes / 60, minutes % 60)
}

internal data class DirectionEndpoints(val origin: String, val destination: String)

/**
 * Where a direction boards and terminates — its first/last stop, so it always
 * agrees with the stops rail. The scraped timetable's terminal pair (direction 0
 * rides in→out, 1 out→in) covers the gap before stops load.
 */
internal fun directionEndpoints(
    direction: Int,
    stops: List<PlainStopWithTime>,
    schedule: List<PlainSchedule>,
): DirectionEndpoints? {
    if (stops.size > 1) return DirectionEndpoints(stops.first().stopName, stops.last().stopName)
    val row = schedule.firstOrNull()?.takeIf { it.inStopName.isNotEmpty() && it.outStopName.isNotEmpty() }
        ?: return null
    return if (direction == 1) {
        DirectionEndpoints(row.outStopName, row.inStopName)
    } else {
        DirectionEndpoints(row.inStopName, row.outStopName)
    }
}

/** A sheet header title: two lines at most (one in the compact header), then an ellipsis. */
@Composable
internal fun SheetTitle(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = 2,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    Text(
        text = text,
        modifier = modifier,
        inlineContent = inlineContent,
        onTextLayout = onTextLayout,
        style = MaterialTheme.typography.titleLarge,
        color = color,
        maxLines = maxLines,
        minLines = minLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun SheetTitle(text: String, modifier: Modifier = Modifier, maxLines: Int = 2) =
    SheetTitle(AnnotatedString(text), modifier, maxLines = maxLines)

/**
 * A Text's latest layout, kept as a plain field rather than state: the Text's
 * `onTextLayout` writes it and [hugLines] reads it within the same measure pass.
 */
internal class TextLayoutHolder {
    var result: TextLayoutResult? = null
}

/**
 * Shrinks a wrapped Text to its widest line. Compose sizes wrapped text to the
 * full width it was offered, which strands anything placed after it (the
 * direction chevron) at the far edge; hugging the lines keeps it beside the words.
 */
internal fun Modifier.hugLines(holder: TextLayoutHolder): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val widest = holder.result?.let { text ->
        (0 until text.lineCount).maxOf { ceil(text.getLineRight(it)).toInt() }
    }
    val width = widest?.coerceIn(constraints.minWidth, placeable.width) ?: placeable.width
    layout(width, placeable.height) { placeable.place(0, 0) }
}

/**
 * Reports whether [state] has content scrolled under the header, for its
 * hairline. A sticky item keyed [dividerKey] pinned at the top already draws
 * that edge, so it doesn't count — one divider, never two.
 */
@Composable
internal fun ReportScrolled(
    state: LazyListState,
    onScrolledChange: (Boolean) -> Unit,
    dividerKey: Any? = null,
) {
    val latest by rememberUpdatedState(onScrolledChange)
    LaunchedEffect(state, dividerKey) {
        snapshotFlow {
            val scrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
            val pinnedDivider = dividerKey != null &&
                state.layoutInfo.visibleItemsInfo.any { it.key == dividerKey && it.offset <= 0 }
            scrolled && !pinnedDivider
        }.collect { latest(it) }
    }
}

/** The sheets' top corner radius — Material 3 Expressive's extra-large-increased. */
internal val SheetCornerRadius = 32.dp

/**
 * Header inset from the sheet's top and trailing edges. The close button's 48dp
 * touch box sits this far in, which puts the centre of its 40dp circle
 * [SheetCornerRadius] from both edges: concentric with the sheet's corner.
 */
private val HeaderInset = SheetCornerRadius - 24.dp

/**
 * The header alone, as a sheet's peek: one row, [CompactHeaderHeight] tall,
 * the close button still concentric with the corner.
 */
internal val CompactHeaderHeight = HeaderInset + 48.dp + DS.Space.s

/** Below this much rise off a header-only peek, a sheet's header keeps its compact form. */
internal val CompactRise = 48.dp

/**
 * The sheets' pinned header: back (on a screen pushed onto another) · optional
 * [leading] · [title] · [actions] · close. On a one-line title all of them share
 * one centre line; when the title wraps the buttons stay in the corner. A
 * hairline fades in underneath once the content has scrolled under it.
 * [compact] is the header as the whole peek: a fixed [CompactHeaderHeight], and
 * the title is expected to keep to one line.
 */
@Composable
internal fun SheetHeader(
    scrolled: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    title: @Composable RowScope.() -> Unit,
) {
    val hairline by animateFloatAsState(if (scrolled && !compact) 1f else 0f, tween(150), label = "hairline")
    val buttonAlignment = if (compact) Alignment.CenterVertically else Alignment.Top
    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compact) Modifier.height(CompactHeaderHeight) else Modifier)
                // the back arrow's touch box brings its glyph in line with the content's inset
                .padding(start = if (onBack != null) DS.Space.xs else DS.Space.l)
                .padding(end = HeaderInset, top = HeaderInset, bottom = DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.align(buttonAlignment)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sheet_arrow_back),
                        contentDescription = stringResource(R.string.sheet_back),
                    )
                }
            }
            leading?.invoke()
            title()
            actions()
            CircleButton(
                onClick = onClose,
                contentDescription = stringResource(R.string.sheet_close),
                modifier = Modifier.align(buttonAlignment),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_close),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.alpha(hairline),
            thickness = Dp.Hairline,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}
