package com.mihaicrisan.busucluj

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mihaicrisan.busucluj.devtools.E2EFixtures
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.notifications.NotificationService
import com.mihaicrisan.busucluj.telemetry.AnalyticsEvent
import com.mihaicrisan.busucluj.telemetry.Telemetry
import com.mihaicrisan.busucluj.ui.BusuApp

class MainActivity : AppCompatActivity() {
    private val graph get() = (application as BusuApplication).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        // before anything touches the graph, which is built for the mode this launch asks for
        E2EFixtures.readLaunch(intent)
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusuApp(graph = graph)
        }
        if (savedInstanceState == null) trackReminderOpen(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        trackReminderOpen(intent)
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
        graph.convex.startHeartbeat()
        graph.appGate.start()
    }

    override fun onStop() {
        graph.appGate.stop()
        graph.convex.stopHeartbeat()
        graph.repository.stop()
        super.onStop()
    }
}
