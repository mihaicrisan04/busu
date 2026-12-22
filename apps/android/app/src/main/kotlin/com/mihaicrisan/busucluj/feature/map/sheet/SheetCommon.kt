package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.convex.dto.PlainStopWithTime
import com.mihaicrisan.busucluj.data.model.ServiceClock
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.parseDeparture
import com.mihaicrisan.busucluj.design.CircleButton
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.ListDivider
import com.mihaicrisan.busucluj.feature.plus.PlusTag
import java.time.Clock
import java.time.LocalTime
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** What time the timetable goes by. Real time, unless a render (`mise run android:shots`) pins it. */
internal val LocalClock = staticCompositionLocalOf<Clock> { Clock.systemUTC() }

/** Now on the timetable, re-emitted on every wall-clock minute. */
@Composable
internal fun rememberServiceClock(): ServiceClock {
    val clock = LocalClock.current
    return produceState(ServiceClock.at(clock.instant())) {
        while (true) {
            delay(millisToNextMinute())
            value = ServiceClock.at(clock.instant())
        }
    }.value
}

/** Today's service day, changing only when it turns at 03:00. */
@Composable
internal fun rememberServiceDay(): ServiceDay {
    val clock = LocalClock.current
    return produceState(ServiceClock.at(clock.instant()).day) {
        while (true) {
            delay(millisToNextMinute())
            value = ServiceClock.at(clock.instant()).day
        }
    }.value
}

private fun millisToNextMinute(): Long = LocalTime.now().let {
    60_000L - (it.second * 1_000L + it.nano / 1_000_000L)
}

internal fun List<PlainSchedule>.forDay(day: ServiceDay): PlainSchedule? =
    firstOrNull { it.serviceDay == day.raw }

/** "HH:MM" as minutes into the service day, so a trip from 23:58 to 00:03 takes 5. */
internal fun serviceMinutes(time: String?): Int? = time?.let(::parseDeparture)?.serviceMinutes

internal fun clockText(time: String?): String = time?.let(::parseDeparture)?.text.orEmpty()

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text = text, modifier = modifier, style = MaterialTheme.typography.titleLarge)
}


internal data class DirectionEndpoints(val origin: String, val destination: String)

/**
 * Where a direction boards and terminates — its first/last stop, named as
 * titles show them ([routeTitleStop]), for the header and the timetable wheels. The scraped timetable's terminal pair (direction 0
 * rides in→out, 1 out→in) covers the gap before stops load.
 */
internal fun directionEndpoints(
    direction: Int,
    stops: List<PlainStopWithTime>,
    schedule: List<PlainSchedule>,
): DirectionEndpoints? {
    if (stops.size > 1) return titleEndpoints(stops.first().stopName, stops.last().stopName)
    val row = schedule.firstOrNull()?.takeIf { it.inStopName.isNotEmpty() && it.outStopName.isNotEmpty() }
        ?: return null
    return if (direction == 1) {
        titleEndpoints(row.outStopName, row.inStopName)
    } else {
        titleEndpoints(row.inStopName, row.outStopName)
    }
}

private fun titleEndpoints(origin: String, destination: String) =
    DirectionEndpoints(routeTitleStop(origin), routeTitleStop(destination))

/**
 * A stop as a route title names it: no arrival or departure suffix, no
 * underscores or doubled spaces, and a short prefix ("P-ța", "M-") never ends a line.
 */
internal fun routeTitleStop(name: String): String = name
    .replace('_', ' ')
    .trim()
    .replace(TerminalSuffix, "")
    .replace(Whitespace, " ")
    .replace(ShortPrefix, "$1\u2011")

private val TerminalSuffix = Regex("""\s+(Sosire|Plecare|Sos\.?|Pl\.?)$""")
private val Whitespace = Regex("""\s{2,}""")
private val ShortPrefix = Regex("""(?<!\p{L})(\p{L}{1,3})-(?=\p{L})""")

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

/** Reports whether [state] has content scrolled under the header, for its hairline. */
@Composable
internal fun ReportScrolled(state: LazyListState, onScrolledChange: (Boolean) -> Unit) {
    val latest by rememberUpdatedState(onScrolledChange)
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0 }
            .collect { latest(it) }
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
            SheetCloseButton(onClose, Modifier.align(buttonAlignment))
        }
        ListDivider(Modifier.alpha(hairline))
    }
}

/** A sheet's round X. */
@Composable
internal fun SheetCloseButton(onClose: () -> Unit, modifier: Modifier = Modifier) {
    CircleButton(onClick = onClose, contentDescription = stringResource(R.string.sheet_close), modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_sheet_close),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The menu's lock screen bell: filled while [isOn], with the Busu+ tag when it [needsPlus]; [iconTint] null keeps the menu's icon colour. */
@Composable
internal fun BellMenuItem(
    text: String,
    isOn: Boolean,
    needsPlus: Boolean,
    onClick: () -> Unit,
    iconTint: Color? = null,
) {
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        leadingIcon = {
            Icon(
                painter = painterResource(if (isOn) R.drawable.ic_sheet_bell_active else R.drawable.ic_sheet_bell),
                contentDescription = null,
                tint = iconTint ?: LocalContentColor.current,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = if (needsPlus) {
            { PlusTag() }
        } else {
            null
        },
    )
}
