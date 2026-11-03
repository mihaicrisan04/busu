package com.mihaicrisan.busucluj.widget

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetClockTest {
    private val now = Instant.parse("2026-11-03T12:00:00Z")

    @Test
    fun aNearTargetIsTheAlarm() {
        val target = now.plusSeconds(60)
        assertEquals(target, WidgetClock.nextAlarm(now, target))
    }

    @Test
    fun aFarTargetIsApproachedInHalves() {
        assertEquals(now.plusSeconds(900), WidgetClock.nextAlarm(now, now.plusSeconds(1800)))
    }

    /**
     * Inexact alarms usually land within three quarters of their wait (the system
     * can hold them longer; the app catches up on open): within that window each
     * step stays short of the target and the last lands within a minute of it.
     */
    @Test
    fun withinTheUsualWindowStepsNeverOvershootAndEndWithinAMinute() {
        val target = now.plusSeconds(3 * 60 * 60)
        var time = now
        var steps = 0
        while (time < target) {
            val alarm = WidgetClock.nextAlarm(time, target)
            val latest = alarm.plusMillis((java.time.Duration.between(time, alarm).toMillis() * 0.75).toLong())
            if (alarm == target) {
                assertTrue(latest <= target.plusSeconds(60))
                break
            }
            assertTrue(latest < target)
            time = latest
            steps++
        }
        assertTrue("took $steps steps", steps < 40)
    }
}
