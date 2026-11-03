package com.mihaicrisan.busucluj.live

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.StationFeed
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Keeps one [LiveWatch] on the lock screen for up to 30 minutes: subscribes to
 * the station's arrivals over the app's Convex socket, keeps the backend's live
 * sync awake, and redraws the ongoing notification whenever what it says
 * changes, at least every few seconds so old data reads as old. Started only by
 * the user; stopped from the notification, from the station sheet, when a
 * followed bus arrives, or when the 30 minutes are up. One watch at a time.
 */
class LiveWatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val watch = intent?.watch()
        if (watch == null) {
            finish()
            return START_NOT_STICKY
        }
        val startedAt = Instant.now()
        NotificationManagerCompat.from(this).cancel(LiveNotification.ENDED_ID)
        ServiceCompat.startForeground(
            this,
            LiveNotification.ID,
            LiveNotification.build(this, watch, initialContent(watch)),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        _current.value = watch
        running?.cancel()
        running = scope.launch {
            try {
                run(watch, startedAt)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Telemetry.report(e, "live.watch")
                finish()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        graph.convex.stopHeartbeat(HeartbeatHolder.LIVE_WATCH)
        scope.cancel()
        _current.value = null
        super.onDestroy()
    }

    private fun initialContent(watch: LiveWatch) = when (watch) {
        is LiveWatch.Station -> LiveContent.station(this, watch, emptyList(), null)
        is LiveWatch.Bus -> LiveContent.bus(this, watch, Follow(), Instant.now(), null, Instant.now())
    }

    override fun onCreate() {
        super.onCreate()
        // the backend syncs live vehicles only while some client checks in, and a closed app has stopped checking in
        graph.convex.startHeartbeat(HeartbeatHolder.LIVE_WATCH)
    }

    private val graph get() = (application as BusuApplication).graph

    private suspend fun run(watch: LiveWatch, startedAt: Instant) = coroutineScope {
        val arrivals = MutableStateFlow<Arrivals?>(null)
        val timetable = MutableStateFlow<StationTimes.Timetable?>(null)
        launch { subscribe(watch.stopId, arrivals) }
        if (watch is LiveWatch.Station) launch { keepTimetable(watch.stopId, timetable) }
        val timeUp = redrawUntilDone(watch, startedAt, arrivals, timetable)
        coroutineContext.cancelChildren()
        end(watch, timeUp)
    }

    /** One station's arrivals and when they came in, which is how fresh they are. */
    private data class Arrivals(val buses: List<StationTimes.Live>, val at: Instant)

    /** Redraws until the time is up (true) or the followed bus arrived (false). */
    private suspend fun redrawUntilDone(
        watch: LiveWatch,
        startedAt: Instant,
        arrivals: StateFlow<Arrivals?>,
        timetable: StateFlow<StationTimes.Timetable?>,
    ): Boolean {
        val endsAt = startedAt.plus(LiveWatch.MAX_DURATION)
        var follow = Follow()
        var seen: Arrivals? = null
        var shown: LiveContent? = null
        while (true) {
            val now = Instant.now()
            if (!now.isBefore(endsAt)) return true
            val latest = arrivals.value
            val content = when (watch) {
                is LiveWatch.Station -> {
                    val rows = StationTimes.rows(latest?.buses.orEmpty(), timetable.value?.lines.orEmpty(), now)
                    LiveContent.station(this, watch, rows, latest?.at)
                }
                is LiveWatch.Bus -> {
                    if (latest != null && latest !== seen) {
                        seen = latest
                        follow = follow.next(latest.buses, watch.vehicleId, now)
                    }
                    if (follow.hasArrived(now)) return false
                    LiveContent.bus(this, watch, follow, startedAt, latest?.at, now)
                }
            }
            if (content != shown) {
                shown = content
                notifyIfAllowed(LiveNotification.ID, LiveNotification.build(this, watch, content))
            }
            delay(REDRAW.toMillis())
        }
    }

    private suspend fun subscribe(stopId: Int, into: MutableStateFlow<Arrivals?>) {
        graph.repository.stopArrivals(stopId).collect { list ->
            val now = Instant.now()
            into.value = Arrivals(list.map { StationTimes.Live.of(it, now) }, now)
        }
    }

    private suspend fun keepTimetable(stopId: Int, into: MutableStateFlow<StationTimes.Timetable?>) {
        while (true) {
            val now = Instant.now()
            if (StationTimes.isTimetableDue(into.value, now)) {
                try {
                    into.value = StationFeed.timetable(stopId, now)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Telemetry.report(e, "live.timetable")
                }
            }
            delay(TIMETABLE_CHECK.toMillis())
        }
    }

    /** Notifications turned off meanwhile only hide it; the watch runs out on its own. */
    private fun notifyIfAllowed(id: Int, notification: android.app.Notification) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            Telemetry.report(e, "live.notify")
        }
    }

    private fun end(watch: LiveWatch, timeUp: Boolean) {
        val text = when {
            watch is LiveWatch.Bus && !timeUp -> getString(R.string.live_bus_arrived, watch.line, watch.stopName)
            watch is LiveWatch.Bus -> getString(R.string.live_follow_ended, watch.line)
            else -> getString(R.string.live_watch_ended)
        }
        val restart = if (watch is LiveWatch.Station) startIntent(this, watch) else null
        notifyIfAllowed(LiveNotification.ENDED_ID, LiveNotification.ended(this, watch, text, restart))
        finish()
    }

    private fun finish() {
        _current.value = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        /** Redraws often enough that a minute or an age threshold never shows late. */
        private val REDRAW: Duration = Duration.ofSeconds(5)

        /** How often the day's timetable is checked for being due again. */
        private val TIMETABLE_CHECK: Duration = Duration.ofMinutes(1)

        private const val ACTION_STOP = "com.mihaicrisan.busucluj.live.STOP"
        private const val EXTRA_STOP_ID = "stopId"
        private const val EXTRA_STOP_NAME = "stopName"
        private const val EXTRA_VEHICLE_ID = "vehicleId"
        private const val EXTRA_LINE = "line"
        private const val EXTRA_ROUTE_TYPE = "routeType"
        private const val EXTRA_HEADSIGN = "headsign"

        private val _current = MutableStateFlow<LiveWatch?>(null)

        /** The watch on the lock screen right now, for the station sheet. */
        val current: StateFlow<LiveWatch?> = _current.asStateFlow()

        /** Starts [watch], replacing any other. Call it from a user's tap: Android lets only a visible app start it. */
        fun start(context: Context, watch: LiveWatch) {
            ContextCompat.startForegroundService(context, intent(context, watch))
        }

        fun stop(context: Context) {
            if (_current.value == null) return
            _current.update { null }
            context.startService(Intent(context, LiveWatchService::class.java).setAction(ACTION_STOP))
        }

        internal fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context,
            0,
            Intent(context, LiveWatchService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun startIntent(context: Context, watch: LiveWatch): PendingIntent = PendingIntent.getForegroundService(
            context,
            watch.stopId,
            intent(context, watch),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun intent(context: Context, watch: LiveWatch) = Intent(context, LiveWatchService::class.java)
            .putExtra(EXTRA_STOP_ID, watch.stopId)
            .putExtra(EXTRA_STOP_NAME, watch.stopName)
            .apply {
                if (watch is LiveWatch.Bus) {
                    putExtra(EXTRA_VEHICLE_ID, watch.vehicleId)
                    putExtra(EXTRA_LINE, watch.line)
                    putExtra(EXTRA_ROUTE_TYPE, watch.routeType)
                    putExtra(EXTRA_HEADSIGN, watch.headsign)
                }
            }

        private fun Intent.watch(): LiveWatch? {
            if (action == ACTION_STOP) return null
            val stopId = getIntExtra(EXTRA_STOP_ID, -1).takeIf { it >= 0 } ?: return null
            val stopName = getStringExtra(EXTRA_STOP_NAME).orEmpty()
            val vehicleId = getStringExtra(EXTRA_VEHICLE_ID) ?: return LiveWatch.Station(stopId, stopName)
            return LiveWatch.Bus(
                stopId = stopId,
                stopName = stopName,
                vehicleId = vehicleId,
                line = getStringExtra(EXTRA_LINE).orEmpty(),
                routeType = getIntExtra(EXTRA_ROUTE_TYPE, 3),
                headsign = getStringExtra(EXTRA_HEADSIGN).orEmpty(),
            )
        }
    }
}
