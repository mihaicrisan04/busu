package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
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

private fun minuteOfDayNow(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

private fun millisToNextMinute(): Long = LocalTime.now().let {
    60_000L - (it.second * 1_000L + it.nano / 1_000_000L)
}

internal fun List<PlainSchedule>.forDay(day: ServiceDay): PlainSchedule? =
    firstOrNull { it.serviceDay == day.raw }

internal fun minutesOfDay(time: String?): Int? = time?.let(::parseDeparture)?.minutesOfDay

internal fun clockText(time: String?): String = time?.let(::parseDeparture)?.text.orEmpty()

/** Countdown split into the number and its unit — "42" + "minutes", "1h05" alone. */
internal data class CountdownParts(val value: String, val unit: String?)

@Composable
internal fun countdownParts(minutes: Int): CountdownParts =
    if (minutes >= 60) {
        CountdownParts("%dh%02d".format(minutes / 60, minutes % 60), null)
    } else {
        CountdownParts(minutes.toString(), pluralStringResource(R.plurals.sheet_minutes_unit, minutes))
    }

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

/** "start na…end name" — long headsigns break the header layout. */
internal fun String.middleTruncated(limit: Int, ellipsis: String = "…"): String {
    if (limit <= 0 || length <= limit) return this
    val budget = (limit - ellipsis.length).coerceAtLeast(1)
    val headCount = (budget + 1) / 2
    val tailCount = budget - headCount
    val head = take(headCount).trimEnd()
    val tail = if (tailCount > 0) takeLast(tailCount).trimStart() else ""
    return head + ellipsis + tail
}
