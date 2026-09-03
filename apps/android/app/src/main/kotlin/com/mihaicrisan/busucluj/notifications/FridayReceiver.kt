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

/** Alarms don't survive reboot; re-arm from the mirrored enabled flag. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) NotificationService.resync(context)
    }
}
