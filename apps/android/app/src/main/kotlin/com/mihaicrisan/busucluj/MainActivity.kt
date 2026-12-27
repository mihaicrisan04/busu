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
import com.mihaicrisan.busucluj.widget.WidgetCensus
import com.mihaicrisan.busucluj.widget.WidgetClock
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** A station a widget or the live notification asked to open, and which of them asked. */
data class StationToOpen(val stopId: Int, val origin: AnalyticsEvent.StopViewOrigin)

class MainActivity : AppCompatActivity() {
    private val app get() = application as BusuApplication
    private val graph get() = app.graph

    /** A station tapped on its widget or live notification, until the map opens it. Saved, so
     *  a rotation while the stops still load doesn't drop it. */
    private var stationToOpen by mutableStateOf<StationToOpen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusuApp(graph = graph, stationToOpen = stationToOpen, onStationOpened = { stationToOpen = null })
        }
        val isRestoredInSameProcess = savedInstanceState != null && app.hasMainActivityStarted
        app.hasMainActivityStarted = true
        if (!isRestoredInSameProcess) PaywallHistoryStore.update { PaywallScheduler().recordOpen(it, Instant.now()) }
        if (savedInstanceState == null) {
            handle(intent)
        } else {
            stationToOpen = savedInstanceState.stationToOpen()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        stationToOpen?.let {
            outState.putInt(EXTRA_STOP_ID, it.stopId)
            outState.putString(EXTRA_ORIGIN, it.origin.value)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.isForOneThing()) TipStore.startQuietSession()
        trackReminderOpen(intent)
        stationToOpen = intent.extras?.stationToOpen()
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

    /** A widget that hasn't redrawn since the update still holds a tap without an origin: it counts as a widget's. */
    private fun Bundle.stationToOpen(): StationToOpen? {
        val stopId = getInt(EXTRA_STOP_ID, -1).takeIf { it >= 0 } ?: return null
        val origin = AnalyticsEvent.StopViewOrigin.entries.firstOrNull { it.value == getString(EXTRA_ORIGIN) }
        return StationToOpen(stopId, origin ?: AnalyticsEvent.StopViewOrigin.Widget)
    }

    private fun trackReminderOpen(intent: Intent) {
        if (intent.getBooleanExtra(NotificationService.EXTRA_FROM_FRIDAY_REMINDER, false)) {
            Telemetry.track(AnalyticsEvent.FridayReminderOpened)
            // that launch is about the reminder: What's New waits for the next one
            WhatsNewStore.isDeferredThisLaunch = true
        }
    }

    override fun onStart() {
        super.onStart()
        // first, so what starts next is asked on a connection that's up or on its way
        graph.convex.startHeartbeat(HeartbeatHolder.APP)
        graph.repository.start()
        graph.appGate.start()
        lifecycleScope.launch(Dispatchers.IO) { Telemetry.registerWidgetCensus(WidgetCensus.current(applicationContext)) }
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
        private const val EXTRA_ORIGIN = "com.mihaicrisan.busucluj.ORIGIN"
        private const val EXTRA_FROM_WIDGET = "com.mihaicrisan.busucluj.FROM_WIDGET"

        /** Opens the app from a widget with no station to show. */
        fun openingFromWidget(context: Context): Intent =
            Intent(context, MainActivity::class.java).putExtra(EXTRA_FROM_WIDGET, true)

        /** Opens the app on [stopId]'s station, reusing the running app rather than stacking a second one. */
        fun openingStation(context: Context, stopId: Int, origin: AnalyticsEvent.StopViewOrigin): Intent =
            Intent(context, MainActivity::class.java)
            // each station and origin its own intent, so two widgets, or a widget and the notification, never share one tap
            .setData(Uri.parse("busu://station/$stopId?from=${origin.value}"))
            .putExtra(EXTRA_STOP_ID, stopId)
            .putExtra(EXTRA_ORIGIN, origin.value)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
