package com.mihaicrisan.busucluj.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import com.mihaicrisan.busucluj.R

/** The runtime permission on 13+, and the app-level switch in system settings everywhere. */
fun Context.canPostNotifications() = NotificationManagerCompat.from(this).areNotificationsEnabled()

fun Context.openNotificationSettings() {
    runCatching {
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }
}

/**
 * Runs an action once Busu may post notifications: right away when it can,
 * after the system prompt on 13+, and otherwise a dialog that says so and opens
 * the app's notification settings.
 */
@Composable
fun rememberNotificationGate(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var denied by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // granted can still mean blocked, when the app's switch is off in system settings
        if (context.canPostNotifications()) pending?.invoke() else denied = true
        pending = null
    }
    if (denied) {
        AlertDialog(
            onDismissRequest = { denied = false },
            title = { Text(stringResource(R.string.live_notifications_denied_title)) },
            text = { Text(stringResource(R.string.live_notifications_denied_body)) },
            confirmButton = {
                TextButton(onClick = {
                    denied = false
                    context.openNotificationSettings()
                }) { Text(stringResource(R.string.settings_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { denied = false }) { Text(stringResource(R.string.location_denied_cancel)) }
            },
        )
    }
    return { action ->
        when {
            context.canPostNotifications() -> action()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                pending = action
                request.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> denied = true
        }
    }
}
