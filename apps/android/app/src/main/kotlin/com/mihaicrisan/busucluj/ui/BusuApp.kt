package com.mihaicrisan.busucluj.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.AppGraph
import com.mihaicrisan.busucluj.data.prefs.Appearance
import com.mihaicrisan.busucluj.data.prefs.rememberUserSettings
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.feature.onboarding.OnboardingScreen
import com.mihaicrisan.busucluj.feature.settings.SettingsScreen
import com.mihaicrisan.busucluj.notifications.NotificationService
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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

    BusuTheme(darkTheme = appearance.isDark(isSystemInDarkTheme())) {
        AppTabHost(graph = graph, onOpenSettings = { showSettings = true })

        if (onboarded == false) {
            OnboardingScreen(onDone = { scope.launch { settings.setOnboarded(true) } })
        }

        if (showSettings) {
            ModalBottomSheet(
                onDismissRequest = { showSettings = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            ) {
                SettingsScreen(
                    onClose = { showSettings = false },
                    onNotificationToggle = { enabled -> NotificationService.sync(context, enabled) },
                    settings = settings,
                )
            }
        }
    }
}
