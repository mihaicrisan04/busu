package com.mihaicrisan.busucluj.feature.whatsnew

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Nunito
import com.mihaicrisan.busucluj.design.Stamp
import com.mihaicrisan.busucluj.design.StampTone
import kotlinx.serialization.Serializable

/**
 * The stamps the default hero draws. A release can pin one through its
 * `highlights.hero` id; otherwise [WhatsNewTuning.stamp] picks. A custom hero
 * adds its id to `WHATS_NEW_HEROES`, a case here and its drawing (plus the iOS
 * twin); unknown ids fall back, so a hero missing on one platform never breaks the sheet.
 */
@Serializable
enum class WhatsNewStamp(val id: String) {
    BUS("bus"),
    POSTAGE("postage"),
    SEAL("seal"),
    TICKET("ticket"),
    ;

    companion object {
        /** The stamp a release names, or [fallback] when it names none this build knows. */
        fun of(id: String?, fallback: WhatsNewStamp) = entries.firstOrNull { it.id == id } ?: fallback
    }
}

/**
 * A big stamp in the empty states' style that carries the version as live
 * text, so a release needs no new art. Laid out on the same 1024-unit canvas as
 * the signage art. Twin of iOS `StampHero`.
 */
@Composable
fun StampHero(stamp: WhatsNewStamp, label: String?, size: Dp, tone: StampTone, modifier: Modifier = Modifier) {
    val bus = painterResource(R.drawable.whatsnew_bus)
    val measurer = rememberTextMeasurer()
    val ring = "${stringResource(R.string.whats_new)} · Busu Cluj · ".uppercase()
    Stamp(modifier.size(size).clearAndSetSemantics {}, tone) {
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            val hero = Hero(this, measurer, label)
            when (stamp) {
                WhatsNewStamp.BUS -> hero.bus(bus)
                WhatsNewStamp.POSTAGE -> hero.postage(bus)
                WhatsNewStamp.SEAL -> hero.seal(ring)
                WhatsNewStamp.TICKET -> hero.ticket()
            }
        }
    }
}

/** One draw of a hero: [u] is one unit of the 1024 canvas, in pixels. */
private class Hero(val scope: DrawScope, val measurer: TextMeasurer, val label: String?) {
    val u = scope.size.width / 1024f

    /** The signage bus with the version on its windscreen. */
    fun bus(bus: Painter) = with(scope) {
        with(bus) { draw(size) }
        badge(fontSize = 250f, width = 520f, center = point(512f, 485f))
    }

    /** A perforated postage stamp: a small bus over a big version. */
    fun postage(bus: Painter) = with(scope) {
        val outer = rect(170f, 90f, 684f, 844f)
        val holes = Path().apply {
            perforations(outer, step = 76 * u).forEach { addOval(Rect(it, 26 * u)) }
        }
        val frame = Path.combine(PathOperation.Difference, Path().apply { addRect(outer) }, holes)
        drawPath(Path.combine(PathOperation.Difference, frame, Path().apply { addRect(rect(236f, 156f, 552f, 712f)) }), Color.Black)
        val busSide = (if (label == null) 480f else 360f) * u
        val busCenter = point(512f, if (label == null) 512f else 382f)
        translate(busCenter.x - busSide / 2, busCenter.y - busSide / 2) { with(bus) { draw(Size(busSide, busSide)) } }
        if (label != null) badge(fontSize = 300f, width = 500f, center = point(512f, 687f))
    }

