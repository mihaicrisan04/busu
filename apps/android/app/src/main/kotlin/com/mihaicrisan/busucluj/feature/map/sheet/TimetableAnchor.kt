package com.mihaicrisan.busucluj.feature.map.sheet

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.SERVICE_DAY_START_MINUTES
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The wheels-only timetable's rules, kept out of the composables so they can be
 * tested: where a drum rests, which way a day switch spins it, and how the hour
 * rail maps minutes to x. Twin of iOS `TimetableAnchor`.
 */
internal object TimetableAnchor {
    /**
     * Where a drum lands for [anchor]: the first departure at or after it, the
     * last one once the anchor is past the day's end, null for an empty day.
     * The rider keeps the time of day across days ("the 18:00 bus on Saturday").
     */
    fun landingIndex(departures: List<Departure>, anchor: Int): Int? {
        if (departures.isEmpty()) return null
        return minOf(firstIndexAtOrAfter(departures, anchor), departures.lastIndex)
    }

    /** Today's next departure, null once the day's last one has left. */
    fun nextIndex(departures: List<Departure>, now: Int): Int? =
        firstIndexAtOrAfter(departures, now).takeIf { it < departures.size }

    /** Where today's drum rests on now: the next departure, the last one once all have left, null for an empty day. */
    fun nowIndex(departures: List<Departure>, now: Int): Int? =
        nextIndex(departures, now) ?: departures.indices.lastOrNull()

    /**
     * Where a drum rests. An anchored drum lands on its anchor. One that follows
     * now rests on today's next departure (the last one, dimmed, once the day is
     * done) and on another day lands where today's next departure would.
     */
    fun restingIndex(departures: List<Departure>, anchor: Int?, isToday: Boolean, now: Int, todayNext: Int?): Int? = when {
        anchor != null -> landingIndex(departures, anchor)
        isToday -> nowIndex(departures, now)
        else -> landingIndex(departures, todayNext ?: now)
    }

    /**
     * Whether the hour rail's Now chip offers a way back: on another day, or
     * once the drum rests anywhere but where it would on now.
     */
    fun showsNow(isToday: Boolean, departures: List<Departure>, resting: Int?, now: Int): Boolean =
        !isToday || resting != nowIndex(departures, now)

    /** Whole hours between two minutes, each one a haptic while scrubbing. */
    fun hourCrossings(from: Int, to: Int): Int = abs(to / 60 - from / 60)

    /**
     * The next ([step] 1) or previous (-1) whole hour from [minute], for the
     * rail's TalkBack adjust: 18:15 goes to 19:00 or 18:00, 18:00 to 17:00.
     */
    fun wholeHour(minute: Int, step: Int): Int =
        if (step > 0) (minute / 60 + 1) * 60 else maxOf(minute - 1, 0) / 60 * 60

    /**
     * A drum's TalkBack value from [template] (`timetable_wheel_value`): "Sat, 09:50";
     * "Sat, 01:10, No more departures" when it rests on a last departure that
     * has [left]; [none] for a day without any.
     */
    fun spokenValue(template: String, dayLabel: String, departure: Departure?, none: String, left: Boolean = false): String {
        val value = departure?.let { template.format(dayLabel, it.text) } ?: return none
        return if (left) template.format(value, none) else value
    }

    private fun firstIndexAtOrAfter(departures: List<Departure>, minute: Int): Int {
        var low = 0
        var high = departures.size
        while (low < high) {
            val mid = (low + high) / 2
            if (departures[mid].serviceMinutes < minute) low = mid + 1 else high = mid
        }
        return low
    }
}

/** Which way the drums turn on a day switch: Mon–Fri, Saturday, Sunday in that order, no wrap. */
internal enum class DaySpin {
    FORWARD,
    BACKWARD;

    /** Strip travel in rows: a later day's rows rise from below. */
    val travel: Float get() = if (this == FORWARD) DayStrip.ROWS.toFloat() else -DayStrip.ROWS.toFloat()

    companion object {
        fun of(old: ServiceDay, new: ServiceDay): DaySpin? = when {
            new > old -> FORWARD
            new < old -> BACKWARD
            else -> null
        }
    }
}

/**
 * The hour rail's span in service hours: whole hours from the line's first
 * departure to its last, across every day and both directions, so the labels
 * never move on a day switch. Built only through [spanning] / [of], which keep
 * it inside the service day (past 24 only for a line with night runs, up to
 * its last one) and at least [MINIMUM_HOURS] wide.
 */
