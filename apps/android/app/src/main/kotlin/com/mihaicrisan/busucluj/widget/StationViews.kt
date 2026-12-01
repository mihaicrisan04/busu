package com.mihaicrisan.busucluj.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.laterTimes
import com.mihaicrisan.busucluj.station.stationRowDescription
import com.mihaicrisan.busucluj.station.stationTime
import java.time.Instant

/**
 * Station name and when it was last updated, over the station's lines: two
 * stacked on a 2×2 ([StationStack]), three or four side by side, or a row per
 * line once the widget is tall enough ([StationRows]).
 */
@Composable
fun StationView(station: String?, rows: List<StationTimes.Row>, updatedAt: Instant?, tap: Action) {
    val context = LocalContext.current
    val canvas = WidgetCanvas(context, LocalSize.current.inset())
    val description = if (station == null) {
        canvas.drawMessage(context.getString(R.string.widget_choose_station), context.getString(R.string.widget_tap_to_choose))
    } else {
        val updated = updatedAt?.let { context.getString(R.string.station_updated_at, StationTimes.clockTime(it)) }
        canvas.drawStation(context, station, updated, rows, widget = LocalSize.current)
    }
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
}

/** Two lines stacked on a narrow widget, a row per line once it's tall enough and the rows fit its width, else columns. */
private fun WidgetCanvas.drawStation(context: Context, station: String, updated: String?, rows: List<StationTimes.Row>, widget: DpSize): String {
    if (boardFamily(widget) == BoardFamily.SMALL) return drawStack(context, station, updated, rows.take(StationStack.ROWS))
    val slots = StationRows.slots(widget.height.value, room = height - rowsHeaderHeight(), rowHeight = rowHeight())
    if (slots != null) {
        val shown = rows.take(slots)
        rowType(context, shown, slots)?.let { return drawRows(context, station, updated, shown, slots, it) }
    }
    return drawColumns(context, station, updated, rows)
}

/**
 * How many rows the tall layout gets. A 4×2 keeps three lines side by side;
 * from 4×3 up each line gets a row with its destination and the two buses
 * after. Launchers size cells differently, so this goes by the height the
 * widget is given rather than its cell count.
 */
object StationRows {
    /** As many as iOS's large widget shows. */
    const val MAX = 7

    /** What a 4×2 shows side by side. */
    const val COLUMNS = 3

    /** What a wide 4×2 shows side by side, when four fit at least iOS's sizes. */
    const val WIDE_COLUMNS = 4

    /** Between the tallest 4×2 and the shortest 4×3 launchers hand out (224 and 343dp on a Pixel). */
    const val TALL_FROM = 280f

    /**
     * Rows of [rowHeight] dp that fit [room] dp, at most [MAX]; null below
     * [TALL_FROM] dp of [widgetHeight], or when large text leaves room for
     * fewer rows than the columns show.
     */
    fun slots(widgetHeight: Float, room: Float, rowHeight: Float): Int? {
        if (widgetHeight < TALL_FROM) return null
        return (room / rowHeight).toInt().takeIf { it >= COLUMNS }?.coerceAtMost(MAX)
    }
}

private val StationName = WidgetType(15f, heavy = true)
private val StationCaption = WidgetType(11f)
private val StationLine = WidgetType(28f, heavy = true)
private val StationMinutes = WidgetType(15f)
private const val LIVE_MARK = 10f
private const val MARK_GAP = 3f
private const val LINE_GAP = 2f

/** The name and when it was updated grow at half the numbers' rate, so the numbers stay the loudest. */
private const val HEADER_RATE = 0.5f

/** The widest countdown, time and line a column makes room for, so the type holds still as buses come and go. */
private const val WIDEST_MINUTES = 88
private const val WIDEST_TIME = "00:00"
private const val WIDEST_LINE = "88B"

/** The columns' type: the name and caption at [header], the numbers and countdowns at [numbers]; iOS's medium widget at 1. */
private class ColumnType(header: Float, numbers: Float = header) {
    val name = StationName.scaled(header, HEADER_RATE)
    val caption = StationCaption.scaled(header, HEADER_RATE)
    val line = StationLine.scaled(numbers)
    val minutes = StationMinutes.scaled(numbers)
    val liveMark = LIVE_MARK * numbers
    val columnGap = DS.Space.m.value * numbers

