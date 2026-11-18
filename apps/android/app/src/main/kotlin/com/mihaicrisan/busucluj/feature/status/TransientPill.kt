package com.mihaicrisan.busucluj.feature.status

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.DS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DismissDistance = 20.dp
private const val DISMISS_VELOCITY = -1_000f

/**
 * A pill in the map's status slot that leaves on its own: tapping it, swiping it
 * up or waiting out [lifetimeMs] dismisses it. The timer holds while a finger is
 * on it. A button inside the label still gets its own taps. Twin of iOS `TransientPill`.
 */
@Composable
fun TransientPill(
    lifetimeMs: Long,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (Modifier) -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    val lifetime = remember { PillLifetime(lifetimeMs) }
    var touching by remember { mutableStateOf(false) }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(touching) {
        if (!touching) lifetime.countDown { dismiss() }
    }

    label(
        modifier
            .graphicsLayer { translationY = offset.value }
            .pointerInput(Unit) {
                // follows the finger upward (resisting downward); a tap or an upward
                // flick dismisses, anything else springs back and resumes the timer
                awaitEachGesture {
                    val down = awaitFirstDown()
                    touching = true
                    val velocity = VelocityTracker()
                    var total = Offset.Zero
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        total += change.positionChange()
                        change.consume()
                        velocity.addPosition(change.uptimeMillis, change.position)
                        scope.launch { offset.snapTo(if (total.y < 0) total.y else total.y / 4) }
                    }
                    val dismisses = releaseDismisses(
                        drag = total,
                        velocityY = velocity.calculateVelocity().y,
                        touchSlop = viewConfiguration.touchSlop,
                        dismissDistance = DismissDistance.toPx(),
                    )
                    if (dismisses) {
                        dismiss()
                    } else {
                        scope.launch { offset.animateTo(0f, DS.Motion.snappy()) }
                        touching = false
                    }
                }
            },
    )
}

/** A release dismisses after a tap, a drag up past [dismissDistance] or an upward flick. */
internal fun releaseDismisses(drag: Offset, velocityY: Float, touchSlop: Float, dismissDistance: Float): Boolean =
    drag.getDistance() < touchSlop || drag.y < -dismissDistance || velocityY < DISMISS_VELOCITY

/** A pill's time left, which a touch pauses rather than restarts. */
internal class PillLifetime(lifetimeMs: Long, private val now: () -> Long = SystemClock::uptimeMillis) {
    private var remainingMs = lifetimeMs

    /** Waits out what's left, then [onDone]; cancelled early, it keeps the rest for the next count. */
    suspend fun countDown(onDone: () -> Unit) {
        val start = now()
        try {
            delay(remainingMs)
        } catch (e: CancellationException) {
            remainingMs -= now() - start
            throw e
        }
        onDone()
    }
}
