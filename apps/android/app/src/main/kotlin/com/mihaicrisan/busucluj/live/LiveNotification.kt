package com.mihaicrisan.busucluj.live

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.mihaicrisan.busucluj.MainActivity
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.station.StationTimes
import com.mihaicrisan.busucluj.station.stationTime
import java.time.Duration
import java.time.Instant

/**
 * What the ongoing notification says, worked out from the watch: a title, one
 * line for the collapsed view, the rows when expanded, a short status-bar chip,
 * when it was updated, and for a followed bus how far along it is.
 */
data class LiveContent(
    val title: String,
    val text: String,
    val rows: List<String>,
    val chip: String?,
    val updated: String?,
    val progress: Progress? = null,
) {
    data class Progress(val done: Int, val total: Int)

    companion object {
        fun station(context: Context, watch: LiveWatch.Station, rows: List<StationTimes.Row>, updatedAt: Instant?): LiveContent {
            val lines = rows.map { context.getString(R.string.live_station_row, it.line, context.stationTime(it.time)) }
            return LiveContent(
                title = watch.stopName,
                text = lines.joinToString("  ·  ").ifEmpty { context.getString(R.string.live_station_empty) },
                rows = lines,
                chip = rows.firstOrNull()?.let { context.stationTime(it.time) },
                updated = context.updatedText(updatedAt),
            )
        }

        fun bus(context: Context, watch: LiveWatch.Bus, follow: Follow, startedAt: Instant, updatedAt: Instant?, now: Instant): LiveContent {
            val time = follow.bus?.let { StationTimes.liveTime(it, now) }
            val text = when {
                follow.wasAtStation -> context.getString(R.string.live_bus_at_station, watch.stopName)
                time is StationTimes.Time.Minutes && time.minutes > 0 ->
                    context.getString(R.string.live_bus_minutes, time.minutes, watch.stopName)
                time is StationTimes.Time.Minutes -> context.getString(R.string.live_bus_at_station, watch.stopName)
                time != null -> context.getString(R.string.live_bus_estimated, StationTimes.clockTime(time.at), watch.stopName)
                follow.bus == null -> context.getString(R.string.live_waiting)
                else -> context.getString(R.string.live_bus_lost)
            }
            val progress = follow.bus?.let { bus ->
                val total = Duration.between(startedAt, bus.arrival).seconds.coerceAtLeast(1)
                Progress(Duration.between(startedAt, now).seconds.coerceIn(0, total).toInt(), total.toInt())
            }
            return LiveContent(
                title = context.getString(R.string.live_bus_title, watch.line, watch.headsign),
                text = text,
                rows = listOf(text),
                chip = time?.let(context::stationTime),
                updated = context.updatedText(updatedAt),
                progress = progress,
            )
        }

        private fun Context.updatedText(at: Instant?): String =
            at?.let { getString(R.string.station_updated_at, StationTimes.clockTime(it)) } ?: getString(R.string.live_waiting)
    }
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
    private const val CHANNEL_ID = "live"

    /** Not public in API 36's SDK; NotificationCompat 1.17 sets the same extra. */
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    fun build(context: Context, watch: LiveWatch, content: LiveContent): Notification {
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context,
            watch.stopId,
            MainActivity.openingStation(context, FavoriteStation(watch.stopId, watch.stopName)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = LiveWatchService.stopIntent(context)
        val stopLabel = context.getString(if (watch is LiveWatch.Bus) R.string.live_stop_following else R.string.live_stop_watching)
        val body = content.rows.joinToString("\n")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            promoted(context, content, body, open, stop, stopLabel)
        } else {
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_busu_monochrome)
                .setContentTitle(content.title)
                .setContentText(content.text)
                .setSubText(content.updated)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .apply { content.progress?.let { setProgress(it.total, it.done, false) } }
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
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun promoted(
        context: Context,
        content: LiveContent,
        body: String,
        open: PendingIntent,
        stop: PendingIntent,
        stopLabel: String,
    ): Notification {
        val style = content.progress?.let {
            Notification.ProgressStyle()
                .setProgressSegments(listOf(Notification.ProgressStyle.Segment(it.total)))
                .setProgress(it.done)
        } ?: Notification.BigTextStyle().bigText(body)
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_busu_monochrome)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setSubText(content.updated)
            .setStyle(style)
            .apply { content.chip?.let(::setShortCriticalText) }
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, stopLabel, stop).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addExtras(android.os.Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            .build()
    }

    /** Shown once a watch ends: a bus that arrived, or a station after its 30 minutes, with a way to start again. */
    fun ended(context: Context, watch: LiveWatch, text: String, restart: PendingIntent?): Notification {
        ensureChannel(context)
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_busu_monochrome)
            .setContentTitle(watch.stopName)
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(ENDED_TIMEOUT.toMillis())
            .apply { restart?.let { addAction(0, context.getString(R.string.live_watch_again), it) } }
            .build()
    }

    private val ENDED_TIMEOUT: Duration = Duration.ofMinutes(10)

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, context.getString(R.string.live_channel_name), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = context.getString(R.string.live_channel_description)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
