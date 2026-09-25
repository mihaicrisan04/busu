package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.parseDeparture
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.TransitMode
import kotlinx.coroutines.delay
import java.time.LocalTime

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

/** A sheet header title: two lines at most, then an ellipsis. */
@Composable
internal fun SheetTitle(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    Text(
        text = text,
        modifier = modifier,
        inlineContent = inlineContent,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun SheetTitle(text: String, modifier: Modifier = Modifier) =
    SheetTitle(AnnotatedString(text), modifier)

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

/**
 * The sheets' pinned header: optional [leading] · [title] · close. A hairline
 * fades in underneath once the content has scrolled under it.
 */
@Composable
internal fun SheetHeader(
    scrolled: Boolean,
    onClose: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    title: @Composable RowScope.() -> Unit,
) {
    val hairline by animateFloatAsState(if (scrolled) 1f else 0f, tween(150), label = "hairline")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = DS.Space.s, top = DS.Space.m, bottom = DS.Space.card),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DS.Space.m),
        ) {
            if (leading != null) leading() else Spacer(Modifier.width(DS.Space.xs))
            title()
            IconButton(onClick = onClose) {
                Icon(
                    painter = painterResource(R.drawable.ic_sheet_close),
                    contentDescription = stringResource(R.string.sheet_close),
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
