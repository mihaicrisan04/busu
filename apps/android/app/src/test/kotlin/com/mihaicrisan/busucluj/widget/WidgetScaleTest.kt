package com.mihaicrisan.busucluj.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetScaleTest {
    @Test
    fun roomToSpareStopsAtTheCap() {
        assertEquals(WidgetScale.MAX, WidgetScale.fit { true })
    }

    @Test
    fun aTallerCellGrowsTheTypeToFillIt() {
        // a column 40dp tall at 1, on a launcher that gives 56
        assertEquals(1.4f, WidgetScale.fit { 40f * it <= 56f }!!, 0.01f)
    }

    @Test
    fun aCrampedWidgetShrinksTheTypeDownToTheFloor() {
        // 40dp at 1 in 32dp, as a 110dp widget at a large font size gets
        assertEquals(0.8f, WidgetScale.fit { 40f * it <= 32f }!!, 0.01f)
        assertEquals(WidgetScale.MIN, WidgetScale.fit { 40f * it <= 30f }!!, 0.01f)
    }

    @Test
    fun nothingFitsLeavesTheFallbackToTheCaller() {
        assertNull(WidgetScale.fit { 40f * it <= 29f })
    }

    @Test
    fun scaledTypeGrowsCaptionsAtTheirRate() {
        assertEquals(WidgetType(30f, heavy = true), WidgetType(15f, heavy = true).scaled(2f))
        assertEquals(WidgetType(16.5f), WidgetType(11f).scaled(2f, rate = 0.5f))
    }
}
