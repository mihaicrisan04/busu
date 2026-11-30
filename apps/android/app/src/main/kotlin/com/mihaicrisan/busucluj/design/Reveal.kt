package com.mihaicrisan.busucluj.design

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.delay

private val RISE = 16.dp
private val BLUR = 5.dp

/**
 * The entrance of onboarding and the gift pages: fade + small rise + a touch of blur on one spring,
 * staggered by [delayMillis]. Plays once when the page becomes active; nothing
 * loops. With animations removed it's a plain fade, no rise or blur. The fade
 * and blur render offscreen, clipped to the layer, so a visual that draws past
 * its bounds (a shadow) passes that overhang as [bleed].
 */
@Composable
fun Modifier.reveal(shown: Boolean, delayMillis: Int = 0, bleed: Dp = 0.dp): Modifier {
    val animations = rememberAnimationsEnabled()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        if (animations) {
            delay(delayMillis.toLong())
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
        } else {
            progress.animateTo(1f, DS.Motion.fade())
        }
    }
    return bleedOut(bleed)
        .graphicsLayer {
            val p = progress.value
            alpha = p
            if (!animations) return@graphicsLayer
            translationY = (1f - p) * RISE.toPx()
            renderEffect = if (p < 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val radius = (1f - p) * BLUR.toPx()
                BlurEffect(radius, radius, TileMode.Decal)
            } else {
                null
            }
        }
        .padding(bleed)
}

/** Grows what follows by [bleed] on every side while the layout keeps the original size and position. */
private fun Modifier.bleedOut(bleed: Dp): Modifier = layout { measurable, constraints ->
    val px = bleed.roundToPx()
    val placeable = measurable.measure(constraints.offset(2 * px, 2 * px))
    layout(placeable.width - 2 * px, placeable.height - 2 * px) { placeable.place(-px, -px) }
}
