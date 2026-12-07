package com.mihaicrisan.busucluj.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.SadLock
import com.mihaicrisan.busucluj.design.TabularDigits
import kotlin.math.roundToInt

/**
 * A widget's content drawn in Intern. Launchers can't load an app's fonts into a
 * widget, so text is drawn here as alpha masks, one per colour, and Glance tints
 * each mask for the light or dark home screen. Measurements are in dp and sp.
 * Every colour is a full-size bitmap and the system caps a widget's bitmap
 * memory, so a fade goes into the mask's [alpha] rather than a colour of its own.
 */
class WidgetCanvas(private val context: Context, val size: DpSize) {
    private val pxPerDp = context.resources.displayMetrics.density
    private val layers = linkedMapOf<DayNight, Bitmap>()

    val width: Float get() = size.width.value
    val height: Float get() = size.height.value

    /** The height [text] takes in [width] dp, in dp. */
    fun measure(text: String, width: Float, style: WidgetType, lines: Int = 1): Float =
        layout(text, width, style, lines, Layout.Alignment.ALIGN_CENTER).height / pxPerDp

    /** One line of [style], in dp. */
    fun lineHeight(style: WidgetType): Float = measure("0", 100f, style)

    /** How far below a line's top [style] sits its baseline, in dp: to set two sizes on one baseline. */
    fun baseline(style: WidgetType): Float =
        layout("0", 100f, style, 1, Layout.Alignment.ALIGN_NORMAL).getLineBaseline(0) / pxPerDp

    /** Draws [text] in the box at ([x], [y]), [width] wide; returns the height it took, in dp. */
    fun text(
        text: String,
        x: Float,
        y: Float,
        width: Float,
        style: WidgetType,
        color: DayNight,
        lines: Int = 1,
        centered: Boolean = true,
        alpha: Float = 1f,
    ): Float {
        val layout = layout(text, width, style, lines, if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
        layout.paint.alpha = (alpha * 255).roundToInt()
        val canvas = Canvas(layer(color))
        canvas.translate(x * pxPerDp, y * pxPerDp)
        layout.draw(canvas)
        return layout.height / pxPerDp
    }

    /** A hairline, like iOS `Divider`. */
    fun divider(x: Float, y: Float, width: Float, height: Float, color: DayNight = WidgetColors.tertiary, alpha: Float = 1f) {
        val paint = Paint().apply {
            strokeWidth = maxOf(1f, pxPerDp / 2)
            this.alpha = (alpha * 255).roundToInt()
        }
        val canvas = Canvas(layer(color))
        if (width == 0f) {
            canvas.drawLine(x * pxPerDp, y * pxPerDp, x * pxPerDp, (y + height) * pxPerDp, paint)
        } else {
            canvas.drawLine(x * pxPerDp, y * pxPerDp, (x + width) * pxPerDp, y * pxPerDp, paint)
        }
    }

    /** How wide one line of [text] is drawn, in dp. */
    fun textWidth(text: String, style: WidgetType): Float = paint(style).measureText(text) / pxPerDp

    /**
     * The live mark, like iOS's `dot.radiowaves.up.forward`: a dot at the
     * bottom left of a [size]-dp square with two waves rising to the right.
     */
    fun liveMark(x: Float, y: Float, size: Float, color: DayNight) {
        val canvas = Canvas(layer(color))
        val unit = size * pxPerDp
        val left = x * pxPerDp
        val bottom = (y + size) * pxPerDp
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(left + unit * 0.18f, bottom - unit * 0.18f, unit * 0.16f, fill)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = unit * 0.13f
            strokeCap = Paint.Cap.ROUND
        }
        listOf(0.5f, 0.85f).forEach { radius ->
            val r = unit * radius
            val cx = left + unit * 0.18f
            val cy = bottom - unit * 0.18f
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -80f, 70f, false, stroke)
        }
    }

    /** The [SadLock], [size] dp square at ([x], [y]). */
    fun sadLock(x: Float, y: Float, size: Float, color: DayNight) {
        SadLock.draw(Canvas(layer(color)), x * pxPerDp, y * pxPerDp, size * pxPerDp)
    }

    private fun layer(color: DayNight): Bitmap = layers.getOrPut(color) {
        createBitmap((width * pxPerDp).toInt().coerceAtLeast(1), (height * pxPerDp).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
    }

    private fun paint(style: WidgetType) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typeface(context, style.heavy)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, style.size, context.resources.displayMetrics)
        fontFeatureSettings = TabularDigits
    }

    private fun layout(text: String, width: Float, style: WidgetType, lines: Int, alignment: Layout.Alignment): StaticLayout {
        val paint = paint(style)
        val px = (width * pxPerDp).toInt().coerceAtLeast(1)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, px)
            .setAlignment(alignment)
            .setIncludePad(false)
            .setMaxLines(lines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    /** The drawing, one tinted mask per colour, stacked. [description] is what TalkBack reads. */
    @Composable
    fun Content(description: String) {
        Box(GlanceModifier.fillMaxSize().semantics { contentDescription = description }) {
            layers.forEach { (color, bitmap) ->
                Image(
                    provider = ImageProvider(bitmap),
                    contentDescription = null,
                    modifier = GlanceModifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                    colorFilter = ColorFilter.tint(ColorProvider(color.day, color.night)),
                )
            }
        }
    }

    private companion object {
        private var heavyFace: Typeface? = null
        private var boldFace: Typeface? = null

        fun typeface(context: Context, heavy: Boolean): Typeface? = if (heavy) {
            heavyFace ?: ResourcesCompat.getFont(context, R.font.intern_extrabold).also { heavyFace = it }
        } else {
            boldFace ?: ResourcesCompat.getFont(context, R.font.intern_bold).also { boldFace = it }
        }
    }
}

/** A text style on a widget: Intern ExtraBold ([heavy]) or Bold, at [size] sp. */
data class WidgetType(val size: Float, val heavy: Boolean = false) {
    /** [scale] times the size; a [rate] under 1 grows it slower, for captions beside the big numbers. */
    fun scaled(scale: Float, rate: Float = 1f) = copy(size = size * (1 + (scale - 1) * rate))
}

/**
 * How much a widget grows its type past the iOS sizes to fill the room its
 * launcher gave it: cells run from about 160 to 210dp tall across phones.
 */
object WidgetScale {
    const val MIN = 0.75f

    /** Past this a widget reads as a poster. */
    const val MAX = 1.8f

    /** The largest scale in [MIN]..[MAX] that [fits], to a hundredth; null when not even [MIN] does. */
    fun fit(fits: (Float) -> Boolean): Float? {
        if (fits(MAX)) return MAX
        if (!fits(MIN)) return null
        var low = MIN
        var high = MAX
        while (high - low > 0.01f) {
            val mid = (low + high) / 2
            if (fits(mid)) low = mid else high = mid
        }
        return low
    }
}
