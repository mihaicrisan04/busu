package com.mihaicrisan.busucluj.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.glance.appwidget.updateAll
import com.mihaicrisan.busucluj.plus.Plus
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.update

/**
 * Glance has no timeline, so the widgets get a clock: one alarm toward the next
 * moment any placed widget changes (a minute after a departure, midnight, a
 * station's next minute or fetch, the Busu+ gift's end), then only the kinds
 * that are due redraw.
 *
 * The alarm is non-waking and inexact, so it costs nothing while the screen is
 * off and needs no exact-alarm permission. The system may hold it: usually by
 * part of its wait, which the clock shrinks by stepping toward a far target in
 * halves ([nextAlarm]), but on an idle phone or an app it rarely sees by up to
 * an hour or more. So the board also catches up when someone looks: opening the
 * app redraws whatever is due ([redrawDue]).
 */
object WidgetClock {
    /** Past this wait the clock steps halfway first, so a late alarm still lands before the target. */
    private val FINAL_STEP: Duration = Duration.ofSeconds(80)

    private const val PREFS = "widget.clock"

    /** When to ring next on the way to [target]: half the wait while it's far, then the target itself. */
    fun nextAlarm(now: Instant, target: Instant): Instant {
        val wait = Duration.between(now, target)
        return if (wait > FINAL_STEP) now.plus(wait.dividedBy(2)) else target
    }

    /**
     * Works out each placed kind's next change and sets the alarm for the soonest,
     * the Busu+ gift's end included. Locked widgets don't change until access does,
     * which redraws them itself.
     */
    suspend fun rearm(context: Context) {
        val now = Instant.now()
        val locked = context.isWidgetLocked()
        val giftEnd = Plus.giftEndsAt.takeIf { it.isAfter(now) }
        val targets = BusuWidget.entries.associateWith { widget ->
            if (locked) null else listOfNotNull(widget.widget.nextChange(context, now), giftEnd).minOrNull()
        }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            clear()
            targets.forEach { (widget, at) -> if (at != null) putLong(widget.name, at.toEpochMilli()) }
        }
        val alarms = context.getSystemService(AlarmManager::class.java)
        val soonest = targets.values.filterNotNull().minOrNull()
        if (soonest == null) {
            alarms.cancel(tick(context))
        } else {
            alarms.set(AlarmManager.RTC, nextAlarm(now, soonest).toEpochMilli(), tick(context))
        }
    }

    /** Redraws the kinds whose moment has come, then sets the next alarm. */
    suspend fun redrawDue(context: Context) {
        val now = Instant.now().toEpochMilli()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val due = BusuWidget.entries.filter { prefs.getLong(it.name, Long.MAX_VALUE) <= now }
        if (due.isNotEmpty()) BusuWidgets.revision.update { it + 1 }
        due.forEach { it.widget.updateAll(context) }
        rearm(context)
    }

    private fun tick(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, Receiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * The clock's alarm, and the broadcasts that move every board at once: a
     * reboot or app update (alarms dropped), a clock or time zone change, a new
     * language. Holds the broadcast open until the redraw is done.
     */
    class Receiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val app = context.applicationContext
            launchAsync { if (intent.action == null) redrawDue(app) else BusuWidgets.updateAll(app) }
        }
    }
}
