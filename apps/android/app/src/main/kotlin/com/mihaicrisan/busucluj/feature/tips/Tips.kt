package com.mihaicrisan.busucluj.feature.tips

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.TipBesideWidth
import com.mihaicrisan.busucluj.design.TipBubble
import com.mihaicrisan.busucluj.design.TipMaxWidth
import com.mihaicrisan.busucluj.design.TipTail
import com.mihaicrisan.busucluj.design.origin

/** Something is drawn over the map (Settings, a paywall, What's New, an alert): its tips stay down. */
val LocalTipsCovered = compositionLocalOf { false }

private val AppTip.title: Int
    get() = when (this) {
        AppTip.POSITION_AGE -> R.string.tip_position_age_title
        AppTip.DIRECTION -> R.string.tip_direction_title
        AppTip.FAVORITE -> R.string.tip_favorite_title
        AppTip.STATIONS -> R.string.tip_stations_title
        AppTip.WIDGET -> R.string.tip_widget_title
        AppTip.LOCK_SCREEN -> R.string.tip_lock_screen_title
    }

private val AppTip.message: Int?
    get() = when (this) {
        AppTip.POSITION_AGE -> R.string.tip_position_age_message
        AppTip.DIRECTION -> R.string.tip_direction_message
        AppTip.FAVORITE -> null
        AppTip.STATIONS -> R.string.tip_stations_message
        AppTip.WIDGET -> R.string.tip_widget_message
        AppTip.LOCK_SCREEN -> R.string.tip_lock_screen_message
    }

@Composable
private fun AppTipBubble(tip: AppTip, modifier: Modifier = Modifier, tail: TipTail? = null, tailShift: Dp = 0.dp) {
    TipBubble(
        title = stringResource(tip.title),
        message = tip.message?.let { stringResource(it) },
        onClick = { TipStore.close(tip, tapped = true) },
        modifier = modifier,
        tail = tail,
        tailShift = tailShift,
    )
}

/**
 * Asks for [tip] while [active] and nothing covers the map; true while it is up.
 * Going inactive, covered or off the screen takes it down, for good once it was read.
 */
@Composable
fun rememberTipShowing(tip: AppTip, active: Boolean): Boolean {
    val active = active && !LocalTipsCovered.current
    val session by TipStore.session.collectAsStateWithLifecycle()
    val state by TipStore.state.collectAsStateWithLifecycle()
    LaunchedEffect(tip, active, session, state) { if (active) TipStore.claim(tip) }
    DisposableEffect(tip, active) { onDispose { if (active) TipStore.close(tip) } }
    return active && session.showing == tip
}

/** Which of a line's timetable buttons this visit teaches: see [TipRules.lineActionTip]. */
@Composable
fun rememberLineActionTip(hasSwap: Boolean): AppTip {
    val session by TipStore.session.collectAsStateWithLifecycle()
    return TipRules.lineActionTip(hasSwap, session)
}

/** [tip] in the layout while [active], growing in and out of its place with its [padding]. */
@Composable
fun InlineTip(tip: AppTip, modifier: Modifier = Modifier, active: Boolean = true, padding: PaddingValues = PaddingValues()) {
    AnimatedVisibility(
        visible = rememberTipShowing(tip, active),
        modifier = modifier,
        enter = fadeIn(DS.Motion.fade()) + expandVertically(DS.Motion.snappy()),
        exit = fadeOut(DS.Motion.fade()) + shrinkVertically(DS.Motion.snappy()),
    ) {
        AppTipBubble(tip, Modifier.padding(padding).fillMaxWidth())
    }
}

/** A tip on a map marker: whether it is up, and whether it has been this marker's life (and so holds its room). */
data class MarkerTipState(val showing: Boolean, val appeared: Boolean)

/** Asks for [tip] while [active], as [rememberTipShowing] does, remembering once it has been up. */
@Composable
fun rememberMarkerTip(tip: AppTip, active: Boolean): MarkerTipState {
    val showing = rememberTipShowing(tip, active)
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(showing) { if (showing) appeared = true }
    return MarkerTipState(showing, appeared || showing)
}

/**
 * [tip] floating on a map marker, its [tail] pointing at it, once [state] has been up. Closed, it keeps
 * its room, empty and letting taps through, so the marker it rides on never shifts.
 */