@ConsistentCopyVisibility
internal data class RailRange private constructor(val startHour: Int, val endHour: Int) {
    val minutes: IntRange get() = startHour * 60..endHour * 60

    val hours: Int get() = endHour - startHour

    private val span: Float get() = (hours * 60).toFloat()

    fun x(minute: Int, width: Float): Float = (minute - minutes.first) / span * width

    fun minute(x: Float, width: Float): Int {
        if (width <= 0f) return minutes.first
        return (minutes.first + x / width * span).roundToInt().coerceIn(minutes)
    }

    /** Hours to label, every [stride] hours on hours divisible by it, inside the ends. */
    fun labelHours(stride: Int): List<Int> = (startHour + 1 until endHour).filter { it % stride == 0 }

    companion object {
        const val MINIMUM_HOURS = 6

        private const val FIRST_HOUR = SERVICE_DAY_START_MINUTES / 60
        private const val LAST_HOUR = FIRST_HOUR + 24

        fun spanning(startHour: Int, endHour: Int): RailRange {
            // a night line stops at its own last hour, a day line at midnight
            val last = if (endHour > 24) endHour.coerceAtMost(LAST_HOUR) else 24
            var start = startHour.coerceIn(FIRST_HOUR, last - 1)
            var end = endHour.coerceAtLeast(start + 1).coerceAtMost(last)
            if (end - start < MINIMUM_HOURS) {
                end = minOf(start + MINIMUM_HOURS, last)
                start = maxOf(end - MINIMUM_HOURS, FIRST_HOUR)
            }
            return RailRange(start, end)
        }

        fun of(minutes: Iterable<Int>): RailRange {
            val first = minutes.minOrNull() ?: return spanning(5, 23)
            return spanning(first / 60, (minutes.max() + 59) / 60)
        }
    }
}

/** One row a drum draws: a departure, dimmed once gone on today, or the dash. */
internal sealed interface DrumRow {
    data class Time(val departure: Departure, val isPast: Boolean) : DrumRow

    data object Dash : DrumRow
}

/**
 * What a drum draws while a day switch is in flight: the old day's visible rows
 * leaving and the new day's arriving, five rows apart, under one animated
 * offset. A row shows in slot `base + index − offset`, slot 1 being the resting
 * row, and a day fades as the offset moves away from it. Rapid taps retarget
 * from where the strip is drawn: the newest day lands five rows past every day
 * still showing in the direction of travel, so a reversal never swaps rows that
 * are on screen. Immutable; each step returns the next strip. Twin of iOS `DayStrip`.
 */
