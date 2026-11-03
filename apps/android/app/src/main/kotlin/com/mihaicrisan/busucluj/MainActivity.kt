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
import com.mihaicrisan.busucluj.data.prefs.FavoriteStation
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.ui.BusuApp
import com.mihaicrisan.busucluj.widget.WidgetClock
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val graph get() = (application as BusuApplication).graph

    /** A station tapped on its home-screen widget, until the tabs open it. */
    private var stationToOpen by mutableStateOf<FavoriteStation?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusuApp(graph = graph, stationToOpen = stationToOpen, onStationOpened = { stationToOpen = null })
        }
        if (savedInstanceState == null) {
            trackReminderOpen(intent)
            stationToOpen = intent.station()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        trackReminderOpen(intent)
        stationToOpen = intent.station()
    }

    private fun Intent.station(): FavoriteStation? {
        val stopId = getIntExtra(EXTRA_STOP_ID, -1).takeIf { it >= 0 } ?: return null
        return FavoriteStation(stopId, getStringExtra(EXTRA_STOP_NAME).orEmpty())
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
        graph.repository.start()
        graph.convex.startHeartbeat(HeartbeatHolder.APP)
        graph.appGate.start()
        lifecycleScope.launch {
            graph.widgetTimetables.refresh()
            WidgetClock.redrawDue(applicationContext)
        }
    }

    override fun onStop() {
        graph.appGate.stop()
        graph.convex.stopHeartbeat(HeartbeatHolder.APP)
        graph.repository.stop()
        super.onStop()
    }

    companion object {
        private const val EXTRA_STOP_ID = "com.mihaicrisan.busucluj.STOP_ID"
        private const val EXTRA_STOP_NAME = "com.mihaicrisan.busucluj.STOP_NAME"

        /** Opens the app on [station]'s sheet, reusing the running app rather than stacking a second one. */
        fun openingStation(context: Context, station: FavoriteStation): Intent = Intent(context, MainActivity::class.java)
            // each station its own intent, so two widgets never share one tap
            .setData(Uri.parse("busu://station/${station.stopId}"))
            .putExtra(EXTRA_STOP_ID, station.stopId)
            .putExtra(EXTRA_STOP_NAME, station.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
