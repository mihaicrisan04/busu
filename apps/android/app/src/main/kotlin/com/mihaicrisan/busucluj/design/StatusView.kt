package com.mihaicrisan.busucluj.design

import android.annotation.SuppressLint
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The illustration slots for loading, empty and error states. Each renders the
 * `status_<slot>` drawable when the app ships one (monochrome vectors), and its
 * Material glyph until then — new art drops in without code changes.
 */
enum class StatusIllustration(val slot: String, pathData: String) {
    ASLEEP(
        "asleep",
        "M12.34,2.02C6.59,1.82 2,6.42 2,12c0,5.52 4.48,10 10,10 3.71,0 6.93,-2.02 8.66,-5.02C13.15,16.73 8.57,8.55 12.34,2.02z",
    ),
    NO_ARRIVALS(
        "no_arrivals",
        "M4,16c0,0.88 0.39,1.67 1,2.22V20c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-1h8v1c0,0.55 0.45,1 1,1h1c0.55,0 " +
            "1,-0.45 1,-1v-1.78c0.61,-0.55 1,-1.34 1,-2.22V6c0,-3.5 -3.58,-4 -8,-4s-8,0.5 -8,4v10zM7.5,17c-0.83,0 " +
            "-1.5,-0.67 -1.5,-1.5S6.67,14 7.5,14s1.5,0.67 1.5,1.5S8.33,17 7.5,17zM16.5,17c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67," +
            "-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM18,11H6V6h12v5z",
    ),
    NO_MATCH(
        "no_match",
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 " +
            "3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 14,7.01 14,9.5 " +
            "11.99,14 9.5,14z",
    ),
    NO_FAVORITES(
        "no_favorites",
        "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z",
    ),
    NO_TIMETABLE(
        "no_timetable",
        "M20,3h-1V1h-2v2H7V1H5v2H4c-1.1,0 -2,0.9 -2,2v16c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V5c0,-1.1 -0.9,-2 -2,-2zM20," +
            "21H4V8h16v13z",
    ),
    DAY_OFF(
        "day_off",
        "M9.31,17l2.44,-2.44L14.19,17l1.06,-1.06 -2.44,-2.44 2.44,-2.44L14.19,10l-2.44,2.44L9.31,10l-1.06,1.06 " +
            "2.44,2.44 -2.44,2.44L9.31,17zM19,3h-1L18,1h-2v2L8,3L8,1L6,1v2L5,3c-1.11,0 -1.99,0.9 -1.99,2L3,19c0,1.1 " +
            "0.89,2 2,2h14c1.1,0 2,-0.9 2,-2L21,5c0,-1.1 -0.9,-2 -2,-2zM19,19L5,19L5,8h14v11z",
    ),
    OFFLINE(
        "offline",
        "M22.99,9C19.15,5.16 13.8,3.76 8.84,4.78l2.52,2.52c3.47,-0.17 6.99,1.05 9.63,3.7l2,-2zM18.99,13c-1.29,-1.29 " +
            "-2.84,-2.13 -4.49,-2.56l3.53,3.53 0.96,-0.97zM2,3.05L5.07,6.1C3.6,6.82 2.22,7.78 1,9l1.99,2c1.24,-1.24 " +
            "2.67,-2.16 4.2,-2.77l2.24,2.24C7.81,10.89 6.27,11.73 5,13l2,2c1.35,-1.35 3.11,-2.04 4.89,-2.06l7.08,7.07 " +
            "1.26,-1.26L3.29,1.79 2,3.05zM9,17l3,3 3,-3c-1.65,-1.66 -4.34,-1.66 -6,0z",
    ),
    UPDATE(
        "update",
        "M17,1.01L7,1c-1.1,0 -1.99,0.9 -1.99,2v18c0,1.1 0.89,2 1.99,2h10c1.1,0 2,-0.9 2,-2V3c0,-1.1 -0.9,-1.99 -2,-1.99z" +
            "M17,19H7V5h10v14zM16,13h-3V8h-2v5H8l4,4 4,-4z",
    ),
    MAINTENANCE(
        "maintenance",
        "M22.7,19l-9.1,-9.1c0.9,-2.3 0.4,-5 -1.5,-6.9 -2,-2 -5,-2.4 -7.4,-1.3L9,6 6,9 1.6,4.7C0.4,7.1 0.9,10.1 2.9,12.1" +
            "c1.9,1.9 4.6,2.4 6.9,1.5l9.1,9.1c0.4,0.4 1,0.4 1.4,0l2.3,-2.3c0.5,-0.4 0.5,-1.1 0.1,-1.4z",
    ),
    ;

    val glyph: ImageVector by lazy {
        ImageVector.Builder(slot, 24.dp, 24.dp, 24f, 24f)
            .addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
            .build()
    }
}

/** The status drawable when one ships, else the slot's glyph. */
@SuppressLint("DiscouragedApi") // looked up by name so new art needs no code change
@Composable
internal fun StatusIllustration.painter(): Painter {
    val context = LocalContext.current
    val resId = remember(this) { context.resources.getIdentifier("status_$slot", "drawable", context.packageName) }
    return if (resId != 0) painterResource(resId) else rememberVectorPainter(glyph)
}

