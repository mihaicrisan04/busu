package com.mihaicrisan.busucluj.widget

import com.mihaicrisan.busucluj.data.model.ServiceDay
import com.mihaicrisan.busucluj.data.model.toDepartures
import java.time.Instant

/** The widget sizes iOS has: small (2×2), medium (4×2) and large (4×4). */
enum class BoardFamily {
    SMALL,
    MEDIUM,
    LARGE,
    ;

    /** Rows a column has room for, the departed row included, before the widget's height caps it. */
    fun rows(lines: Int): Int = if (this == LARGE && lines <= 2) 12 else 4
}

/** What a board widget (or its preview in Settings) shows at one moment. */
sealed interface BoardContent {
    data class Lines(val lines: List<BoardLine>) : BoardContent

    /** No saved timetable yet: the app hasn't run since the widget was added. */
    data object OpenApp : BoardContent

    /** Nothing picked and no line to fall back on. */
    data object ChooseLine : BoardContent
}

data class BoardLine(val shortName: String, val columns: List<BoardColumn>)

data class BoardColumn(val terminal: String, val board: DepartureBoard)

/** One line on a board, with the terminals it shows. */
data class BoardSource(val line: String, val terminals: List<WidgetTimetable.Terminal>) {
    fun lineAt(time: Instant, rows: Int) = BoardLine(
        shortName = line,
        columns = terminals.map { BoardColumn(TerminalName.display(it.name), DepartureBoard.at(it, time, rows)) },
    )

    companion object {
        /** A whole line: both terminals. */
        fun of(line: WidgetTimetable.Line) = BoardSource(line.shortName, line.terminals)

        /**
         * Lines 25, 35, 24B and 9 every six minutes, for the gallery and previews.
         * [shape] is the number of terminals per line.
         */
        fun samples(shape: List<Int>): List<BoardSource> {
            val lines = listOf(
                "25" to listOf("Clăbucet", "Snagov Nord"),
                "35" to listOf("Zorilor", "P-ța Gării Noi"),
                "24B" to listOf("Unirii", "VIVO!"),
                "9" to listOf("Bucium", "P-ța Gării Sud"),
            )
            val times = (5 * 60 until 23 * 60 step 6).map { "%02d:%02d".format(it / 60, it % 60) }.toDepartures()
            val days = ServiceDay.entries.associateWith { times }
            return lines.zip(shape) { (line, terminals), count ->
                BoardSource(line, terminals.take(count).map { WidgetTimetable.Terminal(it, days) })
            }
        }
    }
}

/** What a locked board says it was set up for: "25 · Clăbucet · Snagov Nord" for one line, "25 · 35" for several. */
fun List<BoardSource>.setupLabel(): String? = when (size) {
    0 -> null
    1 -> (listOf(single().line) + single().terminals.map { TerminalName.display(it.name) }).joinToString(SEPARATOR)
    else -> joinToString(SEPARATOR) { it.line }
}

private const val SEPARATOR = " · "

/** A line together with the terminal it leaves from ("35 · Zorilor"), saved as "35#0" like the iOS picker. */
data class LineTerminal(val line: String, val index: Int) {
    val id: String get() = "$line#$index"

    companion object {
        fun parse(id: String?): LineTerminal? {
            val parts = id?.split("#")?.takeIf { it.size == 2 } ?: return null
            return parts[1].toIntOrNull()?.let { LineTerminal(parts[0], it) }
        }
    }
}

/** The four timetable widgets: how many lines each holds, terminals per line, and the sizes it comes in. */
enum class BoardKind(val shape: List<Int>, val families: List<BoardFamily>) {
    /** One line from one terminal. */
    TERMINAL(listOf(1), listOf(BoardFamily.SMALL)),

    /** One line from both terminals. */
    LINE(listOf(2), listOf(BoardFamily.MEDIUM, BoardFamily.LARGE)),
    TWO_LINES(listOf(2, 2), listOf(BoardFamily.MEDIUM, BoardFamily.LARGE)),
    FOUR_LINES(listOf(2, 2, 2, 2), listOf(BoardFamily.LARGE)),
    ;

    val slots: Int get() = shape.size

    /** The lines and terminals a configuration shows. Unset slots fall back to the newest favorites. */
    fun sources(timetable: WidgetTimetable, picked: List<String?>): List<BoardSource> = when (this) {
        TERMINAL -> {
            val pick = LineTerminal.parse(picked.firstOrNull())
            val line = pick?.line ?: timetable.favorites.firstOrNull() ?: WidgetTimetable.DEFAULT_LINE
            listOfNotNull(
                timetable.line(line)?.terminals?.getOrNull(pick?.index ?: 0)?.let { BoardSource(line, listOf(it)) },
            )
        }

        else -> timetable.lines(picked).map(BoardSource::of)
    }

    fun content(timetable: WidgetTimetable?, picked: List<String?>, time: Instant, rows: Int): BoardContent {
        timetable ?: return BoardContent.OpenApp
        val sources = sources(timetable, picked)
        if (sources.isEmpty()) return BoardContent.ChooseLine
        return BoardContent.Lines(sources.map { it.lineAt(time, rows) })
    }
}
