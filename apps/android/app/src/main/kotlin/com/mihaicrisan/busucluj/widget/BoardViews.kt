package com.mihaicrisan.busucluj.widget

import android.content.Context
import com.mihaicrisan.busucluj.R

/**
 * Board type, the iOS sizes in Nunito: the line number is the heaviest thing on
 * the board, the terminal a small grey caption, the times a fixed-width column.
 */
private object BoardType {
    fun number(compact: Boolean) = WidgetType(if (compact) 17f else 19f, heavy = true)

    fun time(compact: Boolean, heavy: Boolean = false) = WidgetType(if (compact) 13f else 14f, heavy)

    val terminal = WidgetType(10.5f)
    val messageTitle = WidgetType(15f, heavy = true)
    val messageDetail = WidgetType(11f)
}

private const val COLUMN_GAP = 10f
private const val TERMINAL_GAP = 8f
private const val NUMBER_GAP = 2f
private const val ROW_GAP = 1f

/**
 * Draws a board for any family: one line alone, two side by side, or four in a
 * two by two grid. Twin of iOS `BoardView`; the widget and the Settings gallery
 * both draw it. Returns what TalkBack reads.
 */
fun WidgetCanvas.drawBoard(context: Context, content: BoardContent, family: BoardFamily): String = when (content) {
    is BoardContent.Lines -> {
        drawLines(content.lines, family)
        content.lines.joinToString(". ") { it.description }
    }

    BoardContent.OpenApp -> drawMessage(context.getString(R.string.widget_open_app), context.getString(R.string.widget_open_app_detail))
    BoardContent.ChooseLine -> drawMessage(context.getString(R.string.widget_choose_line), context.getString(R.string.widget_tap_to_choose))
}

private fun WidgetCanvas.drawLines(lines: List<BoardLine>, family: BoardFamily) {
    when {
        lines.size > 2 -> {
            val half = (height - 2 * COLUMN_GAP) / 2
            drawRow(lines.take(2), top = 0f, height = half, compact = true)
            divider(0f, half + COLUMN_GAP, width, 0f)
            drawRow(lines.drop(2), top = half + 2 * COLUMN_GAP, height = half, compact = true)
        }

        lines.size == 2 -> drawRow(lines, top = 0f, height = height, compact = family != BoardFamily.LARGE)
        else -> {
            val line = lines.first()
            val stack = stackHeight(line, width, compact = false, reservesTwoLines = false)
            drawStack(line, 0f, ((height - stack) / 2).coerceAtLeast(0f), width, compact = false, reservesTwoLines = false)
        }
    }
}

private fun WidgetCanvas.drawRow(lines: List<BoardLine>, top: Float, height: Float, compact: Boolean) {
    val gap = 2 * COLUMN_GAP
    val columnWidth = (width - gap * (lines.size - 1)) / lines.size
    val tallest = lines.maxOf { stackHeight(it, columnWidth, compact, reservesTwoLines = true) }
    val y = top + ((height - tallest) / 2).coerceAtLeast(0f)
    lines.forEachIndexed { index, line ->
        val x = index * (columnWidth + gap)
        if (index > 0) divider(x - COLUMN_GAP, y, 0f, tallest)
        drawStack(line, x, y, columnWidth, compact, reservesTwoLines = true)
    }
}

/** The Stack layout from [top]: number, then each terminal's column side by side. */
private fun WidgetCanvas.drawStack(line: BoardLine, x: Float, top: Float, width: Float, compact: Boolean, reservesTwoLines: Boolean) {
    val gap = terminalGap(reservesTwoLines)
    val columnWidth = (width - gap * (line.columns.size - 1)) / line.columns.size
    val terminals = terminalBlock(line, columnWidth, reservesTwoLines)
    val y = top + text(line.shortName, x, top, width, BoardType.number(compact), WidgetColors.primary) + NUMBER_GAP
    line.columns.forEachIndexed { index, column ->
        val cx = x + index * (columnWidth + gap)
        if (index > 0 && !reservesTwoLines) divider(cx - COLUMN_GAP, y, 0f, columnsHeight(line, columnWidth, compact, reservesTwoLines))
        text(column.terminal, cx, y, columnWidth, BoardType.terminal, WidgetColors.secondary, lines = 2)
        drawTimes(column.board, cx, y + terminals + TERMINAL_GAP, columnWidth, compact)
    }
}

private fun terminalGap(reservesTwoLines: Boolean) = if (reservesTwoLines) 6f else 2 * COLUMN_GAP

