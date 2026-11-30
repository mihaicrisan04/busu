package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.station.StationTimes
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSamplesTest {
    private val now = WidgetSamples.now

    @Test
    fun everySampleReads0941InClujToday() {
        val local = now.atZone(City.zone)
        assertEquals(LocalDate.now(City.zone), local.toLocalDate())
        assertEquals(LocalTime.of(9, 41), local.toLocalTime())
    }

    @Test
    fun uniriiShows25And35LiveAnd101Scheduled() {
        val sample = WidgetSamples.unirii()
        assertEquals("Unirii", sample.name)
        assertEquals(now, sample.updatedAt)
        assertEquals(listOf("25", "101", "35"), sample.rows.map { it.line })
        assertEquals(StationTimes.Time.Minutes(3, now.plusSeconds(3 * 60)), sample.rows[0].time)
        assertEquals(StationTimes.Time.Scheduled(now.plusSeconds(11 * 60), exact = true), sample.rows[1].time)
        assertEquals(StationTimes.Time.Minutes(7, now.plusSeconds(7 * 60)), sample.rows[2].time)
        assertEquals("09:52", StationTimes.clockTime(sample.rows[1].time.at))
    }

    @Test
    fun everyUniriiRowHasTwoLaterBuses() {
        WidgetSamples.unirii().rows.forEach { row ->
            assertEquals(listOf(10L, 20L).map { row.time.at.plusSeconds(it * 60) }, row.later.map { it.at })
        }
    }

    @Test
    fun line25At0941ShowsTheBusThatLeftThenTheNextThree() {
        val board = DepartureBoard.at(WidgetSamples.line25.terminals.single(), now, rows = 4, zone = City.zone)
        assertEquals("09:38", board.departed?.text)
        assertEquals(listOf("09:44", "09:50", "09:56"), board.upcoming.map { it.text })
    }

    @Test
    fun theTwoLinesBoardMatchesThePaywallsDrawing() {
        val columns = WidgetSamples.twoLines.flatMap { it.lineAt(now, rows = 4).columns }
        assertEquals(listOf("Clăbucet", "Snagov Nord", "Zorilor", "P-ța Gării Sud"), columns.map { it.terminal })
        fun times(index: Int) = columns[index].board.let { listOfNotNull(it.departed) + it.upcoming }.map { it.text }
        assertEquals(listOf("09:39", "09:44", "09:49", "09:54"), times(0))
        assertEquals(listOf("09:40", "09:46", "09:52", "09:58"), times(1))
    }
}
