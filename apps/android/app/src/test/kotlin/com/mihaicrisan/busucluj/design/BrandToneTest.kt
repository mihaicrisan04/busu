package com.mihaicrisan.busucluj.design

import com.mihaicrisan.busucluj.notifications.FridayTrigger
import java.time.Instant
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class BrandToneTest {
    private fun cluj(text: String): Instant = LocalDateTime.parse(text).atZone(FridayTrigger.zone).toInstant()

    @Test
    fun `green all of friday in cluj time`() {
        assertEquals(BrandTone.PURPLE, BrandTone.on(cluj("2026-11-05T23:59"))) // thursday
        assertEquals(BrandTone.GREEN, BrandTone.on(cluj("2026-11-06T00:00"))) // friday
        assertEquals(BrandTone.GREEN, BrandTone.on(cluj("2026-11-06T23:59")))
        assertEquals(BrandTone.PURPLE, BrandTone.on(cluj("2026-11-07T00:00"))) // saturday
    }

    @Test
    fun `green follows cluj, not utc`() {
        // 22:30 UTC thursday is 00:30 friday in Cluj (EET)
        assertEquals(BrandTone.GREEN, BrandTone.on(Instant.parse("2026-11-05T22:30:00Z")))
    }

    @Test
    fun `next day starts at cluj midnight`() {
        assertEquals(cluj("2026-11-06T00:00"), FridayTrigger.nextDayStart(cluj("2026-11-05T23:59")))
        assertEquals(cluj("2026-11-07T00:00"), FridayTrigger.nextDayStart(cluj("2026-11-06T00:00")))
    }
}