    /** The least room between the name and the columns, as on iOS. */
    val gap = line.size / 3
}

private class ColumnLayout(val type: ColumnType, val columns: Int)

private fun WidgetCanvas.columnWidth(columns: Int, type: ColumnType) = (width - type.columnGap * (columns - 1)) / columns

/**
 * The biggest type whose numbers and countdowns fit three columns, with the
 * name and [updated] above, whatever the station shows right now: every station
 * widget of a size looks the same. A widget wide enough for four columns at
 * iOS's sizes keeps that header and fits its numbers to four. Null when not
 * even the smallest fits.
 */
private fun WidgetCanvas.columnLayout(context: Context, updated: String?, rows: List<StationTimes.Row>): ColumnLayout? {
    val widest = widestTimes(context)
    fun fits(type: ColumnType, columns: Int): Boolean {
        val shown = rows.take(columns)
        val columnWidth = columnWidth(columns, type)
        return headerHeight(type.name, type.caption, updated) + type.gap + columnsHeight(type) <= height &&
            (shown.map { it.line } + WIDEST_LINE).all { textWidth(it, type.line) <= columnWidth } &&
            (shown.map { context.resources.stationTime(it.time) } + widest)
                .all { textWidth(it, type.minutes) + MARK_GAP + type.liveMark <= columnWidth }
    }
    val header = WidgetScale.fit { fits(ColumnType(it), StationRows.COLUMNS) } ?: return null
    val wide = WidgetScale.fit { fits(ColumnType(header, it), StationRows.WIDE_COLUMNS) }
    return if (wide != null && wide >= 1f) {
        ColumnLayout(ColumnType(header, wide), StationRows.WIDE_COLUMNS)
    } else {
        ColumnLayout(ColumnType(header), StationRows.COLUMNS)
    }
}

/** The widest countdown and estimate, so the type holds still as buses come and go. */
private fun widestTimes(context: Context) = listOf(
    context.getString(R.string.widget_minutes, WIDEST_MINUTES),
    context.getString(R.string.station_approximate_time, WIDEST_TIME),
)

private fun WidgetCanvas.headerHeight(name: WidgetType, caption: WidgetType, updated: String?) =
    lineHeight(name) + if (updated == null) 0f else lineHeight(caption)

/** The name over [updated], unless the name alone runs past [top], where the buses start. */
private fun WidgetCanvas.drawHeader(station: String, updated: String?, top: Float, name: WidgetType, caption: WidgetType) {
    if (lineHeight(name) > top) return
    val nameHeight = text(station, 0f, 0f, width, name, WidgetColors.primary, centered = false)
    updated?.let { text(it, 0f, nameHeight, width, caption, WidgetColors.secondary, centered = false) }
}

private fun WidgetCanvas.columnsHeight(type: ColumnType) = lineHeight(type.line) + LINE_GAP + lineHeight(type.minutes)

private fun WidgetCanvas.drawColumns(context: Context, station: String, updated: String?, lines: List<StationTimes.Row>): String {
    // a short widget at a large font size drops when it was updated, then the name, before they run into the buses
    val withUpdated = columnLayout(context, updated, lines)
    val layout = withUpdated ?: columnLayout(context, null, lines) ?: ColumnLayout(ColumnType(WidgetScale.MIN), StationRows.COLUMNS)
    val type = layout.type
    val rows = lines.take(layout.columns)
    val bottom = height - columnsHeight(type)
    drawHeader(station, updated.takeIf { withUpdated != null }, bottom, type.name, type.caption)
    val spoken = listOfNotNull(station, updated)
    if (rows.isEmpty()) {
        text("—", 0f, height - lineHeight(type.line), width, type.line, WidgetColors.tertiary, centered = false)
        return spoken.joinToString(". ")
    }
    val columnWidth = columnWidth(rows.size, type)
    rows.forEachIndexed { index, row ->
        val x = index * (columnWidth + type.columnGap)
        val y = bottom + text(row.line, x, bottom, columnWidth, type.line, WidgetColors.line(row.routeType, row.line), centered = false) + LINE_GAP
        val label = context.resources.stationTime(row.time)
        val color = if (row.time is StationTimes.Time.Scheduled) WidgetColors.secondary else WidgetColors.primary
        if (row.time is StationTimes.Time.Minutes) {
            val textWidth = minOf(textWidth(label, type.minutes), columnWidth - type.liveMark - MARK_GAP)
            text(label, x, y, textWidth + 1f, type.minutes, color, centered = false)
            val markTop = y + (lineHeight(type.minutes) - type.liveMark) / 2
            liveMark(x + textWidth + MARK_GAP, markTop, type.liveMark, WidgetColors.line(row.routeType, row.line))
        } else {
            text(label, x, y, columnWidth, type.minutes, color, centered = false)
        }
    }
    return (spoken + rows.map { context.resources.stationRowDescription(it) }).joinToString(". ")
}

