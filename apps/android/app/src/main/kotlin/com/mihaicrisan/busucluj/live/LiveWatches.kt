package com.mihaicrisan.busucluj.live

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

    /** Starts [watch], replacing any other. Call it from a user's tap: Android lets only a visible app start it. */
    fun start(context: Context, watch: LiveWatch) {
        ContextCompat.startForegroundService(context, LiveWatchService.startIntent(context, watch))
    }

    fun stop(context: Context) {
        if (_current.value == null) return
        _current.value = null
        context.startService(LiveWatchService.stopIntent(context))
    }

    /** Stops [watch] when it's the one on, otherwise starts it once [whenAllowed] lets it. */
    fun toggle(context: Context, watch: LiveWatch, whenAllowed: (() -> Unit) -> Unit) {
        if (watch.isSameAs(_current.value)) stop(context) else whenAllowed { start(context, watch) }
    }
}

/** A sheet's bell or follow action, on while its watch is the one on the lock screen. */
class LiveWatchToggle(private val current: LiveWatch?, private val onToggle: (LiveWatch) -> Unit) {
    fun isOn(watch: LiveWatch): Boolean = watch.isSameAs(current)

    fun toggle(watch: LiveWatch) = onToggle(watch)
}

/** Turning a watch on asks for notifications first, and for the live channel when it's turned off. */
@Composable
fun rememberLiveWatchToggle(): LiveWatchToggle {
    val context = LocalContext.current
    val current by LiveWatches.current.collectAsStateWithLifecycle()
    val whenAllowed = rememberNotificationGate(LiveNotification.CHANNEL_ID)
    return LiveWatchToggle(current) { LiveWatches.toggle(context, it, whenAllowed) }
}