@Composable
fun MarkerTip(tip: AppTip, state: MarkerTipState, tail: TipTail, modifier: Modifier = Modifier, tailShift: Dp = 0.dp) {
    if (!state.appeared) return
    var room by remember { mutableStateOf(IntSize.Zero) }
    val shown by animateFloatAsState(if (state.showing) 1f else 0f, DS.Motion.fade(), label = "marker tip")
    if (state.showing || shown > 0f) {
        AppTipBubble(
            tip = tip,
            modifier = modifier
                .widthIn(max = TipMaxWidth)
                .onSizeChanged { room = it }
                .graphicsLayer {
                    alpha = shown
                    scaleX = APPEAR_SCALE + (1 - APPEAR_SCALE) * shown
                    scaleY = scaleX
                    transformOrigin = tail.origin()
                },
            tail = tail,
            tailShift = tailShift,
        )
    } else {
        Spacer(modifier.size(with(LocalDensity.current) { room.toSize().toDpSize() }))
    }
}

/** Where a [TipAnchor]'s tip floats: under what it explains, or beside it on its start side. */
enum class TipPlacement { BELOW, BESIDE }

/**
 * [content] with [tip] floating next to it in [placement], while [active] and while [content] is wholly
 * on screen: scrolled, dragged or covered away, the tip goes down as [rememberTipShowing] says.
 */
@Composable
fun TipAnchor(
    tip: AppTip,
    modifier: Modifier = Modifier,
    placement: TipPlacement = TipPlacement.BELOW,
    active: Boolean = true,
    content: @Composable () -> Unit,
) {
    var onScreen by remember { mutableStateOf(false) }
    val showing = rememberTipShowing(tip, active && onScreen)
    Box(modifier.onGloballyPositioned { onScreen = it.isWhollyInWindow() }) {
        content()
        if (showing) TipPopup(tip, placement)
    }
}

@Composable
private fun TipPopup(tip: AppTip, placement: TipPlacement) {
    val density = LocalDensity.current
    var tailShift by remember { mutableIntStateOf(0) }
    val provider = remember(density, placement) {
        TipPositionProvider(
            placement = placement,
            gutter = with(density) { DS.Space.l.roundToPx() },
            gap = with(density) { DS.Space.xs.roundToPx() },
            onTailShift = { tailShift = it },
        )
    }
    val tail = if (placement == TipPlacement.BELOW) TipTail.TOP else TipTail.END
    Popup(popupPositionProvider = provider, properties = PopupProperties(focusable = false)) {
        val appeared = remember { MutableTransitionState(false).apply { targetState = true } }
        AnimatedVisibility(
            visibleState = appeared,
            enter = fadeIn(DS.Motion.fade()) + scaleIn(DS.Motion.snappy(), APPEAR_SCALE, tail.origin()),
        ) {
            AppTipBubble(
                tip = tip,
                modifier = if (placement == TipPlacement.BESIDE) Modifier.width(TipBesideWidth) else Modifier.widthIn(max = TipMaxWidth),
                tail = tail,
                tailShift = with(density) { tailShift.toDp() },
            )
        }
    }
}

/**
 * Under the anchor, centred on it as far as the window's gutters allow, and reporting how far its tail
 * shifts off its middle; or beside it on its start side, centred on it.
 */
private class TipPositionProvider(
    private val placement: TipPlacement,
    private val gutter: Int,
    private val gap: Int,
    private val onTailShift: (Int) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = when (placement) {
        TipPlacement.BELOW -> {
            val maxX = (windowSize.width - gutter - popupContentSize.width).coerceAtLeast(gutter)
            val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(gutter, maxX)
            onTailShift(anchorBounds.center.x - (x + popupContentSize.width / 2))
            IntOffset(x, anchorBounds.bottom + gap)
        }
        TipPlacement.BESIDE -> {
            val x = if (layoutDirection == LayoutDirection.Ltr) {
                anchorBounds.left - gap - popupContentSize.width
            } else {
                anchorBounds.right + gap
            }
            IntOffset(x, anchorBounds.center.y - popupContentSize.height / 2)
        }
    }
}

private fun LayoutCoordinates.isWhollyInWindow(): Boolean {
    if (!isAttached) return false
    val visible = boundsInWindow()
    return visible.width >= size.width - 1 && visible.height >= size.height - 1
}

private const val APPEAR_SCALE = 0.9f
