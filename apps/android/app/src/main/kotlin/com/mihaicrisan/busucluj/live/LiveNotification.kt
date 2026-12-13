package com.mihaicrisan.busucluj.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.mihaicrisan.busucluj.MainActivity
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.SadLock
import com.mihaicrisan.busucluj.plus.PlusLink
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.stationTime
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.widget.WidgetColors
import java.time.Duration
import java.time.Instant

/**
 * What the ongoing notification says, worked out from a frame: a title, one
 * line for the collapsed view, the rows when expanded, a short status-bar chip,
 * when it was updated, and for a followed bus how far along it is.
 */
data class LiveContent(
    val title: String,
    val text: String,
    val rows: List<String>,
    val chip: String?,
    val updated: String?,
    val progress: LiveFrame.Progress? = null,
) {
    companion object {
        fun of(resources: Resources, watch: LiveWatch, frame: LiveFrame): LiveContent? = when {
            watch is LiveWatch.Station && frame is LiveFrame.Station -> station(resources, watch, frame)
            watch is LiveWatch.Bus && frame is LiveFrame.Bus -> bus(resources, watch, frame)
            else -> null
        }

        private fun station(resources: Resources, watch: LiveWatch.Station, frame: LiveFrame.Station): LiveContent {
            val lines = frame.rows.map { resources.getString(R.string.live_station_row, it.line, resources.stationTime(it.time)) }
            return LiveContent(
                title = watch.title(resources),
                text = lines.joinToString("  ·  ").ifEmpty { resources.getString(R.string.live_station_empty) },
                rows = lines,
                chip = frame.rows.firstOrNull()?.let { resources.stationTime(it.time) },
                updated = resources.updatedText(frame.updatedAt),
            )
        }

        private fun bus(resources: Resources, watch: LiveWatch.Bus, frame: LiveFrame.Bus): LiveContent {
            val reading = frame.reading
            val text = when (reading) {
                Follow.Reading.Waiting -> resources.getString(R.string.live_waiting)
                Follow.Reading.Lost -> resources.getString(R.string.live_bus_lost)
                Follow.Reading.AtStation -> resources.getString(R.string.live_bus_at_station, watch.stopName)
                is Follow.Reading.Due -> when (val time = reading.time) {
                    is StationTimes.Time.Minutes -> resources.getString(R.string.live_bus_minutes, time.minutes, watch.stopName)
                    else -> resources.getString(R.string.live_bus_estimated, StationTimes.clockTime(time.at), watch.stopName)
                }
            }
            return LiveContent(
                title = watch.title(resources),
                text = text,
                rows = listOf(text),
                chip = when (reading) {
                    Follow.Reading.AtStation -> resources.getString(R.string.sheet_now)
                    is Follow.Reading.Due -> resources.stationTime(reading.time)
                    else -> null
                },
                updated = resources.updatedText(frame.updatedAt),
                progress = frame.progress,
            )
        }

        private fun Resources.updatedText(at: Instant?): String =
            at?.let { getString(R.string.station_updated_at, StationTimes.clockTime(it)) } ?: getString(R.string.live_waiting)
    }
}

/** What the notifications call a watch: the station, or "35 to Zorilor". */
private fun LiveWatch.title(resources: Resources): String = when (this) {
    is LiveWatch.Station -> stopName
    is LiveWatch.Bus -> resources.getString(R.string.live_bus_title, line, headsign)
}

/**
 * The ongoing notification for a watch. On Android 16 it asks to be promoted to
 * a Live Update (status-bar chip, top of the lock screen); the system decides,
 * and the user can turn that off per app. Below 16 it's an ordinary ongoing
 * notification with the same words.
 */
object LiveNotification {
    const val ID = 732
    const val ENDED_ID = 733
    const val CHANNEL_ID = "live"
    private const val LOCKED_REQUEST = -1

    private val ENDED_TIMEOUT: Duration = Duration.ofMinutes(10)

    fun build(context: Context, watch: LiveWatch, content: LiveContent): Notification {
        val open = PendingIntent.getActivity(
            context,
            watch.stopId,
            MainActivity.openingStation(context, watch.stopId, AnalyticsEvent.StopViewOrigin.LiveActivity),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = LiveWatchService.stopAction(context)
        val stopLabel = context.getString(if (watch is LiveWatch.Bus) R.string.live_stop_following else R.string.live_stop_watching)
        val style = content.progress?.let {
            NotificationCompat.ProgressStyle()
                .addProgressSegment(NotificationCompat.ProgressStyle.Segment(it.total))
                .setProgress(it.done)
        } ?: NotificationCompat.BigTextStyle().bigText(content.rows.joinToString("\n"))
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_busu_monochrome)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setSubText(content.updated)
            .setStyle(style)
            // Android 16 draws ProgressStyle itself; older versions show the plain bar
            .apply { content.progress?.let { setProgress(it.total, it.done, false) } }
            .apply { content.chip?.let(::setShortCriticalText) }
            .setRequestPromotedOngoing(true)
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(0, stopLabel, stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Shown once a watch ends: a bus that arrived, or a station after its 30 minutes, with a way to start again. */
    fun ended(context: Context, watch: LiveWatch, text: String, restart: PendingIntent?): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_busu_monochrome)
            .setContentTitle(watch.stopName)
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(ENDED_TIMEOUT.toMillis())
            .apply { restart?.let { addAction(0, context.getString(R.string.live_watch_again), it) } }
            .build()

    /**
     * Shown when Busu+ ends under a watch: an ordinary notification to swipe
     * away, the sad lock as its large icon. A tap opens the paywall on the
     * slide about [watch]: the lock screen for a bus, the live notification for a station.
     */
    fun locked(context: Context, watch: LiveWatch): Notification {
        val open = PendingIntent.getActivity(
            context,
            LOCKED_REQUEST,
            PlusLink.live(watch).intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val res = context.resources
        val lock = SadLock.bitmap(
            res.getDimensionPixelSize(android.R.dimen.notification_large_icon_width),
            WidgetColors.tertiary.resolve(res.configuration).toArgb(),
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_busu_monochrome)
            .setLargeIcon(lock)
            .setContentTitle(watch.title(res))
            .setContentText(context.getString(R.string.live_locked))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
    }

    /** Created at app start, so the channel exists (and its switch can be checked) before the first watch. */
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.live_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.live_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
