package com.mihaicrisan.busucluj.live

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.notifications.NotificationAccess
import com.mihaicrisan.busucluj.notifications.notificationAccess
import com.mihaicrisan.busucluj.notifications.rememberNotificationGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The one watch on the lock screen: what the sheets show as on, and how they start or stop it. */
object LiveWatches {
    private val _current = MutableStateFlow<LiveWatch?>(null)
    val current: StateFlow<LiveWatch?> = _current.asStateFlow()

    /** Set by [LiveWatchService] as watches start and end. */
    internal fun shown(watch: LiveWatch?) {
        _current.value = watch
    }

    /** Starts [watch], replacing any other. Call it while the app is visible: Android lets only a visible app start it. */
    fun start(context: Context, watch: LiveWatch) {
        ContextCompat.startForegroundService(context, LiveWatchService.startIntent(context, watch))
    }

    fun stop(context: Context) {
        if (_current.value == null) return
        _current.value = null
        context.startService(LiveWatchService.stopIntent(context))
    }

    /**
     * Puts [station] on the lock screen as it opens, when [enabled] in Settings,
     * Busu+ is [entitled] and notifications are already allowed: it never asks,
     * and never shows the paywall. Answers whether it started.
     */
    fun startOnOpen(context: Context, station: LiveWatch.Station, enabled: Boolean, entitled: Boolean): Boolean {
        val access = context.notificationAccess(LiveNotification.CHANNEL_ID)
        if (!startsOnOpen(enabled, entitled, access, _current.value, station)) return false
        return try {
            start(context, station)
            true
        } catch (_: IllegalStateException) {
            // the app went to the background between the screen opening and this start
            false
        }
    }

    /** Stops [watch] when it's the one on, otherwise starts it once [whenAllowed] lets it. */
    fun toggle(context: Context, watch: LiveWatch, whenAllowed: (() -> Unit) -> Unit) {
        if (watch.isSameAs(_current.value)) stop(context) else whenAllowed { start(context, watch) }
    }
}

/**
 * Whether opening [station] puts it on the lock screen: on in Settings, Busu+
 * on (the gift or a purchase), allowed without a prompt, not already there, and
 * never in place of a followed bus. Another watched station gives way.
 */
internal fun startsOnOpen(
    enabled: Boolean,
    entitled: Boolean,
    access: NotificationAccess,
    current: LiveWatch?,
    station: LiveWatch.Station,
): Boolean = enabled && entitled && access == NotificationAccess.ALLOWED && current !is LiveWatch.Bus && !station.isSameAs(current)

/**
 * Whether starting a watch needs Busu+ right now (after the gift, without a
 * purchase), and where a tap on that watch goes then. The app provides it;
 * previews keep the unlocked default.
 */
class LiveLock(val isLocked: Boolean, val openPaywall: (LiveWatch) -> Unit)

val LocalLiveLock = compositionLocalOf { LiveLock(isLocked = false, openPaywall = {}) }

/**
 * A sheet's bell or follow action, on while its watch is the one on the lock
 * screen. One that [needsPlus] wears a Busu+ tag and opens the paywall instead.
 */
class LiveWatchToggle(
    private val current: LiveWatch?,
    private val lock: LiveLock,
    private val onToggle: (LiveWatch) -> Unit,
) {
    fun isOn(watch: LiveWatch): Boolean = watch.isSameAs(current)

    /** Stopping stays free; starting needs Busu+ while [LiveLock.isLocked]. */
    fun needsPlus(watch: LiveWatch): Boolean = lock.isLocked && !isOn(watch)

    fun toggle(watch: LiveWatch) = if (needsPlus(watch)) lock.openPaywall(watch) else onToggle(watch)
}

/** Turning a watch on asks for notifications first, and for the live channel when it's turned off. */
@Composable
fun rememberLiveWatchToggle(): LiveWatchToggle {
    val context = LocalContext.current
    val current by LiveWatches.current.collectAsStateWithLifecycle()
    val whenAllowed = rememberNotificationGate(LiveNotification.CHANNEL_ID)
    return LiveWatchToggle(current, LocalLiveLock.current) { LiveWatches.toggle(context, it, whenAllowed) }
}
