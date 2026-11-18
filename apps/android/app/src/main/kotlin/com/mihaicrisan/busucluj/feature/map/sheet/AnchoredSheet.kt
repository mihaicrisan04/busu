package com.mihaicrisan.busucluj.feature.map.sheet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The three resting heights, mirroring the iOS detents (peek / medium / large). */
enum class SheetAnchor { Peek, Half, Full }

/**
 * The route sheet's peek until it has measured its own (header plus the "Buy a
 * ticket" tiles when they are on): iOS's low detent.
 */
val RouteSheetPeekHeight = 220.dp

/** A station's peek: its compact header, iOS's pill. */
val StationPeekHeight = CompactHeaderHeight

@Stable
class AnchoredSheetState internal constructor(initialAnchor: SheetAnchor) : SheetRise {
    internal val draggable = AnchoredDraggableState(initialAnchor)

    val currentAnchor: SheetAnchor get() = draggable.settledValue

    override val rise: Float
        get() = riseAt(draggable.offset)

    override val settlingTo: Float?
        get() = if (draggable.isAnimationRunning) riseAt(draggable.anchors.positionOf(draggable.targetValue)) else null

    private fun riseAt(offset: Float): Float {
        val rise = draggable.anchors.positionOf(SheetAnchor.Peek) - offset
        return if (rise.isNaN()) Float.POSITIVE_INFINITY else rise
    }

    suspend fun moveTo(anchor: SheetAnchor) {
        draggable.animateTo(anchor)
    }

    suspend fun snapTo(anchor: SheetAnchor) {
        draggable.snapTo(anchor)
    }
}

/**
 * How far a sheet stands above its peek, in px: what fades and toolbars key
 * off instead of the anchor, so they track the drag. Changes every drag frame,
 * so read it in layout or draw, or through [progress].
 */
@Stable
interface SheetRise {
    val rise: Float

    /** The [rise] a running settle (a release, a programmatic move) ends at;
     *  null while dragging or at rest. */
    val settlingTo: Float?

    /** No peek to rise from: a sheet that is always fully open. */
    object Open : SheetRise {
        override val rise = Float.POSITIVE_INFINITY
        override val settlingTo: Float? = null
    }
}

/**
 * The rise through [range], as 0…1. Drag frames apply as they come; a settle
 * animates on its own curve, so a change that lives near the peek doesn't
 * snap in the last frame: late on the way down, early on the way up.
 */
@Composable
fun SheetRise.progress(range: ClosedRange<Dp>): State<Float> {
    val density = LocalDensity.current
    val start = with(density) { range.start.toPx() }
    val end = with(density) { range.endInclusive.toPx() }
    fun at(rise: Float) = ((rise - start) / (end - start)).coerceIn(0f, 1f)
    val progress = remember(this) { Animatable(at(rise)) }
    LaunchedEffect(this, start, end) {
        var settle: Job? = null
        snapshotFlow { settlingTo to rise }.collect { (target, rise) ->
            val goal = at(target ?: rise)
            // a settle that has already reached its anchor finishes its curve
            if (settle?.isActive == true && progress.targetValue == goal) return@collect
            settle?.cancel()
            if (target == null) {
                progress.snapTo(goal)
            } else {
                val spec = if (goal < progress.value) SettleDown else SettleUp
                settle = launch { progress.animateTo(goal, spec) }
            }
        }
    }
    return progress.asState()
}

private val SettleDown = tween<Float>(450, easing = FastOutLinearInEasing)
private val SettleUp = tween<Float>(350, easing = LinearOutSlowInEasing)

@Composable
fun rememberAnchoredSheetState(initialAnchor: SheetAnchor = SheetAnchor.Half): AnchoredSheetState =
    remember { AnchoredSheetState(initialAnchor) }

/**
 * Bottom sheet that rests at one of three heights and leaves everything behind it
 * live: no scrim, no modal window, and the sheet's own bounds are only ever the
 * visible panel, so taps and drags outside it reach the map underneath — the
 * Compose equivalent of `presentationBackgroundInteraction(.enabled(upThrough:))`.
 * There is no dismiss anchor either: [SheetAnchor.Peek] is the floor, so the sheet
 * can only be closed by its own close button.
 *
 * Host it in a full-size `Box` above the map, and wrap it in an `AnimatedVisibility`
 * with a vertical slide for the present/dismiss transition.
 */
