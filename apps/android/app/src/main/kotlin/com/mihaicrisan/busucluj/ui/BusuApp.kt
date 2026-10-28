package com.mihaicrisan.busucluj.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.feature.onboarding.OnboardingScreen
import com.mihaicrisan.busucluj.feature.settings.SettingsScreen
import com.mihaicrisan.busucluj.notifications.NotificationService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun BusuApp(graph: AppGraph) {
    val settings = rememberUserSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val appearance by settings.appearance.collectAsStateWithLifecycle(Appearance.SYSTEM)
    // null until DataStore answers, so returning users never flash the onboarding
    val onboarded by remember(settings) {
        settings.onboarded.map<Boolean, Boolean?> { it }
    }.collectAsStateWithLifecycle(null)

    var showSettings by remember { mutableStateOf(false) }

    val darkTheme = appearance.isDark(isSystemInDarkTheme())
    // system bar icons follow the resolved theme, in-app override included —
    // not just the device setting enableEdgeToEdge() reads on its own
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(activity, darkTheme) {
        val style = if (darkTheme) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    BusuTheme(darkTheme = darkTheme) {
        AppTabHost(
            graph = graph,
            onOpenSettings = { showSettings = true },
            isCovered = showSettings || onboarded != true,
        )

        // settings is a pushed full-screen destination, not a sheet — back pops it
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally { it / 4 } + fadeIn(),
            exit = slideOutHorizontally { it / 4 } + fadeOut(),
        ) {
            BackHandler { showSettings = false }
            SettingsScreen(
                onClose = { showSettings = false },
                // settings slides away first, then onboarding fades in over the app
                onReplayOnboarding = {
                    showSettings = false
                    scope.launch {
                        delay(REPLAY_ONBOARDING_DELAY_MS)
                        settings.setOnboarded(false)
                    }
                },
                onNotificationToggle = { enabled -> NotificationService.sync(context, enabled) },
                settings = settings,
                modifier = Modifier.fillMaxSize(),
            )
        }

        AnimatedVisibility(visible = onboarded == false, enter = fadeIn(tween(500)), exit = fadeOut(tween(350))) {
            OnboardingScreen(onDone = { scope.launch { settings.setOnboarded(true) } })
        }
    }
}

private const val REPLAY_ONBOARDING_DELAY_MS = 400L