/** The terminal names and times under the number. */
private fun WidgetCanvas.columnsHeight(line: BoardLine, columnWidth: Float, compact: Boolean, reservesTwoLines: Boolean): Float {
    val rows = line.columns.maxOf { it.board.rowCount }
    return terminalBlock(line, columnWidth, reservesTwoLines) + TERMINAL_GAP +
        rows * lineHeight(BoardType.time(compact)) + (rows - 1) * ROW_GAP
}

private fun WidgetCanvas.stackHeight(line: BoardLine, width: Float, compact: Boolean, reservesTwoLines: Boolean): Float {
    val gap = terminalGap(reservesTwoLines)
    val columnWidth = (width - gap * (line.columns.size - 1)) / line.columns.size
    return lineHeight(BoardType.number(compact)) + NUMBER_GAP + columnsHeight(line, columnWidth, compact, reservesTwoLines)
}

/** The bus that just left in light grey, the next one heavy, the rest grey. */
private fun WidgetCanvas.drawTimes(board: DepartureBoard, x: Float, top: Float, width: Float, compact: Boolean) {
    var y = top
    fun row(text: String, color: DayNight, heavy: Boolean = false) {
        y += text(text, x, y, width, BoardType.time(compact, heavy), color) + ROW_GAP
    }
    if (board.departed == null && board.upcoming.isEmpty()) row("—", WidgetColors.tertiary)
    board.departed?.let { row(it.text, WidgetColors.tertiary) }
    board.upcoming.forEachIndexed { index, departure ->
        if (index == 0) row(departure.text, WidgetColors.primary, heavy = true) else row(departure.text, WidgetColors.secondary)
    }
}

/** A title over a detail, centred: what a widget shows in place of its content. */
internal fun WidgetCanvas.drawMessage(title: String, detail: String): String {
    val titleHeight = measure(title, width, BoardType.messageTitle, lines = 2)
    val detailHeight = measure(detail, width, BoardType.messageDetail, lines = 3)
    val y = ((height - titleHeight - 4f - detailHeight) / 2).coerceAtLeast(0f)
    text(title, 0f, y, width, BoardType.messageTitle, WidgetColors.primary, lines = 2)
    text(detail, 0f, y + titleHeight + 4f, width, BoardType.messageDetail, WidgetColors.secondary, lines = 3)
    return "$title. $detail"
}

/** The terminal names' height: two lines when columns line up across lines, else the longest name. */
private fun WidgetCanvas.terminalBlock(line: BoardLine, columnWidth: Float, reservesTwoLines: Boolean): Float =
    if (reservesTwoLines) {
        2 * lineHeight(BoardType.terminal)
    } else {
        line.columns.maxOf { measure(it.terminal, columnWidth, BoardType.terminal, lines = 2) }
    }

private val DepartureBoard.rowCount: Int get() = maxOf(1, upcoming.size + if (departed == null) 0 else 1)

private val BoardLine.description: String
    get() = "$shortName, " + columns.joinToString("; ") { column ->
        column.terminal + ": " + column.board.upcoming.joinToString(", ") { it.text }
    }

/**
 * Rows a column fits on this canvas, capped at what the family shows on iOS:
 * launchers size a 4×4 cell anywhere from about 250 to 400dp tall, and a cut-off
 * row reads worse than one fewer. [sample] is the board at one row, for the
 * terminal names' height.
 */
fun WidgetCanvas.boardRows(family: BoardFamily, sample: BoardContent): Int {
    val lines = (sample as? BoardContent.Lines)?.lines ?: return 1
    val grid = lines.size > 2
    val compact = grid || (lines.size == 2 && family != BoardFamily.LARGE)
    val room = if (grid) (height - 2 * COLUMN_GAP) / 2 else height
    val stackWidth = if (lines.size >= 2) (width - 2 * COLUMN_GAP) / 2 else width
    val reserves = lines.size >= 2
    val gap = terminalGap(reserves)
    val terminals = lines.maxOf { line ->
        terminalBlock(line, (stackWidth - gap * (line.columns.size - 1)) / line.columns.size, reserves)
    }
    val header = lineHeight(BoardType.number(compact)) + NUMBER_GAP + terminals + TERMINAL_GAP
    val fits = ((room - header + ROW_GAP) / (lineHeight(BoardType.time(compact)) + ROW_GAP)).toInt()
    return fits.coerceIn(1, family.rows(lines.size))
}
