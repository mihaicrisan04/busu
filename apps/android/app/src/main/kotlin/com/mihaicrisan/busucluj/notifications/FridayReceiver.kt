package com.mihaicrisan.busucluj.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires the Vinerea Verde notification, then arms next week's alarm. */
class FridayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationService.fire(context)
        NotificationService.resync(context)
    }
}

/** Alarms are dropped on reboot and may be on app update; re-arm from the mirrored enabled flag. */
class RearmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> NotificationService.resync(context)
        }
    }
}
