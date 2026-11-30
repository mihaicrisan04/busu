package com.mihaicrisan.busucluj.widget

import android.content.Context
import com.mihaicrisan.busucluj.R

/**
 * Board type, the iOS sizes in Nunito at [scale] 1: the line number is the
 * heaviest thing on the board, the terminal a small grey caption, the times a
 * fixed-width column.
 */
private class BoardType(private val scale: Float = 1f) {
    private val number = WidgetType(19f, heavy = true).scaled(scale)
    private val compactNumber = WidgetType(17f, heavy = true).scaled(scale)

    fun number(compact: Boolean) = if (compact) compactNumber else number

    fun time(compact: Boolean, heavy: Boolean = false) = WidgetType(if (compact) 13f else 14f, heavy).scaled(scale)

    /** Grows at half the rate, so long names keep to their lines. */
    val terminal = WidgetType(10.5f).scaled(scale, rate = 0.5f)
}

private val MessageTitle = WidgetType(15f, heavy = true)
private val MessageDetail = WidgetType(11f)

private const val COLUMN_GAP = 10f
private const val TERMINAL_GAP = 8f
private const val NUMBER_GAP = 2f
private const val ROW_GAP = 1f

/** The widest a departure gets, so the type holds still as the times change. */
private const val WIDEST_TIME = "00:00"

/**
 * Draws a board for any family: one line alone, two side by side, or four in a
 * two by two grid, its type grown to fill the room. Twin of iOS `BoardView`;
 * the widget and the Settings gallery both draw it. Returns what TalkBack reads.
 */
fun WidgetCanvas.drawBoard(context: Context, content: BoardContent, family: BoardFamily): String = when (content) {
    is BoardContent.Lines -> {
        drawLines(content.lines, family)
        content.lines.joinToString(". ") { it.description }
    }

    BoardContent.OpenApp -> drawMessage(context.getString(R.string.widget_open_app), context.getString(R.string.widget_open_app_detail))
    BoardContent.ChooseLine -> drawMessage(context.getString(R.string.widget_choose_line), context.getString(R.string.widget_tap_to_choose))
}

/**
 * How [lines] sit on the board: side by side when there are two or more, in two
 * rows past two, terminal names on up to [terminalLines] lines.
 */
private class BoardLayout(lines: List<BoardLine>, family: BoardFamily, canvas: WidgetCanvas, val terminalLines: Int = 2) {
    private val width = canvas.width
    val grid = lines.size > 2
    val compact = grid || (lines.size == 2 && family != BoardFamily.LARGE)

    /** Terminal names keep their lines when columns line up across lines. */
    val reservesLines = lines.size >= 2
    val stackWidth = stackWidth(if (reservesLines) 2 else 1)
    val stackRoom = if (grid) (canvas.height - 2 * COLUMN_GAP) / 2 else canvas.height
    val terminalGap = if (reservesLines) 6f else 2 * COLUMN_GAP

    /** Each stack's width with [count] side by side: a grid's third line has its row to itself, as on iOS. */
    fun stackWidth(count: Int) = (width - 2 * COLUMN_GAP * (count - 1)) / count

    fun columnWidth(line: BoardLine, stackWidth: Float = this.stackWidth) =
        (stackWidth - terminalGap * (line.columns.size - 1)) / line.columns.size
}

/** The biggest type every line's number, terminals and times fit their stack at; null when not even the smallest does. */
private fun WidgetCanvas.boardType(lines: List<BoardLine>, layout: BoardLayout): BoardType? = WidgetScale.fit { scale ->
    val type = BoardType(scale)
    lines.all { line ->
        stackHeight(line, layout, type) <= layout.stackRoom &&
            textWidth(line.shortName, type.number(layout.compact)) <= layout.stackWidth &&
            textWidth(WIDEST_TIME, type.time(layout.compact, heavy = true)) <= layout.columnWidth(line)
    }
}?.let(::BoardType)

private fun WidgetCanvas.drawLines(lines: List<BoardLine>, family: BoardFamily) {
    val roomy = BoardLayout(lines, family, this)
    val tight = BoardLayout(lines, family, this, terminalLines = 1)
    // a small widget at a large font size gives up the terminal names' second line before it cuts off a time
    val (layout, type) = boardType(lines, roomy)?.let { roomy to it }
        ?: (tight to (boardType(lines, tight) ?: BoardType(WidgetScale.MIN)))
    when {
        layout.grid -> {
            drawRow(lines.take(2), top = 0f, height = layout.stackRoom, layout, type)
            divider(0f, layout.stackRoom + COLUMN_GAP, width, 0f)
            drawRow(lines.drop(2), top = layout.stackRoom + 2 * COLUMN_GAP, height = layout.stackRoom, layout, type)
        }

        lines.size == 2 -> drawRow(lines, top = 0f, height = height, layout, type)
        else -> {
            val line = lines.first()
            val stack = stackHeight(line, layout, type)
            drawStack(line, 0f, ((height - stack) / 2).coerceAtLeast(0f), layout.stackWidth, layout, type)
        }
    }
}

