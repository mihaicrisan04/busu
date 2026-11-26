package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.provideContent
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.plus.PlusSlide
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.station.StationFeed
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.laterTimes
import com.mihaicrisan.busucluj.station.stationRowDescription
import com.mihaicrisan.busucluj.station.stationTime
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * One station: three lines side by side, or up to seven rows once it's resized
 * tall ([StationRows]), starred lines first ([StationTimes.rows]), each its live
 * bus while the data is fresh and its next scheduled pass otherwise. While the
 * screen is on it fetches every minute; with the screen off it fetches
 * nothing, and the first redraw after waking catches up. The timetable
 * underneath is saved once a day, so the rows hold up offline. Twin of iOS
 * `StationWidget`.
 */
class StationWidget : BusuGlanceWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = WidgetConfigStore(context)
        suspend fun read() = Saved(
            store.station(appWidgetId),
            store.snapshot(appWidgetId),
            context.widgetTimetables.starredLines(),
            context.isWidgetLocked(),
        )
        val first = read()
        provideContent {
            // drawn from what's saved first, then again once a due fetch lands
            val (station, snapshot, starred, locked) = rememberWidgetData(first) {
                value = read()
                val station = value.station?.takeUnless { value.locked } ?: return@rememberWidgetData
                if (isFetchDue(value.snapshot, Instant.now()) && context.isInteractive) {
                    refresh(store, appWidgetId, station)
                    value = read()
                    WidgetClock.rearm(context)
                }
            }
            if (locked) {
                LockedWidget(station?.name, PlusSlide.STATION)
            } else {
                StationView(
                    station = station?.name,
                    rows = StationTimes.rows(
                        live = snapshot?.live.orEmpty(),
                        scheduled = snapshot?.timetable?.lines.orEmpty(),
                        now = Instant.now(),
                        limit = StationRows.MAX,
                        starred = starred,
                    ),
                    updatedAt = snapshot?.fetchedAtMillis?.let(Instant::ofEpochMilli),
                    tap = widgetTap(context, appWidgetId, setup = station == null, station),
                )
            }
        }
    }

    /** A sample station: the gallery has no arrivals to show. */
    @Composable
    override fun Preview(timetable: WidgetTimetable?) {
        val now = Instant.now()
        StationView(StationSample.NAME, StationSample.rows(now), now, widgetTap(LocalContext.current, AppWidgetManager.INVALID_APPWIDGET_ID, setup = false))
    }

    /** The next moment a placed station widget reads differently or is due to fetch. */
    override suspend fun nextChange(context: Context, now: Instant): Instant? {
        val manager = GlanceAppWidgetManager(context)
        val store = WidgetConfigStore(context)
        return manager.getGlanceIds(javaClass)
            .map { manager.getAppWidgetId(it) }
            .filter { store.station(it) != null }
            .map { appWidgetId ->
                val snapshot = store.snapshot(appWidgetId) ?: return@map now.plus(RETRY)
                val fetch = maxOf(Instant.ofEpochMilli(snapshot.checkedAtMillis).plus(RELOAD), now.plus(RETRY))
                val change = StationTimes.nextChange(snapshot.live, snapshot.timetable?.lines.orEmpty(), now)
                if (change != null && change.isBefore(fetch)) change else fetch
            }
            .minOrNull()
    }

    private suspend fun refresh(store: WidgetConfigStore, appWidgetId: Int, station: FavoriteStation) {
        val previous = store.snapshot(appWidgetId) ?: StationSnapshot()
        val now = Instant.now()
        // the timetable loads while an idle backend wakes up, so the fetch fits in Glance's session
        val (timetable, live) = coroutineScope {
            val timetable = async {
                previous.timetable.takeUnless { StationTimes.isTimetableDue(it, now) }
                    ?: Telemetry.attempt("widget.station.timetable") { StationFeed.timetable(station.stopId, now) }
                    ?: previous.timetable
            }
            val live = Telemetry.attempt("widget.station") {
                StationFeed.wake()
                StationFeed.arrivals(station.stopId)
            }
            timetable.await() to live
        }
        val checkedAt = System.currentTimeMillis()
        store.setSnapshot(
            appWidgetId,
            StationSnapshot(
                live = live ?: previous.live,
                fetchedAtMillis = if (live != null) checkedAt else previous.fetchedAtMillis,
                checkedAtMillis = checkedAt,
                timetable = timetable,
            ),
        )
    }

    /** What a placed widget draws from: its station, the last fetch, the lines you starred, and whether Busu+ locks it. */
    private data class Saved(val station: FavoriteStation?, val snapshot: StationSnapshot?, val starred: Set<String>, val locked: Boolean)

    private companion object {
        /** Live minutes go stale in two, so a looked-at widget fetches every minute. */
        val RELOAD: Duration = Duration.ofMinutes(1)

        /** The soonest a due fetch is tried again, so a phone that can't fetch never spins. */
        val RETRY: Duration = Duration.ofMinutes(1)

        fun isFetchDue(snapshot: StationSnapshot?, now: Instant) =
            snapshot == null || Instant.ofEpochMilli(snapshot.checkedAtMillis).plus(RELOAD) <= now

        /** A phone with its screen off has nobody looking: the fetch waits for the next look. */
        val Context.isInteractive: Boolean get() = getSystemService(PowerManager::class.java).isInteractive
    }
}

