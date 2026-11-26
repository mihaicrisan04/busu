package com.mihaicrisan.busucluj.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationRowsTest {
    private val row = 50f

    @Test
    fun aFourByTwoKeepsItsThreeColumns() {
        // a Pixel's 4×2, and a taller launcher's with room for four rows
        assertNull(StationRows.slots(widgetHeight = 224f, room = 172f, rowHeight = row))
        assertNull(StationRows.slots(widgetHeight = 270f, room = 218f, rowHeight = row))
    }

    @Test
    fun aFourByThreeShowsAsManyRowsAsFit() {
        assertEquals(5, StationRows.slots(widgetHeight = 343f, room = 291f, rowHeight = row))
    }

    @Test
    fun aTallWidgetStopsAtSevenRows() {
        assertEquals(7, StationRows.slots(widgetHeight = 462f, room = 410f, rowHeight = row))
        assertEquals(7, StationRows.slots(widgetHeight = 700f, room = 648f, rowHeight = row))
    }

    @Test
    fun largeTextShowsFewerRows() {
        assertEquals(3, StationRows.slots(widgetHeight = 343f, room = 291f, rowHeight = 90f))
    }

    @Test
    fun largeTextWithRoomForFewerRowsThanTheColumnsKeepsTheColumns() {
        assertNull(StationRows.slots(widgetHeight = 300f, room = 240f, rowHeight = 90f))
    }
}
