package com.mihaicrisan.busucluj.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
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
import androidx.core.content.ContextCompat
import com.mihaicrisan.busucluj.R

/** The runtime permission on 13+, and the app-level switch in system settings everywhere. */
fun Context.canPostNotifications() = NotificationManagerCompat.from(this).areNotificationsEnabled()

/** Whether Busu may post on a channel, and if not, what turns it on. */
enum class NotificationAccess {
    ALLOWED,

    /** The system prompt can still ask (13+, not granted yet). */
    ASK,

    /** Off for the whole app in system settings. */
    APP_OFF,

    /** The app may post, but this one channel is turned off. */
    CHANNEL_OFF,
}

fun Context.notificationAccess(channelId: String? = null): NotificationAccess = when {
    !canPostNotifications() -> {
        val askable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (askable) NotificationAccess.ASK else NotificationAccess.APP_OFF
    }
    channelId != null &&
        NotificationManagerCompat.from(this).getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE ->
        NotificationAccess.CHANNEL_OFF
    else -> NotificationAccess.ALLOWED
}

/** The system prompt. [NotificationAccess.ASK] only comes up on 13+, where the permission exists. */
@SuppressLint("InlinedApi")
fun ActivityResultLauncher<String>.askForNotifications() = launch(Manifest.permission.POST_NOTIFICATIONS)

fun Context.openNotificationSettings(channelId: String? = null) {
    val intent = if (channelId != null) {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }
    runCatching { startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
}

/**
 * Runs an action once Busu may post notifications on [channelId]: right away
 * when it can, after the system prompt on 13+, and otherwise a dialog that says
 * so and opens the app's, or the channel's, notification settings.
 */
@Composable
fun rememberNotificationGate(channelId: String): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var blocked by remember { mutableStateOf<NotificationAccess?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val action = pending
        pending = null
        // granted can still mean blocked, when the app's switch is off in system settings
        when (val access = context.notificationAccess(channelId)) {
            NotificationAccess.ALLOWED -> action?.invoke()
            NotificationAccess.ASK -> blocked = NotificationAccess.APP_OFF
            else -> blocked = access
        }
    }
    blocked?.let { access ->
        val channelOff = access == NotificationAccess.CHANNEL_OFF
        AlertDialog(
            onDismissRequest = { blocked = null },
            title = { Text(stringResource(R.string.live_notifications_denied_title)) },
            text = {
                Text(stringResource(if (channelOff) R.string.live_channel_off_body else R.string.live_notifications_denied_body))
            },
            confirmButton = {
                TextButton(onClick = {
                    blocked = null
                    context.openNotificationSettings(channelId.takeIf { channelOff })
                }) { Text(stringResource(R.string.settings_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = { blocked = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    return { action ->
        when (val access = context.notificationAccess(channelId)) {
            NotificationAccess.ALLOWED -> action()
            NotificationAccess.ASK -> {
                pending = action
                request.askForNotifications()
            }
            else -> blocked = access
        }
    }
}
