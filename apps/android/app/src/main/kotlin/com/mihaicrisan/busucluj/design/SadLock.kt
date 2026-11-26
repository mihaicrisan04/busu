package com.mihaicrisan.busucluj.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.graphics.createBitmap

/**
 * The sad lock that stands in for a Busu+ thing after the gift: a padlock with
 * a frowning face cut out of it, so the surface behind shows through. Drawn on a
 * 24-unit grid, the glyph on the Paper page `Busu+ locked`.
 */
object SadLock {
    /** Draws it [size] px square at ([left], [top]) in [paint]'s colour. */
    fun draw(canvas: Canvas, left: Float, top: Float, size: Float, paint: Paint = Paint()) {
        val unit = size / GRID
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(unit, unit)
        val body = Paint(paint).apply {
            isAntiAlias = true
            style = Paint.Style.FILL
        }
        val shackle = Paint(body).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawPath(
            Path().apply {
                moveTo(7.5f, 10.5f)
                lineTo(7.5f, 8f)
                arcTo(7.5f, 3.5f, 16.5f, 12.5f, 180f, 180f, false)
                lineTo(16.5f, 10.5f)
            },
            shackle,
        )
        canvas.drawRoundRect(4.5f, 10f, 19.5f, 21.5f, 3.2f, 3.2f, body)
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawCircle(9.5f, 14.6f, 1.05f, cut)
        canvas.drawCircle(14.5f, 14.6f, 1.05f, cut)
        canvas.drawPath(
            Path().apply {
                moveTo(9.6f, 19.1f)
                quadTo(12f, 17.1f, 14.4f, 19.1f)
            },
            Paint(cut).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.3f
                strokeCap = Paint.Cap.ROUND
            },
        )
        canvas.restore()
    }

    /** It alone on a transparent bitmap, [sizePx] square: the ended live notification's large icon. */
    fun bitmap(sizePx: Int, color: Int): Bitmap = createBitmap(sizePx, sizePx).also { bitmap ->
        draw(Canvas(bitmap), 0f, 0f, sizePx.toFloat(), Paint().apply { this.color = color })
    }

    private const val GRID = 24f
}
