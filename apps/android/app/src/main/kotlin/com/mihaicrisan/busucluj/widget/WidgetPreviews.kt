package com.mihaicrisan.busucluj.widget

import android.appwidget.AppWidgetManager
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.rememberAnimationsEnabled
import java.time.Instant

/** The 4×2 Station widget exactly as the launcher draws it, from [sample], scaled to [width]. Decorative. */
@Composable
fun StationWidgetPreview(
    modifier: Modifier = Modifier,
    sample: StationWidgetSample = WidgetSamples.unirii(),
    width: Dp = BusuWidget.STATION.previewSize.width,
) {
    val context = LocalContext.current
    ScaledWidget(BusuWidget.STATION.previewSize, key = sample, width, modifier) {
        StationView(sample.name, sample.rows, sample.updatedAt, widgetTap(context, AppWidgetManager.INVALID_APPWIDGET_ID, setup = false))
    }
}

/** A timetable widget of [kind] showing [sources] at [time], at [kind]'s gallery size scaled to [width]. Decorative. */
@Composable
fun BoardWidgetPreview(
    kind: BusuWidget,
    sources: List<BoardSource>,
    modifier: Modifier = Modifier,
    time: Instant = WidgetSamples.now,
    width: Dp = kind.previewSize.width,
) {
    val boardKind = requireNotNull(kind.widget.boardKind) { "$kind isn't a timetable widget" }
    ScaledWidget(kind.previewSize, key = Triple(kind, sources, time), width, modifier) {
        BoardCard(boardKind, AppWidgetManager.INVALID_APPWIDGET_ID) { rows ->
            BoardContent.Lines(sources.map { it.lineAt(time, rows) })
        }
    }
}

/** The 2×2 Terminal widget for [source] at [time]. Decorative. */
@Composable
fun TerminalWidgetPreview(
    modifier: Modifier = Modifier,
    source: BoardSource = WidgetSamples.line25,
    time: Instant = WidgetSamples.now,
    width: Dp = BusuWidget.TERMINAL.previewSize.width,
) {
    BoardWidgetPreview(BusuWidget.TERMINAL, listOf(source), modifier, time, width)
}

/** The launcher's widget corner radius (Android 12+), else 16 dp: for shadows and placeholders around a preview. */
@Composable
fun widgetCornerShape(): Shape = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    RoundedCornerShape(dimensionResource(android.R.dimen.system_app_widget_background_radius))
} else {
    RoundedCornerShape(16.dp)
}

private val ShadowRadius = 14.dp
private val ShadowOffset = DpOffset(0.dp, 10.dp)

/** How far a [widgetShadow] of [radius] at [offset] reaches past its graphic, so a reveal around it leaves it room. */
internal fun shadowBleed(radius: Dp = ShadowRadius, offset: DpOffset = ShadowOffset): Dp = radius * 2 + offset.y

/** How far a widget's [widgetShadow] reaches past it. */
internal val WidgetShadowBleed = shadowBleed()

/**
 * The shadow under every in-app graphic of a widget, card or notification: soft and
 * neutral, pushed harder in dark where the screen swallows it. A widget's by default.
 */
@Composable
internal fun Modifier.widgetShadow(
    shape: Shape = widgetCornerShape(),
    radius: Dp = ShadowRadius,
    offset: DpOffset = ShadowOffset,
): Modifier = dropShadow(
    shape = shape,
    shadow = Shadow(
        radius = radius,
        color = Color.Black,
        offset = offset,
        alpha = if (Busu.colors.isDark) 0.45f else 0.08f,
    ),
)

/**
 * [content] rendered by [GlancePreview] at its real [size], scaled to [width].
 * A placeholder of the same shape holds the spot until the widget arrives, which then fades in over it.
 */
@Composable
private fun ScaledWidget(size: DpSize, key: Any?, width: Dp, modifier: Modifier, content: @Composable () -> Unit) {
    val scale = width / size.width
    val shape = widgetCornerShape()
    val animated = rememberAnimationsEnabled()
    // the first render fades in; later ones swap in place, since GlancePreview keeps the last views until the next arrive
    val alpha = remember { Animatable(0f) }
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(arrived) {
        if (arrived) alpha.animateTo(1f, if (animated) tween(DS.Motion.QuickMillis) else tween(0))
    }
    Box(
        modifier.size(width, size.height * scale).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().background(Busu.colors.cardInterior, shape))
        GlancePreview(
            size = size,
            key = key,
            modifier = Modifier
                .onPlaced { arrived = true }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha.value
                },
            content = content,
        )
    }
}
