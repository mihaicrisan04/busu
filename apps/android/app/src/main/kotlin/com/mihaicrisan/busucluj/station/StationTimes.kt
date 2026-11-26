package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.data.convex.dto.StopArrival
import com.mihaicrisan.busucluj.data.convex.dto.StopDayLine
import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable

/**
 * A station's next buses, honest about how old the live data is: the timetable
 * underneath, live minutes only while they're fresh, then an estimated clock
 * time, then the timetable again. Drives every station surface: the sheet, the
 * sideways board, starred stations, the widget and the watched station on the
 * lock screen. Twin of iOS `StationCountdown`.
 */
object StationTimes {
    /** Live minutes show only while the data is this young. */
    val LIVE_FOR: Duration = Duration.ofMinutes(2)

    /** Until then an older bus still shows as its estimated clock time; past it the line is scheduled only. */
    val ESTIMATE_FOR: Duration = Duration.ofMinutes(10)

    /** A timetable whose passes ran out is fetched again at most this often (night, or a next-pass-only answer). */
    private val EXHAUSTED_RETRY: Duration = Duration.ofMinutes(5)

    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * One bus heading for the station. [observedAtMillis] is when the data was
     * true: the bus's position, or the fetch when the clocks disagree.
     */
    @Serializable
    data class Live(
        val line: String,
        val routeType: Int,
        val vehicleId: String,
        val arrivalMillis: Long,
        val observedAtMillis: Long,
        val stopsAway: Int = 0,
    ) {
        val arrival: Instant get() = Instant.ofEpochMilli(arrivalMillis)
        val observedAt: Instant get() = Instant.ofEpochMilli(observedAtMillis)

        companion object {
            /** The backend counts the ETA to the moment it answered; the position's age only says how fresh it is. */
            fun of(arrival: StopArrival, fetchedAt: Instant) = Live(
                line = arrival.routeShortName,
                routeType = arrival.routeType,
                vehicleId = arrival.vehicleId,
                arrivalMillis = fetchedAt.toEpochMilli() + arrival.etaMinutes * 60_000L,
                observedAtMillis = minOf(arrival.positionAt.toLong(), fetchedAt.toEpochMilli()),
                stopsAway = arrival.stopsAway,
            )
        }
    }

    /**
     * One line+direction's scheduled passes at the station today, in epoch
     * milliseconds. [exact] only at the line's first stop, where they are the
     * published departures; a timetable saved before it existed reads as
     * approximate. A line's directions stay apart, so a row is exact only when
     * its own pass is.
     */
    @Serializable
    data class Scheduled(val line: String, val routeType: Int, val passesMillis: List<Long>, val exact: Boolean = false) {
        companion object {
            fun of(direction: StopDayLine) =
                Scheduled(direction.routeShortName, direction.routeType, direction.passes.map(Double::toLong), direction.exact)
        }
    }

    /** A station's scheduled passes and when they were saved. */
    @Serializable
    data class Timetable(val lines: List<Scheduled>, val savedAtMillis: Long)

    sealed interface Time {
        val at: Instant

        /** Read with a "~": an aging bus, or a pass that adds an estimated ride to the published departure. */
        val isApproximate: Boolean get() = this is Estimated || this is Scheduled && !exact

        /** Fresh live data: minutes to go. */
        data class Minutes(val minutes: Int, override val at: Instant) : Time

        /** Live data a few minutes old: the clock time the bus was expected, "~22:58". */
        data class Estimated(override val at: Instant) : Time

        /** From the timetable: "22:58" when it's the published departure, else "~22:58". */
        data class Scheduled(override val at: Instant, val exact: Boolean) : Time
    }

    data class Row(val line: String, val routeType: Int, val time: Time)

    /** The soonest [limit] lines at [now], one row each: a live bus when one is still trustworthy, else the line's soonest pass in any direction. */
    fun rows(live: List<Live>, scheduled: List<Scheduled>, now: Instant, limit: Int = 3): List<Row> {
        val liveRows = live
            .mapNotNull { bus -> liveTime(bus, now)?.let { Row(bus.line, bus.routeType, it) } }
            .sortedBy { it.time.at }
            .distinctBy { it.line }
        val liveLines = liveRows.map { it.line }.toSet()
        val scheduledRows = scheduled
            .filter { it.line !in liveLines }
            .mapNotNull { line -> nextPass(line, now)?.let { Row(line.line, line.routeType, Time.Scheduled(it, line.exact)) } }
            .sortedBy { it.time.at }
            .distinctBy { it.line }
        return (liveRows + scheduledRows)
            .sortedWith(compareBy<Row>({ it.time.at }, { it.line }))
            .take(limit)
    }

    /** What a live bus shows at [now], or null once it's too old or its time has passed. */
    fun liveTime(bus: Live, now: Instant): Time? {
        val age = Duration.between(bus.observedAt, now)
        val minutes = minutes(until = bus.arrival, from = now)
        return when {
            age > ESTIMATE_FOR || minutes < 0 -> null
            age <= LIVE_FOR -> Time.Minutes(minutes, bus.arrival)
            else -> Time.Estimated(bus.arrival)
        }
    }

    /** The next moment after [now] any row could read differently, null when nothing will change. */
    fun nextChange(live: List<Live>, scheduled: List<Scheduled>, now: Instant): Instant? {
        val liveChanges = live.flatMap { bus ->
            when (liveTime(bus, now)) {
                is Time.Minutes -> listOf(
                    // rounded minutes tick over just past the half minute
                    bus.arrival.minusSeconds(minutes(until = bus.arrival, from = now) * 60L - 30).plusMillis(1),
                    bus.observedAt.plus(LIVE_FOR).plusMillis(1),
                )
                is Time.Estimated -> listOf(bus.arrival.plusSeconds(30), bus.observedAt.plus(ESTIMATE_FOR).plusMillis(1))
                else -> emptyList()
            }
        }
        val passChanges = scheduled.flatMap { line -> line.passesMillis.map { Instant.ofEpochMilli(it).plusSeconds(30) } }
        return (liveChanges + passChanges).filter { it.isAfter(now) }.minOrNull()
    }

    /** True when the saved timetable is missing, from another day in Cluj, or has a line with no pass left in any direction. */
    fun isTimetableDue(saved: Timetable?, now: Instant, zone: ZoneId = FridayTrigger.zone): Boolean {
        saved ?: return true
        val savedAt = Instant.ofEpochMilli(saved.savedAtMillis)
        if (savedAt.atZone(zone).toLocalDate() != now.atZone(zone).toLocalDate()) return true
        val exhausted = saved.lines.isEmpty() ||
            saved.lines.groupBy { it.line }.values.any { directions -> directions.all { nextPass(it, now) == null } }
        return exhausted && Duration.between(savedAt, now) >= EXHAUSTED_RETRY
    }

    /** "22:58" on Cluj's clock. */
    fun clockTime(at: Instant, zone: ZoneId = FridayTrigger.zone): String = clock.format(at.atZone(zone))

    /** Whole minutes, halves rounded away from zero like Swift's `rounded()`. */
    fun minutes(until: Instant, from: Instant): Int =
        (Duration.between(from, until).toMillis() / 60_000.0).toBigDecimal().setScale(0, RoundingMode.HALF_UP).toInt()

    /** Like a live bus, a pass drops once its rounded minutes go below zero. */
    private fun nextPass(line: Scheduled, now: Instant): Instant? =
        line.passesMillis.map(Instant::ofEpochMilli).filter { minutes(until = it, from = now) >= 0 }.minOrNull()
}
