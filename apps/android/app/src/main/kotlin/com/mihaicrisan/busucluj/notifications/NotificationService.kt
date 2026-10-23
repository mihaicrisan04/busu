package com.mihaicrisan.busucluj.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.mihaicrisan.busucluj.MainActivity
import com.mihaicrisan.busucluj.R
import java.time.Instant

/**
 * Local-notification plumbing for the Vinerea Verde reminder (free public
 * transport in Cluj on Fridays). Android v1 ships only the 07:30 Friday
 * fallback — the iOS leave-home path needs visit monitoring with no Android
 * equivalent. A day stamp keeps it to one delivery per Friday. Fully
 * on-device — no push server involved.
 */
object NotificationService {
    private const val CHANNEL_ID = "vinerea-verde"
    private const val NOTIFICATION_ID = 731
    private const val PREFS = "busu.notifications"
    private const val ENABLED_KEY = "friday.enabled"
    private const val LAST_FIRED_KEY = "friday.lastFired"
    const val EXTRA_FROM_FRIDAY_REMINDER = "fromFridayReminder"

    /** Re-evaluate the alarm; mirrors iOS `syncFallback`. The enabled flag is
     *  mirrored into SharedPreferences so [RearmReceiver] can read it synchronously. */
    fun sync(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(ENABLED_KEY, enabled).apply()
        resync(context)
    }

    fun resync(context: Context) {
        val enabled = prefs(context).getBoolean(ENABLED_KEY, false)
        val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (enabled && allowed) schedule(context) else cancel(context)
    }

    fun fire(context: Context) {
        val now = Instant.now()
        if (!FridayTrigger.shouldFire(now, prefs(context).getString(LAST_FIRED_KEY, null))) return
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) {
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_busu_monochrome)
                .setContentTitle(context.getString(R.string.friday_notification_title))
                .setContentText(context.getString(R.string.friday_notification_body))
                .setContentIntent(openAppIntent(context))
                .setAutoCancel(true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
            prefs(context).edit().putString(LAST_FIRED_KEY, FridayTrigger.dayStamp(now)).apply()
        }
    }

    /** Inexact but Doze-exempt: lands well inside the 05–12 fire window without
     *  needing the exact-alarm permission. */
    private fun schedule(context: Context) {
        val lastFired = prefs(context).getString(LAST_FIRED_KEY, null)
        val at = FridayTrigger.nextTrigger(Instant.now(), lastFired).toEpochMilli()
        alarmManager(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, firePendingIntent(context))
    }

    private fun cancel(context: Context) {
        alarmManager(context).cancel(firePendingIntent(context))
    }

    private fun firePendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, FridayReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Brings the running app forward (or starts it) and tells it the reminder was opened. */
    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_FROM_FRIDAY_REMINDER, true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.friday_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun alarmManager(context: Context) =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
}
