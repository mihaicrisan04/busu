package com.mihaicrisan.busucluj.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.mapbox.bindgen.DataRef
import com.mapbox.maps.Image
import com.mapbox.maps.extension.compose.style.StyleImage
import com.mihaicrisan.busucluj.R

/** Chip edge length in dp — the same 18 dp square the route-stop chips wear. */
private const val BADGE_DP = 18f
private const val BADGE_RADIUS_DP = 5f

/** Transparent margin around the chip so the rim stroke and antialiasing have
 *  room; the icon is anchored on the chip centre either way. */
private const val BADGE_PADDING_DP = 1f

/** Glyph inset per side, matching iOS's 3 pt inset on its 18 pt stop chip. */
private const val GLYPH_INSET_DP = 3f

/**
 * The station badge, rasterized: a neutral rounded chip carrying the white stop
 * glyph — the same object the route-stop chips are, and the convention every
 * native map uses to say "this is a stop".
 *
 * One bitmap serves the whole city layer, so the ~900 stops cost two style
 * images instead of hundreds of view annotations. [imageId] must change with the
 * appearance (the theme), because the style caches images by id.
 */
internal fun stationBadge(
    context: Context,
    imageId: String,
    fill: Color,
    @DrawableRes glyphRes: Int,
    dark: Boolean,
    density: Float,
): StyleImage {
    val edge = ((BADGE_DP + BADGE_PADDING_DP * 2) * density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val pad = BADGE_PADDING_DP * density
    val chip = RectF(pad, pad, edge - pad, edge - pad)
    val radius = BADGE_RADIUS_DP * density

    canvas.drawRoundRect(
        chip,
        radius,
        radius,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fill.toArgb()
            style = Paint.Style.FILL
        },
    )
    canvas.drawLitRim(chip, radius, density, dark)

    val glyph = ContextCompat.getDrawable(context, glyphRes)?.mutate() ?: return bitmap.asStyleImage(imageId, density)
    val inset = GLYPH_INSET_DP * density
    glyph.setTint(android.graphics.Color.WHITE)
    glyph.setBounds(
        (chip.left + inset).toInt(),
        (chip.top + inset).toInt(),
        (chip.right - inset).toInt(),
        (chip.bottom - inset).toInt(),
    )
    glyph.draw(canvas)

    return bitmap.asStyleImage(imageId, density)
}

/**
 * A group of close stations, rasterized: the station chip widened to hold how
 * many stations it stands for, in white rounded type. One image per count.
 */
internal fun stationGroupBadge(context: Context, count: Int, fill: Color, dark: Boolean, density: Float): StyleImage {
    val text = count.toString()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = GROUP_TEXT_SP * density
        typeface = ResourcesCompat.getFont(context, R.font.intern_extrabold)
        textAlign = Paint.Align.CENTER
    }
    val chipHeight = GROUP_HEIGHT_DP * density
    val chipWidth = maxOf(chipHeight, paint.measureText(text) + GROUP_TEXT_PADDING_DP * 2 * density)
    val pad = BADGE_PADDING_DP * density
    val bitmap = Bitmap.createBitmap((chipWidth + pad * 2).toInt(), (chipHeight + pad * 2).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val chip = RectF(pad, pad, pad + chipWidth, pad + chipHeight)
    val radius = GROUP_RADIUS_DP * density
    canvas.drawRoundRect(chip, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() })
    canvas.drawLitRim(chip, radius, density, dark)
    val baseline = chip.centerY() - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(text, chip.centerX(), baseline, paint)
    return bitmap.asStyleImage("busu-station-group-$count-${if (dark) "dark" else "light"}", density)
}

/** The group chip, as on iOS: a touch taller than the station chip, wide enough for its count. */
private const val GROUP_HEIGHT_DP = 20f
private const val GROUP_RADIUS_DP = 6f
private const val GROUP_TEXT_SP = 11f
private const val GROUP_TEXT_PADDING_DP = 6f

/** The painted twin of `DotStyle.litRim`: bright at the top, faint dark at the
 *  bottom, so a badge reads as a lit object over the map rather than a sticker. */
private fun Canvas.drawLitRim(chip: RectF, radius: Float, density: Float, dark: Boolean) {
    val top = Color.White.copy(alpha = if (dark) 0.18f else 0.5f).toArgb()
    val bottom = Color.Black.copy(alpha = if (dark) 0.04f else 0.10f).toArgb()
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        shader = LinearGradient(
            0f,
            chip.top,
            0f,
            chip.bottom,
            intArrayOf(top, android.graphics.Color.TRANSPARENT, bottom),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    val half = density / 2
    drawRoundRect(
        RectF(chip.left + half, chip.top + half, chip.right - half, chip.bottom - half),
        radius,
        radius,
        stroke,
    )
}

internal fun Bitmap.asStyleImage(imageId: String, density: Float) =
    StyleImage(imageId = imageId, image = toMapboxImage(), scale = density)

internal fun Bitmap.toMapboxImage(): Image {
    val ref = DataRef.allocateNative(byteCount)
    copyPixelsToBuffer(ref.buffer)
    ref.buffer.rewind()
    return Image(width, height, ref)
}
