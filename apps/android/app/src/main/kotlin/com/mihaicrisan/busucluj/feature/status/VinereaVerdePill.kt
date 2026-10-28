package com.mihaicrisan.busucluj.feature.status

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.schedules.BusuIcons
import com.mihaicrisan.busucluj.feature.settings.SettingsIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val LIFETIME_MS = 5_000L
private val DismissDistance = 20.dp
private const val DISMISS_VELOCITY = -1_000f

/**
 * The Friday announcement in the map's status slot: rides are free today. Tapping it,
 * swiping it up or waiting five seconds dismisses it; the timer holds while a finger is
 * on it. Twin of iOS `VinereaVerdePill`.
 */
@Composable
fun VinereaVerdePill(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var remaining by remember { mutableLongStateOf(LIFETIME_MS) }
    var touching by remember { mutableStateOf(false) }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(touching) {
        if (touching) return@LaunchedEffect
        val start = SystemClock.uptimeMillis()
        try {
            delay(remaining)
            onDismiss()
        } catch (e: CancellationException) {
            remaining -= SystemClock.uptimeMillis() - start
            throw e
        }
    }

    VinereaVerdePillLabel(
        modifier = modifier
            .graphicsLayer { translationY = offset.value }
            .pointerInput(onDismiss) {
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
                    val tapped = total.getDistance() < viewConfiguration.touchSlop
                    if (tapped || total.y < -DismissDistance.toPx() || velocity.calculateVelocity().y < DISMISS_VELOCITY) {
                        onDismiss()
                    } else {
                        scope.launch { offset.animateTo(0f, DS.Motion.snappy()) }
                        touching = false
                    }
                }
            },
        onDismiss = onDismiss,
    )
}

/** The pill itself: the same flat card as [LiveStatusPill], with a close glyph. The whole pill is the tap target. */
@Composable
fun VinereaVerdePillLabel(modifier: Modifier = Modifier, onDismiss: () -> Unit = {}) {
    val close = stringResource(R.string.sheet_close)
    Row(
        modifier = modifier
            .background(Busu.colors.cardInterior, StatusPillShape)
            .border(1.dp, Busu.colors.cardBorder, StatusPillShape)
            .padding(start = DS.Space.card, top = DS.Space.s, bottom = DS.Space.s)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                liveRegion = LiveRegionMode.Polite
                onClick(label = close) {
                    onDismiss()
                    true
                }
            },
        horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SettingsIcons.Leaf, null, Modifier.size(16.dp), tint = Busu.colors.vinereaVerde)
        Column(Modifier.weight(1f, fill = false)) {
            Text(
                stringResource(R.string.settings_vinerea_verde_row),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.map_vinerea_verde_detail),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
            Icon(BusuIcons.Close, close, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
