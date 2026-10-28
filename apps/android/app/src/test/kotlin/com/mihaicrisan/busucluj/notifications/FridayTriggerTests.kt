package com.mihaicrisan.busucluj.notifications

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FridayTriggerTests {
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private fun date(text: String): Instant =
        LocalDateTime.parse(text, format).atZone(FridayTrigger.zone).toInstant()

    private fun utc(text: String): Instant =
        LocalDateTime.parse(text, format).atZone(ZoneId.of("UTC")).toInstant()

    @Test
    fun firesOnFridayMorning() {
        assertTrue(FridayTrigger.shouldFire(date("2026-07-31 07:00"), lastFired = null))
    }

    @Test
    fun windowEdges() {
        assertTrue(FridayTrigger.shouldFire(date("2026-07-31 05:00"), lastFired = null))
        assertTrue(FridayTrigger.shouldFire(date("2026-07-31 11:59"), lastFired = null))
        assertFalse(FridayTrigger.shouldFire(date("2026-07-31 04:59"), lastFired = null))
        assertFalse(FridayTrigger.shouldFire(date("2026-07-31 12:00"), lastFired = null))
    }

    @Test
    fun notOnOtherWeekdays() {
        assertFalse(FridayTrigger.shouldFire(date("2026-07-30 07:00"), lastFired = null))
        assertFalse(FridayTrigger.shouldFire(date("2026-08-01 07:00"), lastFired = null))
    }

    @Test
    fun oncePerFridayGuard() {
        val now = date("2026-07-31 08:00")
        assertFalse(FridayTrigger.shouldFire(now, lastFired = "2026-07-31"))
        assertTrue(FridayTrigger.shouldFire(now, lastFired = "2026-07-24"))
    }

    @Test
    fun dayStampUsesClujTime() {
        // 23:30 UTC thursday is 02:30 friday in Cluj (EEST)
        assertEquals("2026-07-31", FridayTrigger.dayStamp(utc("2026-07-30 23:30")))
    }

    @Test
    fun nextFallbackIsTodayBeforeHalfPastSeven() {
        assertEquals(
            date("2026-07-31 07:30"),
            FridayTrigger.nextFallback(date("2026-07-31 06:00")),
        )
    }

    @Test
    fun nextFallbackRollsOverAtHalfPastSeven() {
        assertEquals(
            date("2026-08-07 07:30"),
            FridayTrigger.nextFallback(date("2026-07-31 07:30")),
        )
        assertEquals(
            date("2026-08-07 07:30"),
            FridayTrigger.nextFallback(date("2026-07-31 09:00")),
        )
    }

    @Test
    fun nextFallbackFromOtherWeekdays() {
        assertEquals(
            date("2026-07-31 07:30"),
            FridayTrigger.nextFallback(date("2026-07-25 12:00")),
        )
        assertEquals(
            date("2026-07-31 07:30"),
            FridayTrigger.nextFallback(date("2026-07-30 23:59")),
        )
    }

    @Test
    fun nextFallbackSurvivesDstSwitch() {
        // Romania leaves EEST on 2026-10-25; the Friday after is still 07:30 local
        val next = FridayTrigger.nextFallback(date("2026-10-24 10:00"))
        assertEquals(date("2026-10-30 07:30"), next)
        assertEquals("07:30", DateTimeFormatter.ofPattern("HH:mm").format(next.atZone(FridayTrigger.zone)))
    }

    @Test
    fun rearmsNextWeekRightAfterFiring() {
        val firedAt = date("2026-07-31 07:30")
        val lastFired = FridayTrigger.dayStamp(firedAt)
        assertEquals(date("2026-08-07 07:30"), FridayTrigger.nextTrigger(firedAt, lastFired))
        assertEquals(date("2026-08-07 07:30"), FridayTrigger.nextTrigger(date("2026-07-31 09:15"), lastFired))
    }

    @Test
    fun skipsTodayWhenAlreadyFiredBeforeFallbackTime() {
        assertEquals(
            date("2026-08-07 07:30"),
            FridayTrigger.nextTrigger(date("2026-07-31 06:00"), lastFired = "2026-07-31"),
        )
    }

    @Test
    fun staleStampDoesNotBlockNextFriday() {
        assertEquals(
            date("2026-07-31 07:30"),
            FridayTrigger.nextTrigger(date("2026-07-31 06:00"), lastFired = "2026-07-24"),
        )
        assertEquals(
            date("2026-07-31 07:30"),
            FridayTrigger.nextTrigger(date("2026-07-27 12:00"), lastFired = null),
        )
    }

    @Test
    fun weeklyFireLoopKeepsArming() {
        var alarm = FridayTrigger.nextTrigger(date("2026-07-28 12:00"), lastFired = null)
        var lastFired: String? = null
        repeat(4) { week ->
            assertEquals(date("2026-07-31 07:30").plus(Duration.ofDays(7L * week)), alarm)
            assertTrue(FridayTrigger.shouldFire(alarm, lastFired))
            lastFired = FridayTrigger.dayStamp(alarm)
            alarm = FridayTrigger.nextTrigger(alarm, lastFired)
        }
    }

    @Test
    fun announcesDuringFridayServiceHours() {
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-07-31 09:00"), lastShown = null))
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-07-31 18:30"), lastShown = null))
    }

    @Test
    fun announceWindowFollowsServiceHoursInSummer() {
        // EEST: service hours 03:00–20:00 UTC are 06:00–23:00 in Cluj
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-07-31 05:59"), lastShown = null))
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-07-31 06:00"), lastShown = null))
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-07-31 22:59"), lastShown = null))
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-07-31 23:00"), lastShown = null))
    }

    @Test
    fun announceWindowFollowsServiceHoursInWinter() {
        // EET: 05:00–22:00 in Cluj
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-11-06 04:59"), lastShown = null))
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-11-06 05:00"), lastShown = null))
        assertTrue(FridayTrigger.shouldAnnounce(date("2026-11-06 21:59"), lastShown = null))
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-11-06 22:00"), lastShown = null))
    }

    @Test
    fun noAnnouncementOnOtherDays() {
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-07-30 09:00"), lastShown = null)) // thursday
        assertFalse(FridayTrigger.shouldAnnounce(date("2026-08-01 09:00"), lastShown = null)) // saturday
    }

    @Test
    fun announcesOncePerFriday() {
        val now = date("2026-07-31 15:00")
        assertFalse(FridayTrigger.shouldAnnounce(now, lastShown = "2026-07-31"))
        assertTrue(FridayTrigger.shouldAnnounce(now, lastShown = "2026-07-24"))
    }
}
