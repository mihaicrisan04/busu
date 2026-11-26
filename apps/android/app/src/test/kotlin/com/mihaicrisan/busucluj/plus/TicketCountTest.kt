package com.mihaicrisan.busucluj.plus

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as iOS `TicketCountTests`. */
class TicketCountTest {
    private fun count(perMonth: String, ticket: String = "3.5") = TicketCount.of(BigDecimal(perMonth), BigDecimal(ticket))!!

    @Test
    fun `the yearly plan is about one and a quarter tickets`() {
        val tickets = count("4.17")
        assertEquals(1, tickets.whole)
        assertEquals(0.191, tickets.share, 0.001)
        assertEquals("1¼", tickets.glyphs)
        assertFalse(tickets.isAboutOne)
        assertEquals(2, tickets.shares.size)
    }

    @Test
    fun `the ticket price is Cluj's`() {
        assertEquals(count("4.17"), TicketCount.of(BigDecimal("4.17")))
    }

    @Test
    fun `an exact ticket draws no partial one`() {
        val tickets = count("3.5")
        assertEquals(listOf(1.0), tickets.shares)
        assertEquals("1", tickets.glyphs)
        assertTrue(tickets.isAboutOne)
    }

    @Test
    fun `a sliver rounds to the nearest whole ticket`() {
        assertEquals(listOf(1.0), count("3.6").shares)
        assertEquals(listOf(1.0, 1.0), count("6.9").shares)
        assertEquals("2", count("6.9").glyphs)
    }

    @Test
    fun `less than a ticket is just the fraction`() {
        val tickets = count("2.6")
        assertEquals(1, tickets.shares.size)
        assertEquals("¾", tickets.glyphs)
        assertTrue(tickets.isAboutOne)
    }

    @Test
    fun `labels round to friendly fractions`() {
        assertEquals("1½", count("5.25").glyphs)
        assertEquals("1⅓", count("4.67").glyphs)
        assertEquals("1⅔", count("5.83").glyphs)
    }

    @Test
    fun `no price, no tickets`() {
        assertNull(TicketCount.of(BigDecimal.ZERO))
        assertNull(TicketCount.of(BigDecimal("4"), BigDecimal.ZERO))
    }
}
