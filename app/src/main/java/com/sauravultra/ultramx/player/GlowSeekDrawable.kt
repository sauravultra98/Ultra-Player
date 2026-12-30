package com.sauravultra.ultramx.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.graphics.ColorUtils
import kotlin.math.exp
import kotlin.math.pow

/**
 * Seek bar in the style of ColorOS: a pale accent colour that turns white at the end of the played part, and light
 * that starts at that point and opens up backwards. The level is the played part. Nothing in it moves by itself, so it
 * is only drawn when the position changes.
 */
internal class GlowSeekDrawable(private val density: Float, thicknessDp: Int, accent: Int) : Drawable() {

    private val thickness = (thicknessDp * density).coerceAtLeast(3f * density)
    private val pale = ColorUtils.blendARGB(accent, Color.WHITE, 0.62f)
    private val halfLight = SPREAD_DP * density + thickness / 2f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader = LinearGradient(-1f, 0f, 0f, 0f, intArrayOf(pale, ColorUtils.blendARGB(pale, Color.WHITE, 0.55f), Color.WHITE, Color.WHITE), floatArrayOf(0f, 0.5f, 0.86f, 1f), Shader.TileMode.CLAMP)
    }
    private val light = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val glow = lightCone(ColorUtils.blendARGB(accent, Color.WHITE, 0.45f))
    private val rect = RectF()
    private val shift = Matrix()

    override fun onLevelChange(level: Int): Boolean {
        invalidateSelf()
        return true
    }

    override fun draw(canvas: Canvas) {
        val left = bounds.left.toFloat()
        val right = bounds.right.toFloat()
        val cy = bounds.exactCenterY()
        val half = thickness / 2f
        track.color = TRACK_COLOR
        rect.set(left, cy - half, right, cy + half)
        canvas.drawRoundRect(rect, half, half, track)
        val played = (right - left) * (level / 10000f).coerceIn(0f, 1f)
        if (played <= 0f) return

        val end = left + played.coerceAtLeast(thickness)
        val reach = minOf(LIGHT_DP * density, end - left)
        rect.set(end - reach, cy - halfLight, end, cy + halfLight)
        canvas.drawBitmap(glow, null, rect, light)

        // The colour change takes the last part of the bar, or all of it while that is short.
        shift.setScale(minOf(FADE_DP * density, (end - left) * 1.05f), 1f)
        shift.postTranslate(end, 0f)
        fill.shader.setLocalMatrix(shift)
        rect.set(left, cy - half, end, cy + half)
        canvas.drawRoundRect(rect, half, half, fill)
    }

    /** The light, drawn once at a small size: narrow and bright at the right edge, wide and faint to the left. */
    private fun lightCone(color: Int): Bitmap {
        val w = 96
        val h = 48
        val pixels = IntArray(w * h)
        for (x in 0 until w) {
            val behind = 1f - (x + 0.5f) / w
            val alpha = lightAt(behind)
            val spread = thickness / 2f / halfLight * 0.9f + 0.62f * behind
            for (y in 0 until h) {
                val off = ((y + 0.5f) / h * 2f - 1f) / spread
                pixels[y * w + x] = ColorUtils.setAlphaComponent(color, (255f * alpha * exp(-off * off) * edge((y + 0.5f) / h)).toInt().coerceIn(0, 255))
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val TRACK_COLOR = 0x33FFFFFF
        private const val FADE_DP = 96f
        private const val LIGHT_DP = 88f
        /** How far the light reaches above and below the bar. */
        const val SPREAD_DP = 17f

        /** Brightness at a distance behind the end, where 1 is as far as the light reaches. */
        private fun lightAt(behind: Float): Float {
            val start = (behind / 0.07f).coerceIn(0f, 1f)
            val rest = 1f - behind
            return 0.92f * start * start * (3f - 2f * start) * rest.pow(1.7f)
        }

        /** Fades the outermost rows so the light has no visible border. */
        private fun edge(row: Float): Float {
            val t = (minOf(row, 1f - row) / 0.2f).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
    }
}