    /** A round rubber stamp, set a little crooked, the words running around the ring. */
    fun seal(ring: String) = with(scope) {
        rotate(-10f) {
            drawCircle(Color.Black, radius = 425 * u, style = Stroke(50 * u))
            drawCircle(Color.Black, radius = 239 * u, style = Stroke(22 * u))
            val style = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = (74 * u).toSp())
            ring.forEachIndexed { index, character ->
                val layout = measurer.measure(character.toString(), style)
                rotate(index * 360f / ring.length) {
                    drawText(layout, Color.Black, Offset(center.x - layout.size.width / 2f, center.y - 318 * u - layout.size.height / 2f))
                }
            }
            badge(fontSize = 230f, width = 400f, center = center)
        }
    }

    /** A bus ticket with the version punched out of it. */
    fun ticket() = with(scope) {
        rotate(-6f) {
            val cuts = Path().apply {
                listOf(112f, 912f).forEach { addOval(Rect(point(it, 512f), 50 * u)) }
                for (y in 318..714 step 44) addOval(Rect(point(682f, y.toFloat()), 11 * u))
            }
            val card = Path().apply { addRoundRect(RoundRect(rect(112f, 272f, 800f, 480f), CornerRadius(40 * u))) }
            drawPath(Path.combine(PathOperation.Difference, card, cuts), Color.Black)
            badge(fontSize = 250f, width = 480f, center = point(397f, 512f), blendMode = BlendMode.DstOut)
            glyph(Sparkle, SparkleBounds, center = point(809f, 512f), side = 110 * u, blendMode = BlendMode.DstOut)
        }
    }

    /** The version, shrunk to fit [width] units, or sparkles when the tuning hides it. */
    private fun DrawScope.badge(fontSize: Float, width: Float, center: Offset, blendMode: BlendMode = BlendMode.SrcOver) {
        if (label == null) {
            glyph(Sparkles, SparklesBounds, center, side = fontSize * 0.75f * u, blendMode = blendMode)
            return
        }
        fun measure(scale: Float) = measurer.measure(
            label,
            TextStyle(fontFamily = Nunito, fontWeight = FontWeight.ExtraBold, fontSize = (fontSize * u * scale).toSp()),
            softWrap = false,
            maxLines = 1,
        )
        val full = measure(1f)
        val layout = if (full.size.width <= width * u) full else measure((width * u / full.size.width).coerceAtLeast(0.4f))
        drawText(
            layout,
            Color.Black,
            Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
            blendMode = blendMode,
        )
    }

    private fun DrawScope.glyph(path: Path, bounds: Rect, center: Offset, side: Float, blendMode: BlendMode) {
        val factor = side / maxOf(bounds.width, bounds.height)
        translate(center.x - bounds.center.x, center.y - bounds.center.y) {
            scale(factor, pivot = bounds.center) { drawPath(path, Color.Black, blendMode = blendMode) }
        }
    }

    private fun point(x: Float, y: Float) = Offset(x * u, y * u)

    private fun rect(x: Float, y: Float, width: Float, height: Float) = Rect(x * u, y * u, (x + width) * u, (y + height) * u)

    /** Hole centres evenly spaced along each edge of [rect]. */
    private fun perforations(rect: Rect, step: Float): List<Offset> {
        fun along(length: Float): List<Float> {
            val count = (length / step).toInt()
            val inset = (length - (count - 1) * step) / 2
            return List(count) { inset + it * step }
        }
        return along(rect.width).flatMap { listOf(Offset(rect.left + it, rect.top), Offset(rect.left + it, rect.bottom)) } +
            along(rect.height).flatMap { listOf(Offset(rect.left, rect.top + it), Offset(rect.right, rect.top + it)) }
    }
}

/** The bus art's big four-point sparkle, in its own 1024 coordinates. */
private val Sparkle = PathParser()
    .parsePathString("M790,50C801,115 822,136 887,147C822,158 801,179 790,244C779,179 758,158 693,147C758,136 779,115 790,50Z")
    .toPath()
private val SparkleBounds = Rect(693f, 50f, 887f, 244f)

/** The "new" icon's sparkles, on a 24 grid. */
private val Sparkles = PathParser().parsePathString(WhatsNewIcons.SPARKLES).toPath().apply { fillType = PathFillType.NonZero }
private val SparklesBounds = Rect(1f, 1f, 23f, 23f)