/** The tall layout's type at [scale]: the station sheet's row in iOS's large widget sizes at 1. */
private class RowType(private val scale: Float = 1f) {
    val name = StationName.scaled(scale, HEADER_RATE)
    val caption = StationCaption.scaled(scale, HEADER_RATE)
    val number = WidgetType(22f, heavy = true).scaled(scale)
    val headsign = WidgetType(15f).scaled(scale)
    fun next(scheduled: Boolean) = WidgetType(20f, heavy = !scheduled).scaled(scale)
    val unit = WidgetType(13f).scaled(scale)
    val later = WidgetType(12f).scaled(scale)
}

private const val HEADER_GAP = 4f
private const val ROW_PADDING = 4f
/** The number column at its narrowest, as on iOS; wider when a line needs it. */
private const val NUMBER_WIDTH = 46f
private const val ROW_GAP = 10f
private const val UNIT_GAP = 2f

/** The least of a row's width its destination keeps when the type grows. */
private const val HEADSIGN_SHARE = 1 / 3f

/** A line with only its timetable fades, as in the station sheet. */
private const val SCHEDULED_ALPHA = 0.5f

/** Secondary grey at this strength reads as the boards' hairline grey. */
private const val DIVIDER_ALPHA = 0.4f

private fun WidgetCanvas.rowsHeaderHeight(type: RowType = RowType()) = lineHeight(type.name) + HEADER_GAP

/** The least a row takes: its next bus over the two after, with a little air. */
private fun WidgetCanvas.rowHeight(type: RowType = RowType()) = lineHeight(type.next(scheduled = false)) + lineHeight(type.later) + 2 * ROW_PADDING

/** One column wide enough for the longest number ("M26"), so destinations line up. */
private fun WidgetCanvas.numberWidth(rows: List<StationTimes.Row>, type: RowType) =
    maxOf(NUMBER_WIDTH, rows.maxOf { textWidth(it.line, type.number) + 1f })

/**
 * The biggest type that grows into the [slots] rows the base sizes fit, so the
 * leftover height goes to the text rather than the gaps, with each destination
 * keeping room to read beside the widest times a row can show. Null when the
 * widget is too narrow for that at any size.
 */
private fun WidgetCanvas.rowType(context: Context, rows: List<StationTimes.Row>, slots: Int): RowType? {
    if (rows.isEmpty()) return RowType()
    val unit = context.getString(R.string.sheet_minutes_unit_short)
    val scheduled = context.getString(R.string.station_approximate_time, WIDEST_TIME)
    val later = context.resources.laterTimes(List(2) { StationTimes.Later(Instant.EPOCH, approximate = true) })
    return WidgetScale.fit { scale ->
        val type = RowType(scale)
        val minutes = textWidth("$WIDEST_MINUTES", type.next(scheduled = false)) + 1f + UNIT_GAP + textWidth(unit, type.unit) + 1f
        val times = maxOf(minutes, textWidth(scheduled, type.next(scheduled = true)) + 1f, textWidth(later, type.later) + 1f)
        rowsHeaderHeight(type) + slots * rowHeight(type) <= height &&
            numberWidth(rows, type) + times + 2 * ROW_GAP <= width * (1 - HEADSIGN_SHARE)
    }?.let(::RowType)
}

/**
 * The name with when it was updated on one line, then [slots] rows of equal
 * height, empty ones kept so rows don't stretch when lines run out. Twin of iOS
 * `StationRowsBoard`.
 */