internal data class DayStrip(
    val groups: List<Group> = emptyList(),
    /** Where the offset rests, or is headed. Never reset, so every switch starts from the value on screen. */
    val target: Float = 0f,
    private val nextId: Int = 0,
) {
    /** One day's rows, top to bottom resting −1 … +3; null where the day has no row. */
    data class Group(
        val id: Int,
        /** Strip index of the top row (fractional when a fling left it mid-row). */
        val base: Float,
        /** The offset at which the group is fully opaque; it fades over five rows. */
        val fadeCenter: Float,
        val rows: List<DrumRow?>,
        /** Departures travel with the offset; a dash, or a Remove-animations crossfade, only fades. */
        val moves: Boolean,
    ) {
        fun slot(row: Int, offset: Float): Float = if (moves) base + row - offset else row.toFloat()

        fun alpha(offset: Float): Float = maxOf(0f, 1f - abs(offset - fadeCenter) / ROWS)
    }

    val isSpinning: Boolean get() = groups.isNotEmpty()

    /**
     * Starts a switch, or retargets one in flight. [current] is what the idle
     * drum shows, [drift] how far (in rows, ±0.5) a fling left it off its
     * resting row, [drawn] the offset on screen right now. A null [spin]
     * crossfades in place (Remove animations).
     */
    fun spin(spin: DaySpin?, current: List<DrumRow?>, drift: Float, next: List<DrumRow?>, drawn: Float): DayStrip {
        val here = if (groups.isEmpty()) target else drawn
        var groups = groups
        var target = target
        var nextId = nextId
        fun add(base: Float, rows: List<DrumRow?>, spin: DaySpin?) {
            val moves = spin != null && rows.any { it is DrumRow.Time }
            groups = groups + Group(nextId++, base, fadeCenter = target, rows = rows, moves = moves)
        }
        if (groups.isEmpty()) add(target - drift, current, spin)
        if (spin == null) {
            target += ROWS
            add(target, next, null)
            return DayStrip(groups, target, nextId)
        }
        val isAhead = { center: Float -> if (spin == DaySpin.FORWARD) center > here else center < here }
        groups.filter { isAhead(it.fadeCenter) }
            .sortedBy { abs(it.fadeCenter - here) }
            .firstOrNull { it.rows == next }
            ?.let { return DayStrip(groups, it.fadeCenter, nextId) }
        groups = groups.filterNot { isAhead(it.fadeCenter) && it.alpha(here) < FAINT }
        val centers = groups.map { it.fadeCenter }.filter(isAhead) + here
        target = (if (spin == DaySpin.FORWARD) centers.max() else centers.min()) + spin.travel
        add(target, next, spin)
        while (groups.size > MAX_GROUPS) {
            val faintest = groups.dropLast(1).minBy { it.alpha(here) }
            groups = groups.filter { it.id != faintest.id }
        }
        return DayStrip(groups, target, nextId)
    }

    /** The switch landed: the drum shows its list again. */
    fun settle(): DayStrip = copy(groups = emptyList())

    companion object {
        /** Rows a drum shows: one above the resting row, three below. */
        const val ROWS = 5

        /** The most days kept in flight: 15 rows. */
        const val MAX_GROUPS = 3

        /** A day this faint ahead of the drum is dropped rather than passed through. */
        const val FAINT = 0.15f

        /** The rows around [resting], as the drum shows them. */
        fun window(departures: List<Departure>, resting: Int, dimBefore: Int?): List<DrumRow?> =
            (resting - 1 until resting - 1 + ROWS).map { index ->
                departures.getOrNull(index)?.let { DrumRow.Time(it, isPast = dimBefore != null && it.serviceMinutes < dimBefore) }
            }

        val dash: List<DrumRow?> = List(ROWS) { if (it == 1) DrumRow.Dash else null }
        val empty: List<DrumRow?> = List(ROWS) { null }
    }
}

/**
 * How a drum's rows turn away from the resting row, by distance in rows:
 * smaller, tilted and fainter. The list and the day strip both read it, so a
 * switch hands over without a jump.
 */
internal data class DrumFalloff(val scale: Float, val alpha: Float, val rotationX: Float) {
    companion object {
        /** Opacity at 0, 1, 2 and 3 rows away. */
        private val Alphas = floatArrayOf(1f, 0.7f, 0.45f, 0.22f)

        fun at(distance: Float): DrumFalloff {
            val away = abs(distance).coerceAtMost(3f)
            val lower = away.toInt()
            val upper = minOf(lower + 1, 3)
            val alpha = Alphas[lower] + (Alphas[upper] - Alphas[lower]) * (away - lower)
            return DrumFalloff(scale = 1f - away * 0.08f, alpha = alpha, rotationX = -distance * 18f)
        }
    }
}

/**
 * A line's timetable parsed once per schedule: departures per day and
 * direction, and the rail's range.
 */
internal class TimetableDays(schedule: List<PlainSchedule>) {
    private class Lists(val inbound: List<Departure>, val outbound: List<Departure>)

    private val days: Map<ServiceDay, Lists> = schedule.mapNotNull { row ->
        ServiceDay.entries.firstOrNull { it.raw == row.serviceDay }
            ?.let { it to Lists(row.inDepartures.toDepartures(), row.outDepartures.toDepartures()) }
    }.toMap()

    val rail: RailRange = RailRange.of(days.values.flatMap { it.inbound + it.outbound }.map { it.serviceMinutes })

    fun runs(day: ServiceDay): Boolean = day in days

    val runsOn: List<ServiceDay> get() = ServiceDay.entries.filter(::runs)

    /** The same orientation as [PlainSchedule.departures]: 0 is `in`, 1 is `out`, optionally falling back. */
    fun departures(day: ServiceDay, direction: Int, fallingBack: Boolean): List<Departure> {
        val lists = days[day] ?: return emptyList()
        val primary = if (direction == 1) lists.outbound else lists.inbound
        val fallback = if (direction == 1) lists.inbound else lists.outbound
        return if (primary.isEmpty() && fallingBack) fallback else primary
    }
}
