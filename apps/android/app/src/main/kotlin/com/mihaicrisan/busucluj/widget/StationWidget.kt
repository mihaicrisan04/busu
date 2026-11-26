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
import com.mihaicrisan.busucluj.data.convex.ConvexHttp
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * One station: the next bus of up to three lines, counting down. Fetches the
 * station's arrivals when the last fetch is five minutes old (ETAs drift) and
 * counts them down between fetches. Twin of iOS `StationWidget`.
 */
class StationWidget : BusuGlanceWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val store = WidgetConfigStore(context)
        suspend fun read(): Pair<FavoriteStation?, List<StationCountdown.Row>> {
            val station = store.station(appWidgetId)
            if (station != null && isFetchDue(store.snapshot(appWidgetId), Instant.now()) && context.isInteractive) {
                refresh(store, appWidgetId, station)
            }
            return station to StationCountdown.rows(store.snapshot(appWidgetId)?.arrivals.orEmpty(), Instant.now())
        }
        val first = read()
        provideContent {
            val (station, rows) = rememberWidgetData(first) { read() }
            StationView(station?.name, rows, widgetTap(context, appWidgetId, setup = station == null, station))
        }
    }

    /** A sample station: the gallery has no arrivals to show. */
    @Composable
    override fun Preview(timetable: WidgetTimetable?) {
        StationView(StationSample.NAME, StationSample.rows, widgetTap(LocalContext.current, AppWidgetManager.INVALID_APPWIDGET_ID, setup = false))
    }

    /** The next moment a placed station widget's minutes change or its arrivals are due again. */
    override suspend fun nextChange(context: Context, now: Instant): Instant? {
        val manager = GlanceAppWidgetManager(context)
        val store = WidgetConfigStore(context)
        return manager.getGlanceIds(javaClass)
            .map { manager.getAppWidgetId(it) }
            .filter { store.station(it) != null }
            .map { appWidgetId ->
                val snapshot = store.snapshot(appWidgetId) ?: return@map now.plus(RETRY)
                val checkedAt = Instant.ofEpochMilli(snapshot.checkedAtMillis)
                val tick = StationCountdown.entryDates(snapshot.arrivals, checkedAt).firstOrNull { it.isAfter(now) }
                val fetch = maxOf(checkedAt.plus(RELOAD), now.plus(RETRY))
                if (tick != null && tick.isBefore(fetch)) tick else fetch
            }
            .minOrNull()
    }

    private suspend fun refresh(store: WidgetConfigStore, appWidgetId: Int, station: FavoriteStation) {
        val previous = store.snapshot(appWidgetId)?.arrivals.orEmpty()
        val arrivals = try {
            fetch(station.stopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Telemetry.report(e, "widget.station")
            null
        }
        store.setSnapshot(appWidgetId, StationSnapshot(arrivals ?: previous, System.currentTimeMillis()))
    }

    /**
     * The backend fetches live vehicles only while some client is active, and
     * while idle it still serves positions up to five minutes old: a heartbeat
     * wakes it, and one sync tick later the list is fresh.
     */
    private suspend fun fetch(stopId: Int): List<StationCountdown.Arrival> {
        ConvexHttp.heartbeat()
        delay(SYNC_TICK.toMillis())
        val arrivals = ConvexHttp.stopArrivals(stopId)
        val fetchedAt = System.currentTimeMillis()
        return arrivals.map { StationCountdown.Arrival(it.routeShortName, it.routeType, fetchedAt + it.etaMinutes * 60_000L) }
    }

    private companion object {
        /** ETAs drift, so arrivals are fetched again after this long. */
        val RELOAD: Duration = Duration.ofMinutes(5)

        /** The soonest a due fetch is tried again, so a phone that can't fetch never spins. */
        val RETRY: Duration = Duration.ofMinutes(1)

        /** One backend sync tick (20s) after a heartbeat. */
        val SYNC_TICK: Duration = Duration.ofSeconds(21)

        fun isFetchDue(snapshot: StationSnapshot?, now: Instant) =
            snapshot == null || Instant.ofEpochMilli(snapshot.checkedAtMillis).plus(RELOAD) <= now

        /** A phone with its screen off has nobody looking: the countdown waits for the next look. */
        val Context.isInteractive: Boolean get() = getSystemService(PowerManager::class.java).isInteractive
    }
}

/** What the widget picker and the Settings gallery show for a station. */
object StationSample {
    const val NAME = "Unirii"

    val rows = listOf(
        StationCountdown.Row("25", routeType = 3, minutes = 2),
        StationCountdown.Row("35", routeType = 3, minutes = 6),
        StationCountdown.Row("101", routeType = 0, minutes = 9),
    )
}

/** Station name over up to three lines, each line number in its mode purple over its minutes. */
@Composable
fun StationView(station: String?, rows: List<StationCountdown.Row>, tap: Action) {
    val context = LocalContext.current
    val canvas = WidgetCanvas(context, LocalSize.current.inset())
    val description = if (station == null) {
        canvas.drawMessage(context.getString(R.string.widget_choose_station), context.getString(R.string.widget_tap_to_choose))
    } else {
        canvas.drawStation(context, station, rows)
    }
    WidgetSurface(GlanceModifier.clickable(tap)) { canvas.Content(description) }
}

private val StationName = WidgetType(15f, heavy = true)
private val StationLine = WidgetType(28f, heavy = true)
private val StationMinutes = WidgetType(15f)

private fun WidgetCanvas.drawStation(context: Context, station: String, rows: List<StationCountdown.Row>): String {
    text(station, 0f, 0f, width, StationName, WidgetColors.primary, centered = false)
    val bottom = height - lineHeight(StationMinutes) - 2f - lineHeight(StationLine)
    if (rows.isEmpty()) {
        text("—", 0f, height - lineHeight(StationLine), width, StationLine, WidgetColors.tertiary, centered = false)
        return station
    }
    val gap = DS.Space.m.value
    val columnWidth = (width - gap * (rows.size - 1)) / rows.size
    val minutes = rows.map { row ->
        if (row.minutes > 0) context.getString(R.string.widget_minutes, row.minutes) else context.getString(R.string.sheet_now)
    }
    rows.forEachIndexed { index, row ->
        val x = index * (columnWidth + gap)
        val y = bottom + text(row.line, x, bottom, columnWidth, StationLine, WidgetColors.line(row.routeType, row.line), centered = false) + 2f
        text(minutes[index], x, y, columnWidth, StationMinutes, WidgetColors.primary, centered = false)
    }
    return station + ". " + rows.indices.joinToString(", ") { "${rows[it].line} ${minutes[it]}" }
}
