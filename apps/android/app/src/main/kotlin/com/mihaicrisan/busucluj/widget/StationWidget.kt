package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.provideContent
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.plus.PlusSlide
import com.mihaicrisan.busucluj.station.StationFeed
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * One station: two lines stacked on a 2×2 ([StationStack]), three side by side,
 * or up to seven rows once it's resized tall ([StationRows]), starred lines first ([StationTimes.rows]), each its live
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

    /** The app's sample station: the gallery has no arrivals to show. */
    @Composable
    override fun Preview(timetable: WidgetTimetable?) {
        val sample = WidgetSamples.unirii(Instant.now())
        StationView(sample.name, sample.rows, sample.updatedAt, widgetTap(LocalContext.current, AppWidgetManager.INVALID_APPWIDGET_ID, setup = false))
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
