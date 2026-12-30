package com.sauravultra.ultramx.theme

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.min

/** Bottom bar for the Clear Lens style: a glass bar with a magnifying lens that slides to the selected tab. */
class ClearLensDockDrawable(
    private val bar: FrostedGlassBackdropDrawable,
    private val lens: FrostedGlassBackdropDrawable,
    private val lensInsetPx: Int
) : Drawable(), Drawable.Callback {

    private var lensCenterX = Float.NaN
    private var lensWidth = 0

    init {
        bar.callback = this
        lens.callback = this
        lens.sceneFrom = bar
    }

    fun setLens(centerX: Float, width: Int) {
        lensCenterX = centerX
        lensWidth = width
        layoutLens()
        lens.forceRefresh()
        invalidateSelf()
    }

    private fun layoutLens() {
        if (lensCenterX.isNaN() || lensWidth <= 0 || bounds.isEmpty) return
        val left = (lensCenterX - lensWidth / 2f).toInt()
            .coerceIn(bounds.left + lensInsetPx, (bounds.right - lensInsetPx - lensWidth).coerceAtLeast(bounds.left + lensInsetPx))
        lens.setBounds(left, bounds.top + lensInsetPx, left + lensWidth, bounds.bottom - lensInsetPx)
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        bar.bounds = bounds
        layoutLens()
    }

    override fun draw(canvas: Canvas) {
        bar.draw(canvas)
        if (!lensCenterX.isNaN()) lens.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {
        bar.alpha = alpha
        lens.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bar.colorFilter = colorFilter
        lens.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun invalidateDrawable(who: Drawable) = invalidateSelf()
    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = scheduleSelf(what, `when`)
    override fun unscheduleDrawable(who: Drawable, what: Runnable) = unscheduleSelf(what)
}

/**
 * Card surface for the Clear Lens style. Cards sit on a plain background, so there is nothing to refract;
 * a clear body with a bright bevel and a thin prism edge keeps them matching the live glass.
 */
class ClearLensCardDrawable(
    private val radiusPx: Float,
    private val density: Float,
    private val dark: Boolean
) : Drawable() {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val warm = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val cool = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        fill.shader = LinearGradient(
            l, t, l, b,
            if (dark) intArrayOf(Color.argb(34, 255, 255, 255), Color.argb(12, 255, 255, 255), Color.argb(20, 255, 255, 255))
            else intArrayOf(Color.argb(176, 255, 255, 255), Color.argb(104, 255, 255, 255), Color.argb(140, 255, 255, 255)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        rim.shader = LinearGradient(
            l, t, r, b,
            if (dark) intArrayOf(Color.argb(205, 255, 255, 255), Color.argb(44, 255, 255, 255), Color.argb(128, 255, 255, 255))
            else intArrayOf(Color.WHITE, Color.argb(120, 148, 163, 184), Color.argb(230, 255, 255, 255)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        val prism = if (dark) 78 else 96
        warm.shader = LinearGradient(
            l, t, r, b,
            intArrayOf(Color.argb(prism, 255, 92, 120), Color.TRANSPARENT, Color.argb(prism, 255, 196, 92)),
            floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP
        )
        cool.shader = LinearGradient(
            l, t, r, b,
            intArrayOf(Color.argb(prism, 84, 196, 255), Color.TRANSPARENT, Color.argb(prism, 132, 116, 255)),
            floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val hair = 1.1f * density
        rim.strokeWidth = hair
        warm.strokeWidth = hair
        cool.strokeWidth = hair
        rect.set(bounds)
        val r = min(radiusPx, min(rect.width(), rect.height()) * 0.5f)
        canvas.drawRoundRect(rect, r, r, fill)
        stroke(canvas, r, hair * 0.5f, rim)
        stroke(canvas, r, hair * 1.5f, warm)
        stroke(canvas, r, hair * 2.5f, cool)
    }

    private fun stroke(canvas: Canvas, radius: Float, inset: Float, paint: Paint) {
        rect.set(bounds)
        rect.inset(inset, inset)
        if (rect.width() <= 0f || rect.height() <= 0f) return
        val r = (radius - inset).coerceAtLeast(0f)
        canvas.drawRoundRect(rect, r, r, paint)
    }

    override fun setAlpha(alpha: Int) {
        listOf(fill, rim, warm, cool).forEach { it.alpha = alpha }
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        listOf(fill, rim, warm, cool).forEach { it.colorFilter = colorFilter }
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
