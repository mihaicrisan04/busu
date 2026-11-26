package com.mihaicrisan.busucluj.widget

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StationCountdownTest {
    private val start = Instant.parse("2026-11-03T12:00:00Z")

    private fun arrival(line: String, minutes: Double) =
        StationCountdown.Arrival(line, routeType = 3, arrivalMillis = start.toEpochMilli() + (minutes * 60_000).toLong())

    private fun rows(arrivals: List<StationCountdown.Arrival>, after: Double) =
        StationCountdown.rows(arrivals, start.plusMillis((after * 60_000).toLong())).map { "${it.line} ${it.minutes}" }

    @Test
    fun showsTheNextBusOfEachLineSoonestFirst() {
        val arrivals = listOf(arrival("35", 6.0), arrival("25", 2.0), arrival("25", 9.0), arrival("9", 4.0))
        assertEquals(listOf("25 2", "9 4", "35 6"), rows(arrivals, after = 0.0))
    }

    @Test
    fun keepsThreeLines() {
        val arrivals = listOf(arrival("1", 1.0), arrival("2", 2.0), arrival("3", 3.0), arrival("4", 4.0))
        assertEquals(listOf("1 1", "2 2", "3 3"), rows(arrivals, after = 0.0))
    }

    @Test
    fun countsDownThenDropsAnArrivedBusForTheLinesNext() {
        val arrivals = listOf(arrival("25", 2.0), arrival("25", 9.0))
        assertEquals(listOf("25 1"), rows(arrivals, after = 1.0))
        assertEquals(listOf("25 0"), rows(arrivals, after = 2.0))
        assertEquals(listOf("25 6"), rows(arrivals, after = 3.0))
    }

    @Test
    fun entriesRunOneMinuteApartUntilTheLastBusLeaves() {
        val dates = StationCountdown.entryDates(listOf(arrival("25", 3.0)), start)
        assertEquals(5, dates.size)
        assertEquals(start.plusSeconds(60), dates[1])
        assertTrue(StationCountdown.rows(listOf(arrival("25", 3.0)), dates.last()).isEmpty())
    }

    @Test
    fun noArrivalsIsOneEmptyEntry() {
        assertEquals(listOf(start), StationCountdown.entryDates(emptyList(), start))
    }

    @Test
    fun halfMinutesRoundAwayFromZero() {
        assertEquals(3, StationCountdown.minutes(until = start.plusSeconds(150), from = start))
        assertEquals(-1, StationCountdown.minutes(until = start, from = start.plusSeconds(30)))
    }
}
