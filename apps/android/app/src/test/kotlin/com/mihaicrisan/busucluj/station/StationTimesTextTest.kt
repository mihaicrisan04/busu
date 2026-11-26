package com.mihaicrisan.busucluj.station

import com.mihaicrisan.busucluj.live.EnglishStrings
import com.mihaicrisan.busucluj.station.StationTimes.Time
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class StationTimesTextTest {
    private val english = EnglishStrings()

    /** 22:58 in Cluj. */
    private val at = Instant.parse("2026-11-18T20:58:00Z")

    @Test
    fun `TalkBack reads a published departure as its time and only an estimate as about it`() {
        assertEquals("22:58", english.spokenTime(Time.Scheduled(at, exact = true)))
        assertEquals("at about 22:58", english.spokenTime(Time.Scheduled(at, exact = false)))
        assertEquals("at about 22:58", english.spokenTime(Time.Estimated(at)))
        assertEquals("arriving now", english.spokenTime(Time.Minutes(0, at)))
    }

    @Test
    fun `a row's terse time is short minutes while its bus is fresh`() {
        assertEquals("now", english.stationRowTime(Time.Minutes(0, at)))
        assertEquals("~22:58", english.stationRowTime(Time.Estimated(at)))
        assertEquals("22:58", english.stationRowTime(Time.Scheduled(at, exact = true)))
    }
}
