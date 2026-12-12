package com.mihaicrisan.busucluj.feature.map.sheet

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import com.mihaicrisan.busucluj.data.model.Departure
import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The wheels-only timetable's rules, kept out of the composables so they can be
 * tested: where a drum rests and which way a day switch spins it. Twin of iOS `TimetableAnchor`.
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

/** One row a drum draws: a departure, dimmed once gone on today, or the dash. */
internal sealed interface DrumRow {
    data class Time(val departure: Departure, val isPast: Boolean) : DrumRow

    data object Dash : DrumRow
}

/**
 * What a drum draws while a day switch is in flight: the old day's visible rows
 * leaving and the new day's arriving, a drum's height apart, under one animated
 * offset. A row shows in slot `base + index − offset`, slot 1 being the resting
 * row, and a day fades as the offset moves away from it. Rapid taps retarget
 * from where the strip is drawn: the newest day lands a drum's height past every day
 * still showing in the direction of travel, so a reversal never swaps rows that
 * are on screen. Immutable; each step returns the next strip. Twin of iOS `DayStrip`.
 */
internal data class DayStrip(
    val groups: List<Group> = emptyList(),
    /** Where the offset rests, or is headed. Never reset, so every switch starts from the value on screen. */
    val target: Float = 0f,
    private val nextId: Int = 0,
) {
    /** One day's rows, top to bottom resting −1 … +4; null where the day has no row. */
    data class Group(
        val id: Int,
        /** Strip index of the top row (fractional when a fling left it mid-row). */
        val base: Float,
        /** The offset at which the group is fully opaque; it fades over a drum's height. */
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
        /** Rows a drum shows: one above the resting row, four below. */
        const val ROWS = 6

        /** The most days kept in flight: 18 rows. */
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
 * How a drum's rows turn away from the resting row, by distance in rows: they
 * ride a wheel seen from the front, turning and closing up toward its edge, and
 * fade. [shift] is in rows. The list and the day strip both read it, so a switch
 * hands over without a jump.
 */
internal data class DrumFalloff(val scale: Float, val alpha: Float, val rotationX: Float, val shift: Float) {
    companion object {
        /** The wheel's radius in rows: big, so only a gentle slice of it shows. */
        const val RADIUS = 7f

        /** Opacity at 0 to 4 rows away. */
        private val Alphas = floatArrayOf(1f, 0.8f, 0.62f, 0.45f, 0.3f)
        private val Farthest = Alphas.lastIndex
        private const val QuarterTurn = (PI / 2).toFloat()

        fun at(distance: Float): DrumFalloff {
            val away = abs(distance).coerceAtMost(Farthest.toFloat())
            val lower = away.toInt()
            val upper = minOf(lower + 1, Farthest)
            val alpha = Alphas[lower] + (Alphas[upper] - Alphas[lower]) * (away - lower)
            // radians round the wheel; past its edge rows keep going in a straight line, off screen
            val angle = (distance / RADIUS).coerceIn(-QuarterTurn, QuarterTurn)
            return DrumFalloff(
                // farther round the wheel is farther away, so a little smaller
                scale = 3f / (4f - cos(angle)),
                alpha = alpha,
                rotationX = -angle * 180f / PI.toFloat(),
                shift = RADIUS * sin(angle) - RADIUS * angle,
            )
        }
    }
}

/**
 * A line's timetable parsed once per schedule: departures per day and
 * direction.
 */
internal class TimetableDays(schedule: List<PlainSchedule>) {
    private class Lists(val inbound: List<Departure>, val outbound: List<Departure>)

    private val days: Map<ServiceDay, Lists> = schedule.mapNotNull { row ->
        ServiceDay.entries.firstOrNull { it.raw == row.serviceDay }
            ?.let { it to Lists(row.inDepartures.toDepartures(), row.outDepartures.toDepartures()) }
    }.toMap()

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