private fun WidgetCanvas.drawRows(context: Context, station: String, updated: String?, rows: List<StationTimes.Row>, slots: Int, type: RowType): String {
    val updatedWidth = updated?.let { textWidth(it, type.caption) + 1f } ?: 0f
    val nameWidth = width - updatedWidth - if (updated == null) 0f else HEADER_GAP
    text(station, 0f, 0f, nameWidth, type.name, WidgetColors.primary, centered = false)
    updated?.let {
        text(it, width - updatedWidth, baseline(type.name) - baseline(type.caption), updatedWidth, type.caption, WidgetColors.secondary, centered = false)
    }
    val top = rowsHeaderHeight(type)
    val spoken = listOfNotNull(station, updated)
    if (rows.isEmpty()) {
        text("—", 0f, top, width, type.number, WidgetColors.tertiary, centered = false)
        return spoken.joinToString(". ")
    }
    val slotHeight = (height - top) / slots
    val numberWidth = numberWidth(rows, type)
    rows.forEachIndexed { index, row ->
        val y = top + index * slotHeight
        drawRow(context, row, type, y, slotHeight, numberWidth)
        // in the grey the rows already use, so the dividers cost no bitmap of their own
        if (index < rows.size - 1) divider(0f, y + slotHeight, width, 0f, WidgetColors.secondary, DIVIDER_ALPHA)
    }
    // a line's two directions are two rows here, told apart by where they go
    val described = rows.map { row -> listOfNotNull(context.resources.stationRowDescription(row), row.headsign).joinToString(", ") }
    return (spoken + described).joinToString(". ")
}

private val StationTimes.Row.scheduled: Boolean get() = time is StationTimes.Time.Scheduled

/** The minutes a row counts down, null when it says "now" or shows a time. */
private val StationTimes.Row.countdown: Int? get() = (time as? StationTimes.Time.Minutes)?.minutes?.takeIf { it > 0 }

private fun WidgetCanvas.nextWidth(context: Context, row: StationTimes.Row, type: RowType): Float {
    val next = type.next(row.scheduled)
    val minutes = row.countdown ?: return textWidth(context.resources.stationTime(row.time), next) + 1f
    return textWidth("$minutes", next) + 1f + UNIT_GAP + textWidth(context.getString(R.string.sheet_minutes_unit_short), type.unit) + 1f
}

private fun WidgetCanvas.laterWidth(context: Context, row: StationTimes.Row, type: RowType): Float {
    val later = context.resources.laterTimes(row.later)
    return if (later.isEmpty()) 0f else textWidth(later, type.later) + 1f
}

/** Number, destination, then the next bus big over the two after it, right-aligned, centred in a [slotHeight] slot. */
private fun WidgetCanvas.drawRow(context: Context, row: StationTimes.Row, type: RowType, top: Float, slotHeight: Float, numberWidth: Float) {
    val res = context.resources
    val color = WidgetColors.line(row.routeType, row.line)
    val alpha = if (row.scheduled) SCHEDULED_ALPHA else 1f
    val next = type.next(row.scheduled)
    val timesHeight = lineHeight(next) + lineHeight(type.later)
    val timesTop = top + (slotHeight - timesHeight) / 2

    val nextWidth = nextWidth(context, row, type)
    val minutes = row.countdown
    if (minutes != null) {
        val unit = res.getString(R.string.sheet_minutes_unit_short)
        val unitWidth = textWidth(unit, type.unit) + 1f
        val minutesWidth = textWidth("$minutes", next) + 1f
        val unitTop = timesTop + baseline(next) - baseline(type.unit)
        text(unit, width - unitWidth, unitTop, unitWidth, type.unit, color, centered = false, alpha = alpha)
        text("$minutes", width - unitWidth - UNIT_GAP - minutesWidth, timesTop, minutesWidth, next, color, centered = false, alpha = alpha)
    } else {
        text(res.stationTime(row.time), width - nextWidth, timesTop, nextWidth, next, color, centered = false, alpha = alpha)
    }
    val laterWidth = laterWidth(context, row, type)
    if (laterWidth > 0f) {
        text(res.laterTimes(row.later), width - laterWidth, timesTop + lineHeight(next), laterWidth, type.later, WidgetColors.secondary, centered = false)
    }

    text(row.line, 0f, top + (slotHeight - lineHeight(type.number)) / 2, numberWidth, type.number, color, centered = false, alpha = alpha)
    val headsignX = numberWidth + ROW_GAP
    val headsignWidth = width - headsignX - maxOf(nextWidth, laterWidth) - ROW_GAP
    row.headsign?.let {
        text(it, headsignX, top + (slotHeight - lineHeight(type.headsign)) / 2, headsignWidth, type.headsign, WidgetColors.primary, centered = false)
    }
}

