package com.mihaicrisan.busucluj.data

import com.mihaicrisan.busucluj.data.convex.dto.PlainSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveStatusTest {
    private fun utc(text: String) = Instant.parse("${text}:00Z").toEpochMilli()

    @Test
    fun `offline wins over everything`() {
        val now = utc("2026-10-28T12:00")
        assertEquals(LiveStatus.OFFLINE, LiveStatus.resolve(true, true, now, now))
    }

    @Test
    fun `loading until the first tick`() {
        assertEquals(LiveStatus.LOADING, LiveStatus.resolve(false, false, null, utc("2026-10-28T23:00")))
    }

    @Test
    fun `asleep only outside service hours with no buses`() {
        val night = utc("2026-10-28T23:00")
        val day = utc("2026-10-28T12:00")
        assertEquals(LiveStatus.ASLEEP, LiveStatus.resolve(false, false, night, night))
        assertEquals(LiveStatus.RUNNING, LiveStatus.resolve(false, true, night, night))
        assertEquals(LiveStatus.LOADING, LiveStatus.resolve(false, false, day, day))
    }

    @Test
    fun `an empty day map stops loading after the grace`() {
        val tick = utc("2026-10-28T12:00")
        assertEquals(LiveStatus.RUNNING, LiveStatus.resolve(false, false, tick, tick + LiveStatus.LOADING_GRACE_MS + 1))
    }

    @Test
    fun `service hour edges follow the backend`() {
        assertFalse(LiveStatus.isServiceHours(Instant.parse("2026-10-28T02:59:00Z")))
        assertTrue(LiveStatus.isServiceHours(Instant.parse("2026-10-28T03:00:00Z")))
        assertTrue(LiveStatus.isServiceHours(Instant.parse("2026-10-28T19:59:00Z")))
        assertFalse(LiveStatus.isServiceHours(Instant.parse("2026-10-28T20:00:00Z")))
    }

    @Test
    fun `first departure skips late runs and the past`() {
        val row = PlainSchedule(
            id = "x",
            routeShortName = "25",
            serviceDay = "lv",
            routeLongName = "",
            serviceName = "",
            serviceStart = "",
            inStopName = "",
            outStopName = "",
            inDepartures = listOf("00:20", "05:40", "06:10"),
            outDepartures = listOf("05:12", "23:30"),
        )
        val today = LocalDate.of(2026, 10, 28)
        val lateEvening = today.atTime(23, 0)
        assertEquals(LiveStatus.nextServiceMorning(lateEvening), today.plusDays(1))
        assertEquals("05:12", LiveStatus.firstDeparture(listOf(row), today.plusDays(1), lateEvening)?.text)
        val halfFive = LocalDateTime.of(today, java.time.LocalTime.of(5, 30))
        assertEquals(today, LiveStatus.nextServiceMorning(halfFive))
        assertEquals("05:40", LiveStatus.firstDeparture(listOf(row), today, halfFive)?.text)
    }

    @Test
    fun `after midnight the first departure is the morning's, not a night run`() {
        val night = PlainSchedule(
            id = "x",
            routeShortName = "25N",
            serviceDay = "lv",
            routeLongName = "",
            serviceName = "",
            serviceStart = "",
            inStopName = "",
            outStopName = "",
            inDepartures = listOf("23:00", "00:05", "00:35", "01:10"),
            outDepartures = listOf("05:12", "23:30", "00:45"),
        )
        val oneAm = LocalDateTime.of(2026, 10, 28, 1, 0)
        assertEquals(oneAm.toLocalDate(), LiveStatus.nextServiceMorning(oneAm))
        assertEquals("05:12", LiveStatus.firstDeparture(listOf(night), oneAm.toLocalDate(), oneAm)?.text)
    }
}
