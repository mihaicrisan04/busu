package com.mihaicrisan.busucluj.map

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class PositionAgeTest {
    private val fix = Instant.parse("2026-12-07T15:30:07.000Z")

    @Test
    fun `counts seconds then minutes`() {
        assertEquals("0s", PositionAge.text(0))
        assertEquals("59s", PositionAge.text(59))
        assertEquals("1m", PositionAge.text(60))
        assertEquals("4m", PositionAge.text(299))
    }

    @Test
    fun `a fix from the future is new`() {
        assertEquals(0, PositionAge.seconds(fix, fix.minusSeconds(30)))
        assertEquals(8, PositionAge.seconds(fix, fix.plusMillis(8900)))
    }
}
