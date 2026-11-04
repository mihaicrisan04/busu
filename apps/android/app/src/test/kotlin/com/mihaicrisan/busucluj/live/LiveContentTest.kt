package com.mihaicrisan.busucluj.live

import com.mihaicrisan.busucluj.station.StationTimes.Row
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/** The ongoing notification's words: approximate rows keep their "~" everywhere they show. */
class LiveContentTest {
    private val resources = EnglishStrings()

    // 22:50 in Cluj
    private val now = Instant.parse("2026-11-03T20:50:00Z")

    private fun at(minutes: Long): Instant = now.plusSeconds(minutes * 60)

    @Test
    fun aWatchedStationMarksEstimatedAndApproximateRows() {
        val frame = LiveFrame.Station(
            rows = listOf(
                Row("35", 3, Time.Estimated(at(3))),
                Row("25", 3, Time.Minutes(4, at(4))),
                Row("101", 0, Time.Scheduled(at(14), exact = false)),
                Row("9", 3, Time.Scheduled(at(20), exact = true)),
            ),
            updatedAt = now,
        )
        val content = LiveContent.of(resources, LiveWatch.Station(1, "Unirii"), frame)!!
        assertEquals(listOf("35  ~22:53", "25  4 min", "101  ~23:04", "9  23:10"), content.rows)
        assertEquals("35  ~22:53  ·  25  4 min  ·  101  ~23:04  ·  9  23:10", content.text)
        assertEquals("~22:53", content.chip)
        assertEquals("Unirii", content.title)
    }

    @Test
    fun anApproximatePassLeadsTheChipWithItsTilde() {
        val frame = LiveFrame.Station(listOf(Row("101", 0, Time.Scheduled(at(14), exact = false))), updatedAt = now)
        assertEquals("~23:04", LiveContent.of(resources, LiveWatch.Station(1, "Unirii"), frame)!!.chip)
    }

    @Test
    fun aFollowedBusWhosePositionAgesReadsAbout() {
        val frame = LiveFrame.Bus(Follow.Reading.Due(Time.Estimated(at(8))), progress = null, updatedAt = now)
        val content = LiveContent.of(resources, LiveWatch.Bus(1, "Unirii", "v35", "35", 3, "Gara"), frame)!!
        assertEquals("About 22:58 at Unirii", content.text)
        assertEquals("~22:58", content.chip)
    }
}
