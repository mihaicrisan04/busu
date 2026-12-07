package com.mihaicrisan.busucluj.live

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.mihaicrisan.busucluj.BusuApplication
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import com.mihaicrisan.busucluj.notifications.canPostNotifications
import com.mihaicrisan.busucluj.station.StationFeed
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.telemetry.Telemetry
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Keeps one [LiveWatch] on the lock screen for up to 30 minutes: reads the
 * station's arrivals the app shares over its Convex socket, holds the backend's live
 * sync awake, and redraws the ongoing notification on every new frame
 * ([liveFrames]). Started by the user or by opening a station; stopped from the notification, from
 * the station sheet, when a followed bus arrives, or when the 30 minutes are up.
 * One watch at a time.
 */
class LiveWatchService : Service() {
    private val scope = MainScope()
    private val runner = LiveWatchRunner(scope, frames = ::frames, show = ::show, finish = ::finish)
    private val graph get() = (application as BusuApplication).graph

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // the backend syncs live vehicles only while some client checks in, and a closed app has stopped checking in
        graph.convex.startHeartbeat(HeartbeatHolder.LIVE_WATCH)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val watch = intent?.takeIf { it.action != ACTION_STOP }?.watch()
        if (watch == null) {
            runner.stop()
            finish(startId)
            return START_NOT_STICKY
        }
        NotificationManagerCompat.from(this).cancel(LiveNotification.ENDED_ID)
        ServiceCompat.startForeground(
            this,
            LiveNotification.ID,
            LiveNotification.build(this, watch, checkNotNull(LiveContent.of(resources, watch, LiveFrame.initial(watch)))),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        LiveWatches.shown(watch)
        runner.start(watch, startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        graph.convex.stopHeartbeat(HeartbeatHolder.LIVE_WATCH)
        scope.cancel()
        LiveWatches.shown(null)
        super.onDestroy()
    }

    /** Its frames, until Busu+ ends under it (BUSU-123). */
    private fun frames(watch: LiveWatch): Flow<LiveFrame> =
        liveFrames(watch, Instant.now(), arrivals(watch.stopId), timetable(watch.stopId))
            .whileEntitled(graph.plus.entitled)

    private fun arrivals(stopId: Int): Flow<Arrivals> = graph.repository.arrivals(stopId).map { latest ->
        Arrivals(latest.buses.map { StationTimes.Live.of(it, latest.fetchedAt) }, latest.fetchedAt)
    }

    private fun timetable(stopId: Int): Flow<StationTimes.Timetable> = flow {
        var saved: StationTimes.Timetable? = null
        while (true) {
            val now = Instant.now()
            if (StationTimes.isTimetableDue(saved, now)) {
                Telemetry.attempt("live.timetable") { StationFeed.timetable(stopId, now) }?.let {
                    saved = it
                    emit(it)
                }
            }
            delay(TIMETABLE_CHECK.toMillis())
        }
    }

    private fun show(watch: LiveWatch, frame: LiveFrame) {
        when (frame) {
            is LiveFrame.Ended -> {
                val text = when {
                    watch is LiveWatch.Bus && frame.arrived -> getString(R.string.live_bus_arrived, watch.line, watch.stopName)
                    watch is LiveWatch.Bus -> getString(R.string.live_follow_ended, watch.line)
                    else -> getString(R.string.live_watch_ended)
                }
                val restart = if (watch is LiveWatch.Station) restartIntent(this, watch) else null
                notifyIfAllowed(LiveNotification.ENDED_ID, LiveNotification.ended(this, watch, text, restart))
            }
            LiveFrame.Locked -> notifyIfAllowed(LiveNotification.ENDED_ID, LiveNotification.locked(this, watch))
            else -> {
                val content = LiveContent.of(resources, watch, frame) ?: return
                notifyIfAllowed(LiveNotification.ID, LiveNotification.build(this, watch, content))
            }
        }
    }

    /** Notifications turned off meanwhile only hide it; the watch runs out on its own. */
    private fun notifyIfAllowed(id: Int, notification: Notification) {
        if (!canPostNotifications()) return
        val manager = NotificationManagerCompat.from(this)
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            Telemetry.report(e, "live.notify")
        }
    }

    /** Stops the service unless a newer start is on its way, which then takes the notification over. */
    private fun finish(startId: Int) {
        LiveWatches.shown(null)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    companion object {
        /** How often the day's timetable is checked for being due again. */
        private val TIMETABLE_CHECK: Duration = Duration.ofMinutes(1)

        private const val ACTION_STOP = "com.mihaicrisan.busucluj.live.STOP"
        private const val EXTRA_WATCH = "watch"

        internal fun startIntent(context: Context, watch: LiveWatch): Intent =
            Intent(context, LiveWatchService::class.java).putExtra(EXTRA_WATCH, Json.encodeToString(watch))

        internal fun stopIntent(context: Context): Intent = Intent(context, LiveWatchService::class.java).setAction(ACTION_STOP)

        /** The notification's stop button and its swipe-away. */
        internal fun stopAction(context: Context): PendingIntent = PendingIntent.getService(
            context,
            0,
            stopIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun restartIntent(context: Context, watch: LiveWatch): PendingIntent = PendingIntent.getForegroundService(
            context,
            watch.stopId,
            startIntent(context, watch),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun Intent.watch(): LiveWatch? =
            getStringExtra(EXTRA_WATCH)?.let { runCatching { Json.decodeFromString<LiveWatch>(it) }.getOrNull() }
    }
}

/**
 * Runs one watch at a time on [scope], the main thread in the service: a new
 * watch cancels the one before it first, so an old watch that was about to
 * expire or arrive can never draw over its replacement or stop it.
 */
internal class LiveWatchRunner(
    private val scope: CoroutineScope,
    private val frames: (LiveWatch) -> Flow<LiveFrame>,
    private val show: (LiveWatch, LiveFrame) -> Unit,
    private val finish: (startId: Int) -> Unit,
) {
    private var running: Job? = null

    fun start(watch: LiveWatch, startId: Int) {
        running?.cancel()
        running = scope.launch {
            Telemetry.attempt("live.watch") { frames(watch).collect { show(watch, it) } }
            finish(startId)
        }
    }

    fun stop() {
        running?.cancel()
        running = null
    }
}
