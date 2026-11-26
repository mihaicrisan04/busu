package com.mihaicrisan.busucluj.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.plus.PlusSlide
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusLink

/**
 * A widget once the Busu+ gift is over for someone who didn't buy it: what they
 * set up as one bold line in the corner ([label]), a big grey sad lock, one grey
 * line, no times. A tap anywhere opens the paywall on [slide].
 */
@Composable
fun LockedWidget(label: String?, slide: PlusSlide) {
    val context = LocalContext.current
    val canvas = WidgetCanvas(context, LocalSize.current.inset())
    val description = canvas.drawLocked(context, label, LockedStyle.of(LocalSize.current))
    val tap = actionStartActivity(PlusLink(PaywallTrigger.WIDGET, slide).intent(context))
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
}

/**
 * The sizes on the Paper page `Busu+ locked`: the lock grows with the widget,
 * the line wraps on a small one. A 4×2 runs up to about 224dp tall, so only
 * from [StationRows.TALL_FROM] does it count as large.
 */
private class LockedStyle(val label: WidgetType, val lock: Float, val message: WidgetType, val gap: Float) {
    companion object {
        fun of(size: DpSize) = when {
            size.width < 200.dp -> LockedStyle(WidgetType(16f, heavy = true), lock = 52f, WidgetType(12f), gap = 8f)
            size.height.value < StationRows.TALL_FROM -> LockedStyle(WidgetType(17f, heavy = true), lock = 60f, WidgetType(14f), gap = 10f)
            else -> LockedStyle(WidgetType(17f, heavy = true), lock = 116f, WidgetType(15f), gap = 12f)
        }
    }
}

private fun WidgetCanvas.drawLocked(context: Context, label: String?, style: LockedStyle): String {
    val message = context.getString(R.string.widget_locked)
    val top = label?.let { text(it, 0f, 0f, width, style.label, WidgetColors.primary, centered = false) } ?: 0f
    val messageHeight = measure(message, width, style.message, lines = 2)
    val lock = style.lock.coerceAtMost(height - top - style.gap - messageHeight).coerceAtLeast(0f)
    val block = lock + style.gap + messageHeight
    val y = (top + (height - top - block) / 2).coerceAtLeast(top)
    sadLock((width - lock) / 2, y, lock, WidgetColors.tertiary)
    text(message, 0f, y + lock + style.gap, width, style.message, WidgetColors.secondary, lines = 2)
    return listOfNotNull(label, message, context.getString(R.string.plus_opens)).joinToString(". ")
}