/** A call to action under a status message ("Try again"). */
class StatusAction(val title: String, val onClick: () -> Unit)

enum class StatusStyle { REGULAR, COMPACT }

/**
 * The one designed state for "nothing to show here": a stamped illustration, a
 * title, an optional message and action. [StatusStyle.COMPACT] is the inline
 * hint form (small stamp beside left-aligned text) for spots inside a list.
 * Twin of iOS `StatusView`.
 */
@Composable
fun StatusView(
    illustration: StatusIllustration,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: StatusAction? = null,
    style: StatusStyle = StatusStyle.REGULAR,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, DS.Motion.snappy()) }
    val revealed = modifier.graphicsLayer {
        alpha = reveal.value
        translationY = (1f - reveal.value) * 8.dp.toPx()
    }
    when (style) {
        StatusStyle.REGULAR -> Column(
            modifier = revealed.fillMaxWidth().padding(DS.Space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DS.Space.l),
        ) {
            StampedIllustration(illustration.painter(), 64.dp)
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DS.Space.xs),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (message != null) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (action != null) {
                FilledTonalButton(
                    onClick = action.onClick,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                ) { Text(action.title, style = MaterialTheme.typography.labelLarge) }
            }
        }

        StatusStyle.COMPACT -> Row(
            modifier = revealed
                .fillMaxWidth()
                .padding(vertical = DS.Space.s)
                .clearAndSetSemantics { contentDescription = listOfNotNull(title, message).joinToString(". ") },
            horizontalArrangement = Arrangement.spacedBy(DS.Space.card),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StampedIllustration(illustration.painter(), 28.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Tone-on-tone "metal stamp": the glyph is the surface it sits on, a touch
 * darker (light) or lighter (dark), debossed by a hairline shadow along its top
 * inner edge and a highlight along its bottom one.
 */
@Composable
fun StampedIllustration(painter: Painter, glyphSize: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(glyphSize * 1.25f).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Stamp { Image(painter, contentDescription = null, modifier = Modifier.size(glyphSize)) }
    }
}

/** The stamp's colour family: neutral greys for empty states, or a trolleybus tint (purple, green on Fridays). */
enum class StampTone { NEUTRAL, PURPLE }

/**
 * The stamp treatment for any content (images, text, shapes): only its shape
 * counts, drawn in the tone's fill with the hairline edges inside it. The
 * hairline stays 0.75dp at every size. Twin of iOS `Stamp`.
 */
@Composable
fun Stamp(modifier: Modifier = Modifier, tone: StampTone = StampTone.NEUTRAL, content: @Composable () -> Unit) {
    val colors = Busu.colors
    val fill = when (tone) {
        StampTone.NEUTRAL -> colors.stampFill
        StampTone.PURPLE -> colors.trolleybus.copy(alpha = if (colors.isDark) 0.2f else 0.16f)
    }
    val shadow = when {
        colors.isDark -> Color.Black.copy(alpha = 0.55f)
        tone == StampTone.PURPLE -> colors.trolleybus.copy(alpha = 0.32f)
        else -> Color.Black.copy(alpha = 0.14f)
    }
    val highlight = when {
        !colors.isDark -> Color.White.copy(alpha = 0.9f)
        tone == StampTone.PURPLE -> colors.trolleybus.copy(alpha = 0.34f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    Box(
        modifier.drawWithContent {
            val depth = StampDepth.toPx()
            layer(fill) { drawContent() }
            layer(shadow) { edge(depth) }
            layer(highlight) { edge(-depth) }
        },
    ) { content() }
}

private val StampDepth = 0.75.dp

/** Draws [block] into a layer that keeps only its shape, in [color]. */
private inline fun DrawScope.layer(color: Color, block: () -> Unit) = drawIntoCanvas { canvas ->
    canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { colorFilter = ColorFilter.tint(color) })
    block()
    canvas.restore()
}

/** The content minus itself nudged vertically: a hairline strip inside one edge. */
private fun ContentDrawScope.edge(cut: Float) {
    drawContent()
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { blendMode = BlendMode.DstOut })
        translate(top = cut) { this@edge.drawContent() }
        canvas.restore()
    }
}

@PreviewLightDark
@Composable
private fun StatusViewPreview() {
    BusuTheme {
        Column(Modifier.background(Busu.colors.screen)) {
            StatusView(
                illustration = StatusIllustration.OFFLINE,
                title = "Can’t reach the server",
                message = "Check your connection. I’ll keep trying.",
                action = StatusAction("Try again") {},
            )
            Box(Modifier.padding(horizontal = DS.Space.l)) {
                StatusView(
                    illustration = StatusIllustration.NO_FAVORITES,
                    title = "No favourites yet",
                    message = "Tap the star on a line to keep it here.",
                    style = StatusStyle.COMPACT,
                )
            }
        }
    }
}