/** What the widget picker and the Settings gallery show for a station. */
object StationSample {
    const val NAME = "Unirii"

    fun rows(now: Instant): List<StationTimes.Row> {
        fun later(vararg minutes: Long) = minutes.map { StationTimes.Later(now.plusSeconds(it * 60), approximate = true) }
        return listOf(
            StationTimes.Row("25", routeType = 3, StationTimes.Time.Minutes(2, now.plusSeconds(120)), "Disp. Clăbucet", later(12, 22)),
            StationTimes.Row("35", routeType = 3, StationTimes.Time.Minutes(6, now.plusSeconds(360)), "Zorilor", later(21, 36)),
            StationTimes.Row("101", routeType = 0, StationTimes.Time.Scheduled(now.plusSeconds(840), exact = false), "Disp. Bucium", later(24, 34)),
        )
    }
}

/**
 * Station name and when it was last updated, over the station's lines: three
 * side by side, or a row per line once the widget is tall enough ([StationRows]).
 */
@Composable
fun StationView(station: String?, rows: List<StationTimes.Row>, updatedAt: Instant?, tap: Action) {
    val context = LocalContext.current
    val canvas = WidgetCanvas(context, LocalSize.current.inset())
    val description = if (station == null) {
        canvas.drawMessage(context.getString(R.string.widget_choose_station), context.getString(R.string.widget_tap_to_choose))
    } else {
        val updated = updatedAt?.let { context.getString(R.string.station_updated_at, StationTimes.clockTime(it)) }
        val slots = StationRows.slots(
            widgetHeight = LocalSize.current.height.value,
            room = canvas.height - canvas.rowsHeaderHeight(),
            rowHeight = canvas.rowHeight(),
        )
        if (slots == null) {
            canvas.drawColumns(context, station, updated, rows.take(StationRows.COLUMNS))
        } else {
            canvas.drawRows(context, station, updated, rows.take(slots), slots)
        }
    }
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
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

    /** What the 4×2 shows side by side. */
    const val COLUMNS = 3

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

private fun WidgetCanvas.drawColumns(context: Context, station: String, updated: String?, rows: List<StationTimes.Row>): String {
    val nameHeight = text(station, 0f, 0f, width, StationName, WidgetColors.primary, centered = false)
    updated?.let { text(it, 0f, nameHeight, width, StationCaption, WidgetColors.secondary, centered = false) }
    val bottom = height - lineHeight(StationMinutes) - 2f - lineHeight(StationLine)
    val spoken = listOfNotNull(station, updated)
    if (rows.isEmpty()) {
        text("—", 0f, height - lineHeight(StationLine), width, StationLine, WidgetColors.tertiary, centered = false)
        return spoken.joinToString(". ")
    }
    val gap = DS.Space.m.value
    val columnWidth = (width - gap * (rows.size - 1)) / rows.size
    rows.forEachIndexed { index, row ->
        val x = index * (columnWidth + gap)
        val y = bottom + text(row.line, x, bottom, columnWidth, StationLine, WidgetColors.line(row.routeType, row.line), centered = false) + 2f
        val label = context.resources.stationTime(row.time)
        val color = if (row.time is StationTimes.Time.Scheduled) WidgetColors.secondary else WidgetColors.primary
        if (row.time is StationTimes.Time.Minutes) {
            val textWidth = minOf(textWidth(label, StationMinutes), columnWidth - LIVE_MARK - 3f)
            text(label, x, y, textWidth + 1f, StationMinutes, color, centered = false)
            val markTop = y + (lineHeight(StationMinutes) - LIVE_MARK) / 2
            liveMark(x + textWidth + 3f, markTop, LIVE_MARK, WidgetColors.line(row.routeType, row.line))
        } else {
            text(label, x, y, columnWidth, StationMinutes, color, centered = false)
        }
    }
    return (spoken + rows.map { context.resources.stationRowDescription(it) }).joinToString(". ")
}

/** The tall layout's type, the station sheet's row in iOS's large widget sizes. */
private object RowType {
    val number = WidgetType(22f, heavy = true)
    val headsign = WidgetType(15f)
    fun next(scheduled: Boolean) = WidgetType(20f, heavy = !scheduled)
    val unit = WidgetType(13f)
    val later = WidgetType(12f)
}

private const val HEADER_GAP = 4f
private const val ROW_PADDING = 4f
/** The number column at its narrowest, as on iOS; wider when a line needs it. */
private const val NUMBER_WIDTH = 46f
private const val ROW_GAP = 10f

/** A line with only its timetable fades, as in the station sheet. */
private const val SCHEDULED_ALPHA = 0.5f

/** Secondary grey at this strength reads as the boards' hairline grey. */
private const val DIVIDER_ALPHA = 0.4f

private fun WidgetCanvas.rowsHeaderHeight() = lineHeight(StationName) + HEADER_GAP

/** The least a row takes: its next bus over the two after, with a little air. */
private fun WidgetCanvas.rowHeight() = lineHeight(RowType.next(scheduled = false)) + lineHeight(RowType.later) + 2 * ROW_PADDING

/**
 * The name with when it was updated on one line, then [slots] rows of equal
 * height, empty ones kept so rows don't stretch when lines run out. Twin of iOS
 * `StationRowsBoard`.
 */
private fun WidgetCanvas.drawRows(context: Context, station: String, updated: String?, rows: List<StationTimes.Row>, slots: Int): String {
    val updatedWidth = updated?.let { textWidth(it, StationCaption) + 1f } ?: 0f
    val nameWidth = width - updatedWidth - if (updated == null) 0f else HEADER_GAP
    text(station, 0f, 0f, nameWidth, StationName, WidgetColors.primary, centered = false)
    updated?.let {
        text(it, width - updatedWidth, baseline(StationName) - baseline(StationCaption), updatedWidth, StationCaption, WidgetColors.secondary, centered = false)
    }
    val top = rowsHeaderHeight()
    val spoken = listOfNotNull(station, updated)
    if (rows.isEmpty()) {
        text("—", 0f, top, width, RowType.number, WidgetColors.tertiary, centered = false)
        return spoken.joinToString(". ")
    }
    val slotHeight = (height - top) / slots
    // one column wide enough for the longest number ("M26"), so destinations line up
    val numberWidth = maxOf(NUMBER_WIDTH, rows.maxOf { textWidth(it.line, RowType.number) + 1f })
    rows.forEachIndexed { index, row ->
        val y = top + index * slotHeight
        drawRow(context, row, y, slotHeight, numberWidth)
        // in the grey the rows already use, so the dividers cost no bitmap of their own
        if (index < rows.size - 1) divider(0f, y + slotHeight, width, 0f, WidgetColors.secondary, DIVIDER_ALPHA)
    }
    // a line's two directions are two rows here, told apart by where they go
    val described = rows.map { row -> listOfNotNull(context.resources.stationRowDescription(row), row.headsign).joinToString(", ") }
    return (spoken + described).joinToString(". ")
}

/** Number, destination, then the next bus big over the two after it, right-aligned, centred in a [slotHeight] slot. */
private fun WidgetCanvas.drawRow(context: Context, row: StationTimes.Row, top: Float, slotHeight: Float, numberWidth: Float) {
    val res = context.resources
    val scheduled = row.time is StationTimes.Time.Scheduled
    val color = WidgetColors.line(row.routeType, row.line)
    val alpha = if (scheduled) SCHEDULED_ALPHA else 1f
    val next = RowType.next(scheduled)
    val timesHeight = lineHeight(next) + lineHeight(RowType.later)
    val timesTop = top + (slotHeight - timesHeight) / 2

    val minutes = (row.time as? StationTimes.Time.Minutes)?.minutes?.takeIf { it > 0 }
    val unit = res.getString(R.string.sheet_minutes_unit_short)
    val nextWidth = if (minutes != null) {
        val unitWidth = textWidth(unit, RowType.unit) + 1f
        val minutesWidth = textWidth("$minutes", next) + 1f
        val unitTop = timesTop + baseline(next) - baseline(RowType.unit)
        text(unit, width - unitWidth, unitTop, unitWidth, RowType.unit, color, centered = false, alpha = alpha)
        text("$minutes", width - unitWidth - 2f - minutesWidth, timesTop, minutesWidth, next, color, centered = false, alpha = alpha)
        minutesWidth + 2f + unitWidth
    } else {
        val label = res.stationTime(row.time)
        val labelWidth = textWidth(label, next) + 1f
        text(label, width - labelWidth, timesTop, labelWidth, next, color, centered = false, alpha = alpha)
        labelWidth
    }
    val later = res.laterTimes(row.later)
    val laterWidth = if (later.isEmpty()) 0f else textWidth(later, RowType.later) + 1f
    if (later.isNotEmpty()) {
        text(later, width - laterWidth, timesTop + lineHeight(next), laterWidth, RowType.later, WidgetColors.secondary, centered = false)
    }

    text(row.line, 0f, top + (slotHeight - lineHeight(RowType.number)) / 2, numberWidth, RowType.number, color, centered = false, alpha = alpha)
    val headsignX = numberWidth + ROW_GAP
    val headsignWidth = width - headsignX - maxOf(nextWidth, laterWidth) - ROW_GAP
    row.headsign?.let {
        text(it, headsignX, top + (slotHeight - lineHeight(RowType.headsign)) / 2, headsignWidth, RowType.headsign, WidgetColors.primary, centered = false)
    }
}
