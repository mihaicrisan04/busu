package com.mihaicrisan.busucluj.feature.status

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.LiveStatusState
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import com.mihaicrisan.busucluj.live.LiveWatch
import com.mihaicrisan.busucluj.live.LiveWatches
import kotlinx.coroutines.delay
import java.time.Instant

/** Re-check this often so Friday service hours start without a status change. */
private const val ANNOUNCEMENT_CHECK_MS = 15_000L

internal sealed interface SlotContent {
    data object Empty : SlotContent
    data class LockScreen(val station: LiveWatch.Station) : SlotContent
    data object VinereaVerde : SlotContent
    data class Live(val state: LiveStatusState) : SlotContent
}

/** A station just put on the lock screen goes first, then Friday's pill, then a status that isn't running. */
internal fun slotContent(lockScreen: LiveWatch.Station?, announcing: Boolean, state: LiveStatusState): SlotContent = when {
    lockScreen != null -> SlotContent.LockScreen(lockScreen)
    announcing -> SlotContent.VinereaVerde
    state.status != LiveStatus.RUNNING -> SlotContent.Live(state)
    else -> SlotContent.Empty
}

/**
 * The map's top-centre pill slot, between the settings button and the compass column:
 * the live status while it isn't running, empty while buses run — except on a Friday's
 * first map visit, when the Vinerea Verde pill takes it once the live status clears.
 * A station just put on the lock screen goes before all of them. Twin of iOS `MapStatusSlot`.
 */
@Composable
fun MapStatusSlot(state: LiveStatusState, isMapVisible: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val announcing by VinereaVerdeAnnouncement.isShowing.collectAsStateWithLifecycle()
    val requested by VinereaVerdeAnnouncement.isRequested.collectAsStateWithLifecycle()
    val lockScreen by LockScreenAnnouncement.shown.collectAsStateWithLifecycle(null)
    LaunchedEffect(state.status, isMapVisible, requested) {
        while (true) {
            VinereaVerdeAnnouncement.update(context, Instant.now(), state.status, isMapVisible)
            delay(ANNOUNCEMENT_CHECK_MS)
        }
    }

    val content = slotContent(lockScreen, announcing, state)
    val slides = rememberAnimationsEnabled()
    AnimatedContent(
        targetState = content,
        modifier = modifier,
        transitionSpec = {
            if (slides) {
                (fadeIn(DS.Motion.fade()) + slideInVertically(DS.Motion.snappy()) { -it / 2 }) togetherWith
                    (fadeOut(DS.Motion.fade()) + slideOutVertically(DS.Motion.snappy()) { -it / 2 })
            } else {
                fadeIn(DS.Motion.fade()) togetherWith fadeOut(DS.Motion.fade())
            }
        },
        contentAlignment = Alignment.TopCenter,
        contentKey = { (it as? SlotContent.Live)?.state?.status ?: it },
        label = "map-status",
    ) { target ->
        when (target) {
            SlotContent.Empty -> Unit
            is SlotContent.LockScreen -> LockScreenPill(
                stationName = target.station.stopName,
                onTurnOff = {
                    LiveWatches.stop(context)
                    LockScreenAnnouncement.dismiss(target.station)
                },
                onDismiss = { LockScreenAnnouncement.dismiss(target.station) },
            )
            SlotContent.VinereaVerde -> VinereaVerdePill(onDismiss = VinereaVerdeAnnouncement::dismiss)
            is SlotContent.Live -> LiveStatusPill(target.state)
        }
    }
}
