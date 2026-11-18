package com.mihaicrisan.busucluj.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.ui.composed
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.model.StationLine
import com.mihaicrisan.busucluj.feature.map.sheet.RollingText
import com.mihaicrisan.busucluj.feature.map.sheet.stationRowTime
import com.mihaicrisan.busucluj.feature.map.sheet.transitModeOf
import com.mihaicrisan.busucluj.feature.status.LocalLiveStatus
import com.mihaicrisan.busucluj.station.StationTimes

/**
 * A station's next buses on one line, "25 1m  24B 5m  29S now": each line
 * number in its mode colour with its time beside it, live minutes in the
 * primary colour, aging and timetable times in grey ("~9:52"). Lines come in
 * the given order (starred first) and the trailing ones drop when the width
 * runs out, never truncated or wrapped. Each place in the strip stays put: when
 * the order changes, its line number and time roll to the new ones rather than
 * sliding across each other. While loading ([lines] null), offline or with
 * nothing coming, it keeps the height of one bus. Twin of iOS `BusStrip`.
 */
@Composable
fun BusStrip(
    lines: List<StationLine>?,
    modifier: Modifier = Modifier,
    /** The line number's size; the time is set smaller beside it. */
    size: TextUnit = 17.sp,
) {
    val isOffline = LocalLiveStatus.current.isOffline
    val shown = when {
        !lines.isNullOrEmpty() -> Strip.Buses(lines)
        isOffline -> Strip.Offline
        lines == null -> Strip.Loading
        else -> Strip.Empty
    }
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        LineNumber("0", Color.Transparent, size = size, modifier = Modifier.alpha(0f))
        // keyed by kind: new buses roll in their slots, and leaving buses fade with the list they had
        AnimatedContent(
            targetState = shown,
            transitionSpec = { (fadeIn(DS.Motion.fade()) togetherWith fadeOut(DS.Motion.fade())).using(null) },
            contentAlignment = Alignment.CenterStart,
            label = "bus strip",
            contentKey = { it.javaClass },
        ) { strip ->
            when (strip) {
                is Strip.Buses -> Buses(strip.lines, size)
                Strip.Offline -> Note(stringResource(R.string.status_offline_title))
                Strip.Loading -> SkeletonText(MaterialTheme.typography.titleSmall, height = 10.dp, width = 120.dp)
                Strip.Empty -> Note(stringResource(R.string.sheet_no_buses))
            }
        }
    }
}

private sealed interface Strip {
    data class Buses(val lines: List<StationLine>) : Strip

    data object Offline : Strip

    data object Loading : Strip

    data object Empty : Strip
}

/**
 * One row of slots, laid out by position so a slot never moves to follow its
 * bus: the ones that don't fit whole are placed invisible, which also keeps
 * them out of TalkBack.
 */
@Composable
private fun Buses(lines: List<StationLine>, size: TextUnit) {
    val gap = with(LocalDensity.current) { (size * 0.7f).roundToPx() }
    Layout(content = { lines.take(MAX_SHOWN).forEach { BusStripItem(it, size) } }) { measurables, constraints ->
        val items = measurables.map { it.measure(Constraints()) }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else items.sumOf { it.width + gap }
        val height = (items.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            var x = 0
            items.forEach { item ->
                val y = (height - item.height) / 2
                if (x + item.width <= width) item.placeRelative(x, y) else item.placeRelativeWithLayer(x, y) { alpha = 0f }
                x += item.width + gap
            }
        }
    }
}

/** One bus of the strip: "24B 5m". */
@Composable
private fun BusStripItem(line: StationLine, size: TextUnit) {
    val label = stringResource(R.string.bus_strip_item, line.routeShortName, spokenTime(line.time))
    val isLive = line.time is StationTimes.Time.Minutes
    val numberStyle = lineNumberStyle(size)
    val timeStyle = MaterialTheme.typography.titleSmall.copy(
        fontSize = size * 0.8f,
        fontWeight = if (isLive) FontWeight.SemiBold else FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(with(LocalDensity.current) { (size * 0.2f).toDp() }),
    ) {
        RollingText(line.routeShortName, Modifier.alignByBaseline().baseline(numberStyle)) {
            LineNumber(it, Busu.colors.forMode(transitModeOf(line.routeType)), size = size)
        }
        RollingText(stationRowTime(line.time), Modifier.alignByBaseline().baseline(timeStyle)) {
            Text(
                text = it,
                style = timeStyle,
                color = if (isLive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * A rolling slot's baseline, read from its one-line text: once a roll has run,
 * the roll's container no longer reports its child's, and the time would ride
 * up off the number's.
 */
private fun Modifier.baseline(style: TextStyle): Modifier = composed {
    val measurer = rememberTextMeasurer()
    val baseline = remember(measurer, style) { measurer.measure("0", style).firstBaseline.roundToInt() }
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height, mapOf(FirstBaseline to baseline)) { placeable.place(0, 0) }
    }
}

/** A bus as TalkBack says it: "6 minutes" while fresh, "at about 22:58" once it ages or from the timetable. */
@Composable
private fun spokenTime(time: StationTimes.Time): String = when {
    time is StationTimes.Time.Minutes && time.minutes <= 0 -> stringResource(R.string.sheet_arriving_now)
    time is StationTimes.Time.Minutes -> pluralStringResource(R.plurals.sheet_minutes_accessibility, time.minutes, time.minutes)
    time.isApproximate -> stringResource(R.string.sheet_at_about, StationTimes.clockTime(time.at))
    else -> StationTimes.clockTime(time.at)
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** More than ever fit a phone's width, so the fitting stays cheap. */
private const val MAX_SHOWN = 8
