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

/**
 * A widget's content drawn in Nunito. Launchers can't load an app's fonts into a
 * widget, so text is drawn here as alpha masks, one per colour, and Glance tints
 * each mask for the light or dark home screen. Measurements are in dp and sp.
 */
class WidgetCanvas(private val context: Context, val size: DpSize) {
    private val pxPerDp = context.resources.displayMetrics.density
    private val fontScale = context.resources.configuration.fontScale
    private val layers = linkedMapOf<DayNight, Bitmap>()

    val width: Float get() = size.width.value
    val height: Float get() = size.height.value

    /** The height [text] takes in [width] dp, in dp. */
    fun measure(text: String, width: Float, style: WidgetType, lines: Int = 1): Float =
        layout(text, width, style, lines, Layout.Alignment.ALIGN_CENTER).height / pxPerDp

    /** One line of [style], in dp. */
    fun lineHeight(style: WidgetType): Float = measure("0", 100f, style)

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
    ): Float {
        val layout = layout(text, width, style, lines, if (centered) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
        val canvas = Canvas(layer(color))
        canvas.translate(x * pxPerDp, y * pxPerDp)
        layout.draw(canvas)
        return layout.height / pxPerDp
    }

    /** A hairline, like iOS `Divider`. */
    fun divider(x: Float, y: Float, width: Float, height: Float) {
        val paint = Paint().apply { strokeWidth = maxOf(1f, pxPerDp / 2) }
        val canvas = Canvas(layer(WidgetColors.tertiary))
        if (width == 0f) {
            canvas.drawLine(x * pxPerDp, y * pxPerDp, x * pxPerDp, (y + height) * pxPerDp, paint)
        } else {
            canvas.drawLine(x * pxPerDp, y * pxPerDp, (x + width) * pxPerDp, y * pxPerDp, paint)
        }
    }

    private fun layer(color: DayNight): Bitmap = layers.getOrPut(color) {
        createBitmap((width * pxPerDp).toInt().coerceAtLeast(1), (height * pxPerDp).toInt().coerceAtLeast(1), Bitmap.Config.ALPHA_8)
    }

    private fun layout(text: String, width: Float, style: WidgetType, lines: Int, alignment: Layout.Alignment): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typeface(context, style.heavy)
            textSize = style.size * pxPerDp * fontScale
            fontFeatureSettings = "tnum"
        }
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
            heavyFace ?: ResourcesCompat.getFont(context, R.font.nunito_extrabold).also { heavyFace = it }
        } else {
            boldFace ?: ResourcesCompat.getFont(context, R.font.nunito_bold).also { boldFace = it }
        }
    }
}

/** A text style on a widget: Nunito ExtraBold ([heavy]) or Bold, at [size] sp. */
data class WidgetType(val size: Float, val heavy: Boolean = false)
