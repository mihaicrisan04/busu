package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.provideContent
import com.mihaicrisan.busucluj.plus.PlusSlide
import java.time.Duration
import java.time.Instant

/**
 * One timetable widget kind, drawn from the saved timetables: the picked lines,
 * or the newest favorites until you pick. Each kind is its own class because
 * Glance finds placed widgets by class.
 */
abstract class BoardWidget(private val kind: BoardKind) : BusuGlanceWidget() {
    override val boardKind: BoardKind get() = kind

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = WidgetConfigStore(context)
        suspend fun read() = Board(context.widgetTimetables.load(), store.slots(appWidgetId, kind), Instant.now(), context.isWidgetLocked())
        val first = read()
        provideContent {
            val board = rememberWidgetData(first) { justOpened -> if (!justOpened) value = read() }
            if (board.locked) {
                LockedWidget(board.timetable?.let { kind.sources(it, board.picked) }.orEmpty().setupLabel(), PlusSlide.WIDGETS)
            } else {
                BoardCard(kind, appWidgetId) { rows -> kind.content(board.timetable, board.picked, board.time, rows) }
            }
        }
    }

    /** Your newest favorites (or line [WidgetTimetable.DEFAULT_LINE]) when they fill every slot, else the sample lines. */
    @Composable
    override fun Preview(timetable: WidgetTimetable?) {
        val sources = timetable?.let { kind.sources(it, List(kind.slots) { null }) }
        BoardCard(kind, AppWidgetManager.INVALID_APPWIDGET_ID) { rows ->
            val now = Instant.now()
            if (sources?.size == kind.slots) BoardContent.Lines(sources.map { it.lineAt(now, rows) }) else kind.sample(now, rows)
        }
    }

    /** The next moment any placed widget of this kind changes, within [HORIZON]. */
    override suspend fun nextChange(context: Context, now: Instant): Instant? {
        val manager = GlanceAppWidgetManager(context)
        val ids = manager.getGlanceIds(javaClass)
        if (ids.isEmpty()) return null
        val timetable = context.widgetTimetables.load() ?: return null
        val store = WidgetConfigStore(context)
        val end = now.plus(HORIZON)
        return ids.flatMap { kind.sources(timetable, store.slots(manager.getAppWidgetId(it), kind)) }
            .flatMap { it.terminals }
            .distinct()
            .mapNotNull { DepartureBoard.changes(it, now, end).firstOrNull() }
            .minOrNull() ?: end
    }

    private data class Board(val timetable: WidgetTimetable?, val picked: List<String?>, val time: Instant, val locked: Boolean)

    private companion object {
        val HORIZON: Duration = Duration.ofHours(6)
    }
}

class TerminalWidget : BoardWidget(BoardKind.TERMINAL)

class LineWidget : BoardWidget(BoardKind.LINE)

class TwoLinesWidget : BoardWidget(BoardKind.TWO_LINES)

class FourLinesWidget : BoardWidget(BoardKind.FOUR_LINES)

/**
 * A board at the size the launcher gave it. Taps open the app, or the line
 * picker when there's no line to show.
 */
@Composable
fun BoardCard(kind: BoardKind, appWidgetId: Int, content: (rows: Int) -> BoardContent) {
    val context = LocalContext.current
    val size = LocalSize.current
    val family = boardFamily(size).coerceIn(kind.families.first(), kind.families.last())
    val canvas = WidgetCanvas(context, size.inset())
    val board = content(canvas.boardRows(family, content(1)))
    val description = canvas.drawBoard(context, board, family)
    val tap = widgetTap(context, appWidgetId, setup = board == BoardContent.ChooseLine)
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
}

/** The kind drawn with sample lines, for the widget picker and an empty Settings gallery. */
fun BoardKind.sample(time: Instant, rows: Int) = BoardContent.Lines(BoardSource.samples(shape).map { it.lineAt(time, rows) })

/** The family a launcher size falls in. */
fun boardFamily(size: DpSize): BoardFamily = when {
    size.width < 200.dp -> BoardFamily.SMALL
    size.height < 220.dp -> BoardFamily.MEDIUM
    else -> BoardFamily.LARGE
}