private fun WidgetCanvas.drawRow(lines: List<BoardLine>, top: Float, height: Float, layout: BoardLayout, type: BoardType) {
    val stackWidth = layout.stackWidth(lines.size)
    val tallest = lines.maxOf { stackHeight(it, layout, type) }
    val y = top + ((height - tallest) / 2).coerceAtLeast(0f)
    lines.forEachIndexed { index, line ->
        val x = index * (stackWidth + 2 * COLUMN_GAP)
        if (index > 0) divider(x - COLUMN_GAP, y, 0f, tallest)
        drawStack(line, x, y, stackWidth, layout, type)
    }
}

/** The Stack layout from [top], [width] wide: number, then each terminal's column side by side. */
private fun WidgetCanvas.drawStack(line: BoardLine, x: Float, top: Float, width: Float, layout: BoardLayout, type: BoardType) {
    val columnWidth = layout.columnWidth(line, width)
    val terminals = terminalBlock(line, layout, type)
    val y = top + text(line.shortName, x, top, width, type.number(layout.compact), WidgetColors.primary) + NUMBER_GAP
    line.columns.forEachIndexed { index, column ->
        val cx = x + index * (columnWidth + layout.terminalGap)
        if (index > 0 && !layout.reservesLines) divider(cx - COLUMN_GAP, y, 0f, columnsHeight(line, layout, type))
        text(column.terminal, cx, y, columnWidth, type.terminal, WidgetColors.secondary, lines = layout.terminalLines)
        drawTimes(column.board, cx, y + terminals + TERMINAL_GAP, columnWidth, type.time(layout.compact), type.time(layout.compact, heavy = true))
    }
}

/** The terminal names and times under the number. */
private fun WidgetCanvas.columnsHeight(line: BoardLine, layout: BoardLayout, type: BoardType): Float {
    val rows = line.columns.maxOf { it.board.rowCount }
    return terminalBlock(line, layout, type) + TERMINAL_GAP + rows * lineHeight(type.time(layout.compact)) + (rows - 1) * ROW_GAP
}

private fun WidgetCanvas.stackHeight(line: BoardLine, layout: BoardLayout, type: BoardType): Float =
    lineHeight(type.number(layout.compact)) + NUMBER_GAP + columnsHeight(line, layout, type)

/** The bus that just left in light grey, the next one [heavy], the rest grey. */
private fun WidgetCanvas.drawTimes(board: DepartureBoard, x: Float, top: Float, width: Float, time: WidgetType, heavy: WidgetType) {
    var y = top
    fun row(text: String, color: DayNight, style: WidgetType = time) {
        y += text(text, x, y, width, style, color) + ROW_GAP
    }
    if (board.departed == null && board.upcoming.isEmpty()) row("—", WidgetColors.tertiary)
    board.departed?.let { row(it.text, WidgetColors.tertiary) }
    board.upcoming.forEachIndexed { index, departure ->
        if (index == 0) row(departure.text, WidgetColors.primary, heavy) else row(departure.text, WidgetColors.secondary)
    }
}

/** A title over a detail, centred: what a widget shows in place of its content. */
internal fun WidgetCanvas.drawMessage(title: String, detail: String): String {
    val titleHeight = measure(title, width, MessageTitle, lines = 2)
    val detailHeight = measure(detail, width, MessageDetail, lines = 3)
    val y = ((height - titleHeight - 4f - detailHeight) / 2).coerceAtLeast(0f)
    text(title, 0f, y, width, MessageTitle, WidgetColors.primary, lines = 2)
    text(detail, 0f, y + titleHeight + 4f, width, MessageDetail, WidgetColors.secondary, lines = 3)
    return "$title. $detail"
}

/** The terminal names' height: all their lines when columns line up across lines, else the longest name. */
private fun WidgetCanvas.terminalBlock(line: BoardLine, layout: BoardLayout, type: BoardType): Float =
    if (layout.reservesLines) {
        layout.terminalLines * lineHeight(type.terminal)
    } else {
        line.columns.maxOf { measure(it.terminal, layout.columnWidth(line), type.terminal, lines = layout.terminalLines) }
    }

private val DepartureBoard.rowCount: Int get() = maxOf(1, upcoming.size + if (departed == null) 0 else 1)

private val BoardLine.description: String
    get() = "$shortName, " + columns.joinToString("; ") { column ->
        column.terminal + ": " + column.board.upcoming.joinToString(", ") { it.text }
    }

/**
 * Rows a column fits on this canvas at the base type, capped at what the family
 * shows on iOS: launchers size a 4×4 cell anywhere from about 250 to 400dp
 * tall, and a cut-off row reads worse than one fewer. What's left over grows
 * the type ([drawBoard]). [sample] is the board at one row, for the terminal
 * names' height.
 */
fun WidgetCanvas.boardRows(family: BoardFamily, sample: BoardContent): Int {
    val lines = (sample as? BoardContent.Lines)?.lines ?: return 1
    val layout = BoardLayout(lines, family, this)
    val type = BoardType()
    val header = lineHeight(type.number(layout.compact)) + NUMBER_GAP + lines.maxOf { terminalBlock(it, layout, type) } + TERMINAL_GAP
    val fits = ((layout.stackRoom - header + ROW_GAP) / (lineHeight(type.time(layout.compact)) + ROW_GAP)).toInt()
    return fits.coerceIn(1, family.rows(lines.size))
}
