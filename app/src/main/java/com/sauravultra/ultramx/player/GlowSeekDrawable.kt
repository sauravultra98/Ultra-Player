package com.sauravultra.ultramx.player

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock

/**
 * Seek bar with slowly drifting colours, a soft glow around the played part and a bright spot at its end.
 * The level is the played part. It only animates while it is being drawn, so not while the controls are hidden.
 */
internal class GlowSeekDrawable(private val density: Float, thicknessDp: Int, private val trackColor: Int) : Drawable() {

    private val thickness = (thicknessDp * density).coerceAtLeast(4f * density)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)
    private val head = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val headRadius = thickness * 0.9f + 7f * density
    private val rect = RectF()
    private val shift = Matrix()
    private var span = 0f
    private val nextFrame = Runnable { invalidateSelf() }

    init {
        head.shader = RadialGradient(
            0f, 0f, headRadius,
            intArrayOf(Color.argb(235, 255, 255, 255), Color.argb(120, 255, 190, 225), Color.argb(0, 255, 120, 190)),
            floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        span = bounds.width() * 0.9f
        fill.shader = if (span <= 0f) null else LinearGradient(0f, 0f, span, 0f, COLORS, null, Shader.TileMode.REPEAT)
    }

    override fun onLevelChange(level: Int): Boolean {
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val shader = fill.shader ?: return
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val cy = bounds.exactCenterY()
        val half = thickness / 2f
        plain.color = trackColor
        rect.set(left, cy - half, right, cy + half)
        canvas.drawRoundRect(rect, half, half, plain)

        val end = left + (right - left) * (level / 10000f).coerceIn(0f, 1f)
        if (end <= left) return
        val moving = ValueAnimator.areAnimatorsEnabled()
        val phase = if (moving) (SystemClock.uptimeMillis() % CYCLE_MS) / CYCLE_MS.toFloat() else 0f
        shift.setTranslate(left + phase * span, 0f)
        shader.setLocalMatrix(shift)

        // Stacked see-through layers make the glow; a blur filter would be slow here.
        for (i in GLOW_LAYERS downTo 1) {
            val out = i * density
            fill.alpha = 8 + (GLOW_LAYERS - i) * 4
            rect.set(left - out, cy - half - out, end + out, cy + half + out)
            canvas.drawRoundRect(rect, half + out, half + out, fill)
        }
        fill.alpha = 255
        val drawnEnd = maxOf(end, left + thickness)
        rect.set(left, cy - half, drawnEnd, cy + half)
        canvas.drawRoundRect(rect, half, half, fill)
        // Light along the upper edge
        plain.color = Color.argb(70, 255, 255, 255)
        rect.set(left + half * 0.6f, cy - half * 0.72f, drawnEnd - half * 0.6f, cy - half * 0.12f)
        if (rect.width() > 0f) canvas.drawRoundRect(rect, half, half, plain)

        canvas.save()
        canvas.translate(end, cy)
        canvas.drawCircle(0f, 0f, headRadius, head)
        canvas.restore()

        if (moving) {
            unscheduleSelf(nextFrame)
            scheduleSelf(nextFrame, SystemClock.uptimeMillis() + FRAME_MS)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val GLOW_LAYERS = 8
        const val CYCLE_MS = 9000L
        const val FRAME_MS = 50L
        val COLORS = intArrayOf(
            0xFF3D7BFF.toInt(), 0xFF9B5CFF.toInt(), 0xFFFF4F9A.toInt(), 0xFFFF9A3D.toInt(),
            0xFFFF4F9A.toInt(), 0xFF9B5CFF.toInt(), 0xFF3D7BFF.toInt()
        )
    }
}
