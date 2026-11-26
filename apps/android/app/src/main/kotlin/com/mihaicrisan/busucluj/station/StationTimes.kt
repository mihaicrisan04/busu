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
        /** Where it's headed; null in snapshots saved before rows named it. */
        val headsign: String? = null,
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
                headsign = arrival.headsign,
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
    data class Scheduled(
        val line: String,
        val routeType: Int,
        val passesMillis: List<Long>,
        val exact: Boolean = false,
        /** Where it's headed; null in timetables saved before rows named it. */
        val headsign: String? = null,
    ) {
        val passes: List<Pass>
            get() = passesMillis.map { Pass(line, routeType, Instant.ofEpochMilli(it), exact, headsign) }

        companion object {
            fun of(direction: StopDayLine) = Scheduled(
                direction.routeShortName,
                direction.routeType,
                direction.passes.map(Double::toLong),
                direction.exact,
                direction.headsign,
            )
        }
    }

    /** One scheduled pass at the station: the published departure when [exact], otherwise roughly when the bus comes. */
    data class Pass(val line: String, val routeType: Int, val at: Instant, val exact: Boolean, val headsign: String?)

    /** A bus after a row's next one, as a clock time: "~22:58" unless it's a fresh live bus or the published departure. */
    data class Later(val at: Instant, val approximate: Boolean)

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

    /** A row on the widget or the watched station's notification. */
    data class Row(
        val line: String,
        val routeType: Int,
        val time: Time,
        val headsign: String? = null,
        /** The next buses of the same line and direction after this one. */
        val later: List<Later> = emptyList(),
    )

    /**
     * One [key]'s line at a station: its next bus, live while one can be
     * trusted ([bus]), otherwise its next pass, then up to two after it.
     */
    data class Line<K, B>(
        val key: K,
        val line: String,
        val routeType: Int,
        val headsign: String?,
        /** The live bus shown, null when only the timetable vouches for the line. */
        val bus: B?,
        val time: Time,
        val later: List<Later>,
    )

    sealed interface Order<in K> {
        /** Soonest first, as the backend orders a watched station's pushes. */
        data object Soonest : Order<Any?>

        /** Starred lines, then lines with a live bus, then the timetable's, each soonest first. */
        class StarredFirst<K>(val isStarred: (K) -> Boolean) : Order<K>
    }

    /** A live bus and a pass this close together are taken for the same run. */
    val SAME_RUN: Duration = Duration.ofMinutes(3)

    /**
     * Every key's line at [now]: its soonest live bus still worth showing,
     * otherwise its next scheduled pass, then the two after it. The key is what
     * a line groups by: a line, a line one way, a trip. The widget, the watched
     * station and the app's station rows all read their lines from here. Twin
     * of iOS `StationCountdown.lines`.
     */
    fun <K, B> lines(
        live: List<Pair<K, B>>,
        scheduled: List<Pair<K, Pass>>,
        now: Instant,
        order: Order<K>,
        arrival: (B) -> Live,
    ): List<Line<K, B>> {
        val buses = live
            .mapNotNull { (key, bus) ->
                val estimate = arrival(bus)
                liveTime(estimate, now)?.let { Trusted(key, bus, estimate, it) }
            }
            .sortedBy { it.estimate.arrival }
            .groupBy { it.key }
        val passes = scheduled
            .filter { (_, pass) -> minutes(until = pass.at, from = now) >= 0 }
            .sortedBy { (_, pass) -> pass.at }
            .groupBy({ it.first }, { it.second })
        val liveLines = buses.map { (key, trip) ->
            val next = trip.first()
            Line(
                key = key,
                line = next.estimate.line,
                routeType = next.estimate.routeType,
                headsign = next.estimate.headsign,
                bus = next.bus,
                time = next.time,
                later = later(
                    buses = trip.drop(1).map { Later(it.estimate.arrival, it.time.isApproximate) },
                    passes = passes[key].orEmpty(),
                    lastBus = trip.last().estimate.arrival,
                ),
            )
        }
        val scheduledLines = passes.filterKeys { it !in buses }.map { (key, passes) ->
            val next = passes.first()
            Line<K, B>(
                key = key,
                line = next.line,
                routeType = next.routeType,
                headsign = next.headsign,
                bus = null,
                time = Time.Scheduled(next.at, next.exact),
                later = later(buses = emptyList(), passes = passes.drop(1), lastBus = null),
            )
        }
        return (liveLines + scheduledLines).sortedWith(order.comparator())
    }

    /** The widget's rows: one per line one way, starred lines first. */
    fun rows(
        live: List<Live>,
        scheduled: List<Scheduled>,
        now: Instant,
        limit: Int = 3,
        starred: Set<String> = emptySet(),
    ): List<Row> = lines(
        live = live.map { Direction(it.line, it.headsign) to it },
        scheduled = scheduled.flatMap { it.passes }.map { Direction(it.line, it.headsign) to it },
        now = now,
        order = Order.StarredFirst { it.line in starred },
        arrival = { it },
    ).take(limit).map(::row)

    /** A watched station's rows: one per line, soonest first, the way the backend pushes them so the two never disagree. */
    fun watchRows(live: List<Live>, scheduled: List<Scheduled>, now: Instant, limit: Int = 3): List<Row> = lines(
        live = live.map { it.line to it },
        scheduled = scheduled.flatMap { it.passes }.map { it.line to it },
        now = now,
        order = Order.Soonest,
        arrival = { it },
    ).take(limit).map(::row)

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

    /**
     * True when the saved timetable is missing, from another day in Cluj, saved
     * before passes named their destination, or has a line with no pass left in
     * any direction.
     */
    fun isTimetableDue(saved: Timetable?, now: Instant, zone: ZoneId = FridayTrigger.zone): Boolean {
        saved ?: return true
        val savedAt = Instant.ofEpochMilli(saved.savedAtMillis)
        if (savedAt.atZone(zone).toLocalDate() != now.atZone(zone).toLocalDate()) return true
        if (saved.lines.any { it.headsign == null }) return true
        val exhausted = saved.lines.isEmpty() ||
            saved.lines.groupBy { it.line }.values.any { directions -> directions.all { nextPass(it, now) == null } }
        return exhausted && Duration.between(savedAt, now) >= EXHAUSTED_RETRY
    }

    /** "22:58" on Cluj's clock. */
    fun clockTime(at: Instant, zone: ZoneId = FridayTrigger.zone): String = clock.format(at.atZone(zone))

    /** Whole minutes, halves rounded away from zero like Swift's `rounded()`. */
    fun minutes(until: Instant, from: Instant): Int =
        (Duration.between(from, until).toMillis() / 60_000.0).toBigDecimal().setScale(0, RoundingMode.HALF_UP).toInt()

    /**
     * The two buses after a line's next one: further live buses first, then
     * passes clear of the last of them by [SAME_RUN], so a bus already shown
     * doesn't come back as its own scheduled pass.
     */
    private fun later(buses: List<Later>, passes: List<Pass>, lastBus: Instant?): List<Later> {
        val clear = passes
            .filter { pass -> lastBus == null || Duration.between(lastBus, pass.at) > SAME_RUN }
            .map { Later(it.at, approximate = !it.exact) }
        return (buses + clear).take(2)
    }

    /** Ties fall to the line, then its destination, so equal rows keep their order between updates. */
    private fun <K> Order<K>.comparator(): Comparator<Line<K, *>> {
        val soonest = compareBy<Line<K, *>>({ it.time.at }, { it.line }, { it.headsign })
        return when (this) {
            Order.Soonest -> soonest
            is Order.StarredFirst -> compareBy<Line<K, *>>({ !isStarred(it.key) }, { it.bus == null }).then(soonest)
        }
    }

    private fun row(line: Line<*, *>) = Row(line.line, line.routeType, line.time, line.headsign, line.later)

    /** A line one way: the widget keeps one row for each. */
    private data class Direction(val line: String, val headsign: String?)

    private data class Trusted<K, B>(val key: K, val bus: B, val estimate: Live, val time: Time)

    /** Like a live bus, a pass drops once its rounded minutes go below zero. */
    private fun nextPass(line: Scheduled, now: Instant): Instant? =
        line.passesMillis.map(Instant::ofEpochMilli).filter { minutes(until = it, from = now) >= 0 }.minOrNull()
}
