package com.mihaicrisan.busucluj.feature.onboarding

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val RISE = 16.dp
private val BLUR = 5.dp

/**
 * The onboarding entrance: fade + small rise + a touch of blur on one spring,
 * staggered by [delayMillis]. Plays once when the page becomes active; nothing
 * loops. Blur and group alpha both render offscreen, clipped to the bounds, which
 * would cut a [shadowed] element's shadow off until the reveal lands — so those
 * skip the blur and fade per draw instead.
 */
@Composable
fun Modifier.reveal(shown: Boolean, delayMillis: Int = 0, shadowed: Boolean = false): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (!shown) return@LaunchedEffect
        delay(delayMillis.toLong())
        progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow))
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * RISE.toPx()
        if (shadowed) compositingStrategy = CompositingStrategy.ModulateAlpha
        renderEffect = if (!shadowed && p < 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val radius = (1f - p) * BLUR.toPx()
            BlurEffect(radius, radius, TileMode.Decal)
        } else {
            null
        }
    }
}
