package com.mihaicrisan.busucluj.feature.schedules

import androidx.compose.runtime.Immutable
import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.toDepartures
import java.time.LocalTime

/**
 * One direction of a line's timetable for today: where you board, where it's
 * headed, and that terminal's departure list.
 */
@Immutable
data class DirectionSchedule(
    val directionId: Int,
    val boardStop: String,
    val destination: String,
    val departures: List<Departure>,
) {
    /** Next departure at/after [nowMinutes] (minutes since local midnight). */
    fun next(nowMinutes: Int): Departure? = departures.firstOrNull { it.minutesOfDay >= nowMinutes }
}

/**
 * Today's next-departure summary for a line — both directions. Built from the
 * scraped [PlainSchedule] row for the current service day. A direction is
 * included only if it has at least one departure today.
 */
@Immutable
data class RouteScheduleSummary(val directions: List<DirectionSchedule>)

fun PlainSchedule.toSummary(): RouteScheduleSummary {
    val inbound = inDepartures.toDepartures()
    val outbound = outDepartures.toDepartures()
    return RouteScheduleSummary(
        buildList {
            if (inbound.isNotEmpty()) {
                add(DirectionSchedule(0, inStopName, outStopName, inbound))
            }
            if (outbound.isNotEmpty()) {
                add(DirectionSchedule(1, outStopName, inStopName, outbound))
            }
        },
    )
}

/** Minutes since local midnight — matches [Departure.minutesOfDay]. */
fun minutesOfDay(time: LocalTime = LocalTime.now()): Int = time.hour * 60 + time.minute

/**
 * Countdown copy for "minutes until departure": under an hour the number stands
 * alone and its unit renders beneath it; from an hour up the value carries the
 * unit inline ("2h05") and there is no unit line.
 */
fun countdownValue(minutes: Int?): String = when {
    minutes == null -> "—"
    minutes >= 60 -> "%dh%02d".format(minutes / 60, minutes % 60)
    else -> minutes.toString()
}
