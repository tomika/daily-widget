package com.tomika.dailywidget

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable

internal abstract class PaintedDrawable : Drawable() {
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A round color sample, split diagonally when it shows two colors, with a ring when selected. */
internal class SwatchDrawable(private val first: Int, private val second: Int, private val selected: Boolean,
                              private val ring: Int, private val outline: Int, private val density: Float) : PaintedDrawable() {
    override fun draw(canvas: Canvas) {
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val radius = minOf(bounds.width(), bounds.height()) / 2f - 9 * density
        paint.style = Paint.Style.FILL
        paint.color = first
        canvas.drawCircle(x, y, radius, paint)
        if (second != first) {
            paint.color = second
            canvas.drawArc(x - radius, y - radius, x + radius, y + radius, 225f, 180f, true, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = outline and 0x00FFFFFF or 0x66000000
        canvas.drawCircle(x, y, radius, paint)
        if (selected) {
            paint.strokeWidth = 2.5f * density
            paint.color = ring
            canvas.drawCircle(x, y, radius + 4.5f * density, paint)
        }
    }
}

/** Dusk over hills, standing in for the wallpaper behind the previewed widget. */
internal class WallpaperDrawable : PaintedDrawable() {
    override fun draw(canvas: Canvas) {
        val left = bounds.left.toFloat()
        val top = bounds.top.toFloat()
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        paint.shader = LinearGradient(0f, top, 0f, top + h, 0xFF2F2C5E.toInt(), 0xFFA85E7C.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(bounds, paint)
        paint.shader = null
        paint.color = 0xFFF3E2D0.toInt()
        canvas.drawCircle(left + w * .78f, top + h * .82f, minOf(w, h) * .11f, paint)
        listOf(Triple(.74f, 0xFF7C4573, .09f), Triple(.84f, 0xFF4B3464, -.07f)).forEach { (level, color, swing) ->
            paint.color = color.toInt()
            canvas.drawPath(Path().apply {
                moveTo(left, top + h * level)
                cubicTo(left + w * .3f, top + h * (level - swing), left + w * .55f, top + h * (level + swing), left + w, top + h * (level - swing / 3))
                lineTo(left + w, top + h)
                lineTo(left, top + h)
                close()
            }, paint)
        }
    }
}
