package com.mihaicrisan.busucluj.widget

import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable

/**
 * The station widget's rows: the next bus of each line, soonest first, counted
 * down from one fetch. Twin of iOS `StationCountdown`.
 */
object StationCountdown {
    @Serializable
    data class Arrival(val line: String, val routeType: Int, val arrivalMillis: Long) {
        val arrival: Instant get() = Instant.ofEpochMilli(arrivalMillis)
    }

    data class Row(val line: String, val routeType: Int, val minutes: Int)

    /** Up to [limit] lines at [time]. A bus drops off once its rounded minutes go below zero, and the line's next bus takes its place. */
    fun rows(arrivals: List<Arrival>, time: Instant, limit: Int = 3): List<Row> =
        arrivals
            .map { Row(it.line, it.routeType, minutes(until = it.arrival, from = time)) }
            .filter { it.minutes >= 0 }
            .sortedBy { it.minutes }
            .distinctBy { it.line }
            .take(limit)

    /** One moment per minute from [start] while any bus is still on the board. */
    fun entryDates(arrivals: List<Arrival>, start: Instant, limit: Int = 60): List<Instant> {
        val last = arrivals.maxOfOrNull { it.arrival } ?: return listOf(start)
        return (0 until limit)
            .map { start.plusSeconds(it * 60L) }
            .filter { !it.isAfter(last.plusSeconds(90)) }
    }

    /** Whole minutes, halves rounded away from zero like Swift's `rounded()`. */
    fun minutes(until: Instant, from: Instant): Int =
        (Duration.between(from, until).toMillis() / 60_000.0).toBigDecimal().setScale(0, RoundingMode.HALF_UP).toInt()
}
