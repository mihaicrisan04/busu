package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.station.StationFeed
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.stationRowDescription
import com.mihaicrisan.busucluj.station.stationTime
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * One station: the soonest three lines, each its live bus while the data is
 * fresh and its next scheduled pass otherwise ([StationTimes]). While the
 * screen is on it fetches every minute; with the screen off it fetches
 * nothing, and the first redraw after waking catches up. The timetable
 * underneath is saved once a day, so the rows hold up offline. Twin of iOS
 * `StationWidget`.
 */
class StationWidget : BusuGlanceWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = WidgetConfigStore(context)
        fun read() = store.station(appWidgetId) to store.snapshot(appWidgetId)
        val first = read()
        provideContent {
            var data by remember { mutableStateOf(first) }
            val revision by BusuWidgets.revision.collectAsState()
            // drawn from what's saved first, then again once a due fetch lands
            LaunchedEffect(revision) {
                data = read()
                val station = data.first ?: return@LaunchedEffect
                if (isFetchDue(data.second, Instant.now()) && context.isInteractive) {
                    refresh(store, appWidgetId, station)
                    data = read()
                    WidgetClock.rearm(context)
                }
            }
            val (station, snapshot) = data
            StationView(
                station = station?.name,
                rows = StationTimes.rows(snapshot?.live.orEmpty(), snapshot?.timetable?.lines.orEmpty(), Instant.now()),
                updatedAt = snapshot?.fetchedAtMillis?.let(Instant::ofEpochMilli),
                tap = widgetTap(context, appWidgetId, setup = station == null, station),
            )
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
                    ?: attempt("widget.station.timetable") { StationFeed.timetable(station.stopId, now) }
                    ?: previous.timetable
            }
            val live = attempt("widget.station") {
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

    private suspend fun <T> attempt(context: String, block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.report(e, context)
            null
        }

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

    fun rows(now: Instant) = listOf(
        StationTimes.Row("25", routeType = 3, StationTimes.Time.Minutes(2, now.plusSeconds(120))),
        StationTimes.Row("35", routeType = 3, StationTimes.Time.Minutes(6, now.plusSeconds(360))),
        StationTimes.Row("101", routeType = 0, StationTimes.Time.Scheduled(now.plusSeconds(840))),
    )
}

/**
 * Station name and when it was last updated, over up to three lines: each line
 * number in its mode purple over its time, live minutes followed by the live mark.
 */
@Composable
fun StationView(station: String?, rows: List<StationTimes.Row>, updatedAt: Instant?, tap: Action) {
    val context = LocalContext.current
    val canvas = WidgetCanvas(context, LocalSize.current.inset())
    val description = if (station == null) {
        canvas.drawMessage(context.getString(R.string.widget_choose_station), context.getString(R.string.widget_tap_to_choose))
    } else {
        canvas.drawStation(context, station, rows, updatedAt)
    }
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
}

private val StationName = WidgetType(15f, heavy = true)
private val StationCaption = WidgetType(11f)
private val StationLine = WidgetType(28f, heavy = true)
private val StationMinutes = WidgetType(15f)
private const val LIVE_MARK = 10f

private fun WidgetCanvas.drawStation(context: Context, station: String, rows: List<StationTimes.Row>, updatedAt: Instant?): String {
    val nameHeight = text(station, 0f, 0f, width, StationName, WidgetColors.primary, centered = false)
    val updated = updatedAt?.let { context.getString(R.string.station_updated_at, StationTimes.clockTime(it)) }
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
        val label = context.stationTime(row.time)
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
    return (spoken + rows.map { context.stationRowDescription(it) }).joinToString(". ")
}