@Composable
fun AnchoredSheet(
    state: AnchoredSheetState,
    modifier: Modifier = Modifier,
    peekHeight: Dp = 220.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density).toFloat()
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val height = constraints.maxHeight.toFloat()
        val peekPx = with(density) { peekHeight.toPx() }
        val anchors = remember(height, peekPx, topInset) {
            DraggableAnchors {
                SheetAnchor.Peek at (height - peekPx).coerceAtLeast(topInset)
                SheetAnchor.Half at (height / 2f).coerceAtLeast(topInset)
                SheetAnchor.Full at topInset
            }
        }
        // anchors must exist before the first measure pass reads the offset below
        SideEffect { state.draggable.updateAnchors(anchors, state.draggable.targetValue) }

        val nestedScroll = remember(state) { sheetNestedScroll(state.draggable) }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // sized in the layout phase, so a drag re-lays out without ever
                // recomposing — and the content's viewport is the *visible* sheet,
                // which keeps its tail scrollable at every anchor
                .layout { measurable, constraints ->
                    val offset = state.draggable.offset
                        .takeUnless { it.isNaN() }
                        ?: anchors.positionOf(state.draggable.targetValue)
                    val visible = (constraints.maxHeight - offset)
                        .roundToInt()
                        .coerceIn(0, constraints.maxHeight)
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = visible, maxHeight = visible),
                    )
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .shadow(SheetElevation, SheetShape)
                .background(Busu.colors.screen, SheetShape)
                .clip(SheetShape)
                .nestedScroll(nestedScroll)
                .anchoredDraggable(
                    state = state.draggable,
                    orientation = Orientation.Vertical,
                    flingBehavior = AnchoredDraggableDefaults.flingBehavior(state.draggable),
                ),
        ) {
            Column(Modifier.fillMaxSize(), content = content)
            // overlaid rather than stacked, so the header sits as close to the
            // corner as the close button's concentric inset asks
            DragHandle(Modifier.align(Alignment.TopCenter))
        }
    }
}

/** Material 3's drag handle: 32 × 4dp in onSurfaceVariant at 40%. */
@Composable
private fun DragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 5.dp)
            .size(width = 32.dp, height = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
    )
}

/**
 * Hands scrolling over between the sheet and the list inside it: dragging up feeds
 * the sheet first until it is fully open, dragging down moves the list until it
 * hits the top and only then lowers the sheet.
 */
private fun sheetNestedScroll(
    state: AnchoredDraggableState<SheetAnchor>,
): NestedScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val delta = available.y
        return if (delta < 0f && source == NestedScrollSource.UserInput) {
            Offset(0f, state.dispatchRawDelta(delta))
        } else {
            Offset.Zero
        }
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (source == NestedScrollSource.UserInput) {
        Offset(0f, state.dispatchRawDelta(available.y))
    } else {
        Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val velocity = available.y
        return if (velocity < 0f && state.offset > state.anchors.minPosition()) {
            state.flingSettle(velocity)
            available
        } else {
            Velocity.Zero
        }
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        state.flingSettle(available.y)
        return available
    }
}

/** Snap to the anchor the fling points at. The velocity overload of `settle`
 *  throws on states built without thresholds, so pick the target explicitly. */
private suspend fun AnchoredDraggableState<SheetAnchor>.flingSettle(velocity: Float) {
    val target = when {
        velocity < -SETTLE_VELOCITY_PX -> anchors.closestAnchor(offset, searchUpwards = false)
        velocity > SETTLE_VELOCITY_PX -> anchors.closestAnchor(offset, searchUpwards = true)
        else -> anchors.closestAnchor(offset)
    } ?: return
    animateTo(target)
}

private const val SETTLE_VELOCITY_PX = 300f

private val SheetShape = RoundedCornerShape(topStart = SheetCornerRadius, topEnd = SheetCornerRadius)
private val SheetElevation = 12.dp

@PreviewLightDark
@Composable
private fun AnchoredSheetPreview() {
    BusuTheme {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant)) {
            AnchoredSheet(state = rememberAnchoredSheetState()) {
                RouteSheet(
                    selection = previewSelection,
                    presentation = RoutePresentation.Map,
                    bundle = previewBundle,
                    route = null,
                    vehicle = previewVehicle,
                    directionStops = mapOf(0 to previewStops),
                    stopRoutes = previewStopRoutes,
                    schedule = previewSchedule,
                    isLoading = false,
                    isFavorite = false,
                    initialDirection = 0,
                    onToggleFavorite = {},
                    onClose = {},
                    onSelectConnectingRoute = {},
                    onSelectStop = {},
                    onDirectionChange = {},
                )
            }
        }
    }
}
