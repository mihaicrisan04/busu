package com.mihaicrisan.busucluj

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.mihaicrisan.busucluj.ui.BusuApp

class MainActivity : ComponentActivity() {
    private val graph get() = (application as BusuApplication).graph

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BusuApp(graph = graph)
        }
    }

    override fun onStart() {
        super.onStart()
        graph.repository.start()
        graph.convex.startHeartbeat()
    }

    override fun onStop() {
        graph.convex.stopHeartbeat()
        graph.repository.stop()
        super.onStop()
    }
}
