package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.mihaicrisan.busucluj.live.LiveWatches

/**
 * The Busu widgets on the home screens and whether the live notification is
 * running, as the analytics super properties every event carries (BUSU-186).
 * iOS: `WidgetCensus.swift`, where the notification is a Live Activity.
 */
data class WidgetCensus(val widgets: List<BusuWidget>, val liveActivityActive: Boolean) {
    val properties: Map<String, Any>
        get() = mapOf(
            "widgets_installed" to widgets.size,
            "widget_kinds" to widgets.map { it.name.lowercase() }.distinct().sorted(),
            "live_activity_active" to liveActivityActive,
        )

    companion object {
        fun current(context: Context): WidgetCensus {
            val manager = AppWidgetManager.getInstance(context)
            val placed = BusuWidget.entries.flatMap { kind ->
                val ids = manager.getAppWidgetIds(ComponentName(context, kind.receiver.java))
                List(ids.size) { kind }
            }
            return WidgetCensus(placed, liveActivityActive = LiveWatches.current.value != null)
        }
    }
}
