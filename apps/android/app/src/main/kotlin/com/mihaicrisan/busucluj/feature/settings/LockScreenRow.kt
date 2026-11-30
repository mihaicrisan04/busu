package com.mihaicrisan.busucluj.feature.settings

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons
import com.mihaicrisan.busucluj.live.LiveNotification
import com.mihaicrisan.busucluj.notifications.NotificationAccess
import com.mihaicrisan.busucluj.notifications.notificationAccess
import com.mihaicrisan.busucluj.notifications.openNotificationSettings
import com.mihaicrisan.busucluj.notifications.rememberNotificationGate

/** Why the live notification can't show yet, and what the Lock screen row offers for it. */
internal enum class LockScreenBlock {
    /** Android 13+, never asked: the row offers the system prompt, with no warning. */
    NOT_ASKED,

    /** Said no to the prompt, which can still come back. */
    REFUSED,

    /** Off for the whole app in system settings. */
    APP_OFF,

    /** The live notification's channel is off in system settings. */
    CHANNEL_OFF,
    ;

    val warns: Boolean get() = this != NOT_ASKED
    val asks: Boolean get() = this == NOT_ASKED || this == REFUSED
}

/** What stops the live notification right now ([block], null when nothing does), and the app's own prompt for it. */
@Stable
internal class LockScreenAccess(val block: LockScreenBlock?, private val gate: (() -> Unit) -> Unit, private val onAsk: () -> Unit) {
    /** Runs [action] once notifications are allowed: the system prompt when it can still ask, otherwise the gate's dialog. */
    fun whenAllowed(action: () -> Unit) {
        if (block?.asks == true) onAsk()
        gate(action)
    }
}

/**
 * Rechecked on every return to the app: the system prompt, and system settings,
 * both pause it. Android reports a refused prompt like one never shown, so a
 * refusal counts when Android would show its rationale or this screen asked.
 */
@Composable
internal fun rememberLockScreenAccess(): LockScreenAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val gate = rememberNotificationGate(LiveNotification.CHANNEL_ID)
    var asked by rememberSaveable { mutableStateOf(false) }
    var block by remember { mutableStateOf(context.lockScreenBlock(refused = asked || activity.refusedNotifications())) }
    // keyed on nothing: a refusal shows once the prompt has been answered, not while it's up
    LifecycleResumeEffect(Unit) {
        block = context.lockScreenBlock(refused = asked || activity.refusedNotifications())
        onPauseOrDispose {}
    }
    return LockScreenAccess(block, gate, onAsk = { asked = true })
}

private fun Context.lockScreenBlock(refused: Boolean): LockScreenBlock? = when (notificationAccess(LiveNotification.CHANNEL_ID)) {
    NotificationAccess.ALLOWED -> null
    NotificationAccess.ASK -> if (refused) LockScreenBlock.REFUSED else LockScreenBlock.NOT_ASKED
    NotificationAccess.APP_OFF -> LockScreenBlock.APP_OFF
    NotificationAccess.CHANNEL_OFF -> LockScreenBlock.CHANNEL_OFF
}

/** Only consulted for [NotificationAccess.ASK], which only exists on 13+. */
@SuppressLint("InlinedApi")
private fun Activity?.refusedNotifications(): Boolean =
    this != null && ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)

/**
 * "Lock screen" and its switch. While the switch is on and [block] stops the
 * notification, the row offers the system prompt ("Allow notifications") or
 * the app's, or the channel's, notification settings; it warns in the error
 * colour only once notifications were refused or turned off.
 */
@Composable
internal fun LockScreenRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, block: LockScreenBlock?, onAllow: () -> Unit) {
    val context = LocalContext.current
    val shown = block.takeIf { checked }
    Column {
        SwitchRow(
            icon = SettingsIcons.Phone,
            title = stringResource(R.string.settings_station_on_lock_screen),
            subtitle = stringResource(
                if (shown?.warns == true) R.string.settings_lock_screen_notifications_off else R.string.settings_station_on_lock_screen_subtitle,
            ),
            subtitleColor = if (shown?.warns == true) MaterialTheme.colorScheme.error else Color.Unspecified,
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
        if (shown != null) {
            TextButton(
                onClick = {
                    if (shown.asks) {
                        onAllow()
                    } else {
                        context.openNotificationSettings(LiveNotification.CHANNEL_ID.takeIf { shown == LockScreenBlock.CHANNEL_OFF })
                    }
                },
                modifier = Modifier.align(Alignment.End).padding(end = DS.Space.s, bottom = DS.Space.xs),
            ) {
                Text(stringResource(if (shown.asks) R.string.settings_lock_screen_allow else R.string.settings_open_settings))
            }
        }
    }
}
