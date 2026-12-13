package com.mihaicrisan.busucluj.widget

import org.junit.Assert.assertEquals
import org.junit.Test

/** iOS runs the same idea (`WidgetCensusTests.swift`). */
class WidgetCensusTest {
    @Test
    fun countsEveryWidgetAndListsEachKindOnce() {
        val census = WidgetCensus(listOf(BusuWidget.STATION, BusuWidget.TWO_LINES, BusuWidget.STATION), liveActivityActive = true)
        assertEquals(
            mapOf(
                "widgets_installed" to 3,
                "widget_kinds" to listOf("station", "two_lines"),
                "live_activity_active" to true,
            ),
            census.properties,
        )
    }

    @Test
    fun noWidgetsIsZeroNotMissing() {
        assertEquals(
            mapOf("widgets_installed" to 0, "widget_kinds" to emptyList<String>(), "live_activity_active" to false),
            WidgetCensus(emptyList(), liveActivityActive = false).properties,
        )
    }
}
