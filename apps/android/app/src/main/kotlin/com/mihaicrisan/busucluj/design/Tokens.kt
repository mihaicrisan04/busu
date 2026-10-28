package com.mihaicrisan.busucluj.design

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Design tokens — spacing, corner radii and motion as named values, mirroring
 * `DS` in `apps/ios/Sources/Extensions/DesignSystem.swift`. Colours live in
 * [TransitPalette] / [BusuColors]; type and shapes in `Theme.kt`.
 */
object DS {
    /** Spacing scale, in dp — paddings and stack spacing. */
    object Space {
        val xs = 4.dp
        val s = 8.dp
        val m = 12.dp

        /** Card interior padding; also the common section/stack spacing. */
        val card = 14.dp

        /** Between cards and major sections. */
        val l = 16.dp

        /** Generous vertical breathing room (e.g. empty-state padding). */
        val xl = 24.dp
    }

    /** Corner radii, in dp. */
    object Radii {
        /** Info pills and inset chips. */
        val pill = 8.dp

        /** Route / line number badge, dial key. */
        val badge = 14.dp

        /** Card interior surface. */
        val card = 17.dp

        /** Card outer frame. */
        val cardFrame = 21.dp
    }

    /** Standard animations — entrances and state changes only, never looping. */
    object Motion {
        /** Press / tap feedback. */
        const val QuickMillis = 200

        /** Reveals and content swaps. */
        const val StandardMillis = 300

        /** The default transition — snappy spring, barely any bounce. */
        fun <T> snappy(): FiniteAnimationSpec<T> =
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

        /** Plain fade, for reduced-motion fallbacks and cross-fades. */
        fun <T> fade(): FiniteAnimationSpec<T> = tween(StandardMillis)
    }
}

/** System "remove animations" (animator scale 0) skips decorative motion; reveals collapse to fades. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
}