/** The 2×2 ([BoardFamily.SMALL]): two lines stacked, as iOS's small widget. */
object StationStack {
    const val ROWS = 2
}

/** The stack's type at [scale]: iOS's small widget at 1. */
private class StackType(scale: Float = 1f) {
    val name = StationName.scaled(scale, HEADER_RATE)
    val caption = StationCaption.scaled(scale, HEADER_RATE)
    val line = WidgetType(24f, heavy = true).scaled(scale)
    val minutes = StationMinutes.scaled(scale)
    val liveMark = LIVE_MARK * scale
}

/** The least room between the name and the rows, and between a line and its time. */
private const val STACK_GAP = 8f
private const val STACK_ROW_GAP = 4f

private fun WidgetCanvas.stackRowsHeight(type: StackType) =
    StationStack.ROWS * lineHeight(type.line) + (StationStack.ROWS - 1) * STACK_ROW_GAP

/**
 * Whether [type] fits the name and [updated] over two rows, each the widest
 * line beside the widest time with its live mark, whatever the station shows
 * right now: every 2×2 looks the same.
 */
private fun WidgetCanvas.stackFits(context: Context, type: StackType, updated: String?, rows: List<StationTimes.Row>): Boolean {
    val lineWidth = (rows.map { it.line } + WIDEST_LINE).maxOf { textWidth(it, type.line) }
    val times = rows.map { context.resources.stationTime(it.time) } + widestTimes(context)
    val timeWidth = times.maxOf { textWidth(it, type.minutes) } + MARK_GAP + type.liveMark
    return headerHeight(type.name, type.caption, updated) + STACK_GAP + stackRowsHeight(type) <= height && lineWidth + STACK_GAP + timeWidth <= width
}

/**
 * The name and when it was updated at the top, two lines pinned to the
 * bottom: the number on the left, its next bus on the right. A large font size
 * drops when it was updated, then the name, before they run into the buses.
 * Twin of iOS `StationStackBoard`.
 */
private fun WidgetCanvas.drawStack(context: Context, station: String, updated: String?, rows: List<StationTimes.Row>): String {
    val withUpdated = updated?.let { WidgetScale.fit { stackFits(context, StackType(it), updated, rows) } }
    val scale = withUpdated ?: WidgetScale.fit { stackFits(context, StackType(it), null, rows) } ?: WidgetScale.MIN
    val type = StackType(scale)
    val rowsTop = height - stackRowsHeight(type)
    drawHeader(station, updated.takeIf { withUpdated != null }, rowsTop, type.name, type.caption)
    val spoken = listOfNotNull(station, updated)
    if (rows.isEmpty()) {
        text("—", 0f, height - lineHeight(type.line), width, type.line, WidgetColors.tertiary, centered = false)
        return spoken.joinToString(". ")
    }
    rows.forEachIndexed { index, row ->
        val y = rowsTop + index * (lineHeight(type.line) + STACK_ROW_GAP)
        val color = WidgetColors.line(row.routeType, row.line)
        val label = context.resources.stationTime(row.time)
        val labelWidth = textWidth(label, type.minutes) + 1f
        val timeTop = y + baseline(type.line) - baseline(type.minutes)
        val timeColor = if (row.time is StationTimes.Time.Scheduled) WidgetColors.secondary else WidgetColors.primary
        text(label, width - labelWidth, timeTop, labelWidth, type.minutes, timeColor, centered = false)
        // the mark leads the time, as on iOS, so the times line up on the right
        var timeWidth = labelWidth
        if (row.time is StationTimes.Time.Minutes) {
            timeWidth += MARK_GAP + type.liveMark
            liveMark(width - timeWidth, timeTop + (lineHeight(type.minutes) - type.liveMark) / 2, type.liveMark, color)
        }
        text(row.line, 0f, y, width - timeWidth - STACK_GAP, type.line, color, centered = false)
    }
    return (spoken + rows.map { context.resources.stationRowDescription(it) }).joinToString(". ")
}
