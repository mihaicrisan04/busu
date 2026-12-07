package com.mihaicrisan.busucluj

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.mihaicrisan.busucluj.data.convex.HeartbeatHolder
import com.mihaicrisan.busucluj.data.prefs.UserSettings
import com.mihaicrisan.busucluj.feature.tips.TipStore
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.plus.PaywallHistoryStore
import com.mihaicrisan.busucluj.plus.PaywallScheduler
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusLink
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.ui.BusuApp
import com.mihaicrisan.busucluj.widget.WidgetClock
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val app get() = application as BusuApplication
    private val graph get() = app.graph

    /** A station tapped on its widget or live notification, until the map opens it. Saved, so
     *  a rotation while the stops still load doesn't drop it. */
    private var stopIdToOpen by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusuApp(graph = graph, stopIdToOpen = stopIdToOpen, onStationOpened = { stopIdToOpen = null })
        }
        val isRestoredInSameProcess = savedInstanceState != null && app.hasMainActivityStarted
        app.hasMainActivityStarted = true
        if (!isRestoredInSameProcess) PaywallHistoryStore.update { PaywallScheduler().recordOpen(it, Instant.now()) }
        if (savedInstanceState == null) {
            handle(intent)
        } else {
            stopIdToOpen = savedInstanceState.getInt(STATE_STOP_ID, -1).takeIf { it >= 0 }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        stopIdToOpen?.let { outState.putInt(STATE_STOP_ID, it) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.isForOneThing()) TipStore.startQuietSession()
        trackReminderOpen(intent)
        stopIdToOpen = intent.stopId()
        openPaywallLink(intent)
    }

    /** `busu://plus`, once: not when Recents replays the link, and never over onboarding. */
    private fun openPaywallLink(intent: Intent) {
        val isReplayed = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val link = PlusLink.parse(intent.data)?.takeUnless { isReplayed } ?: return
        if (link.trigger == PaywallTrigger.WIDGET) Telemetry.track(AnalyticsEvent.LockedWidgetTapped)
        lifecycleScope.launch {
            // a locked widget or notification that outlived a purchase just opens the app
            if (link.isFromLockedSurface && graph.plus.isEntitled()) return@launch
            if (UserSettings(applicationContext).onboarded.flow.first()) graph.paywall.open(link)
        }
    }

    /** A widget, the live notification, a reminder or a link opened Busu, not Recents replaying one. */
    private fun Intent.isForOneThing(): Boolean {
        if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return false
        return data != null ||
            getBooleanExtra(EXTRA_FROM_WIDGET, false) ||
            getBooleanExtra(NotificationService.EXTRA_FROM_FRIDAY_REMINDER, false)
    }

    private fun Intent.stopId(): Int? = getIntExtra(EXTRA_STOP_ID, -1).takeIf { it >= 0 }

    private fun trackReminderOpen(intent: Intent) {
        if (intent.getBooleanExtra(NotificationService.EXTRA_FROM_FRIDAY_REMINDER, false)) {
            Telemetry.track(AnalyticsEvent.FridayReminderOpened)
            // that launch is about the reminder: What's New waits for the next one
            WhatsNewStore.isDeferredThisLaunch = true
        }
    }

    override fun onStart() {
        super.onStart()
        graph.repository.start()
        graph.convex.startHeartbeat(HeartbeatHolder.APP)
        graph.appGate.start()
        lifecycleScope.launch {
            graph.widgetTimetables.refresh()
            WidgetClock.redrawDue(applicationContext)
        }
        // the gift or a subscription may have ended while Busu was away
        lifecycleScope.launch { graph.appIcons.reconcile() }
    }

    override fun onStop() {
        if (!isChangingConfigurations) TipStore.endQuietSession()
        graph.appGate.stop()
        graph.convex.stopHeartbeat(HeartbeatHolder.APP)
        graph.repository.stop()
        super.onStop()
    }

    companion object {
        private const val EXTRA_STOP_ID = "com.mihaicrisan.busucluj.STOP_ID"
        private const val STATE_STOP_ID = "stopIdToOpen"
        private const val EXTRA_FROM_WIDGET = "com.mihaicrisan.busucluj.FROM_WIDGET"

        /** Opens the app from a widget with no station to show. */
        fun openingFromWidget(context: Context): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_FROM_WIDGET, true)

        /** Opens the app on [stopId]'s station, reusing the running app rather than stacking a second one. */
        fun openingStation(context: Context, stopId: Int): Intent = Intent(context, MainActivity::class.java)
            // each station its own intent, so two widgets never share one tap
            .setData(Uri.parse("busu://station/$stopId"))
            .putExtra(EXTRA_STOP_ID, stopId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
