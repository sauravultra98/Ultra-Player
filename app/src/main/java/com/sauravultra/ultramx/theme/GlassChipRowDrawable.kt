package com.sauravultra.ultramx.theme

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils

/**
 * Background of a chip row that shows the page behind every chip through glass. Chips are the row's children; a
 * selected one is tinted with the accent colour. Before Android 10 the chips fall back to a plain tinted fill.
 */
class GlassChipRowDrawable(
    private val row: ViewGroup,
    private val source: () -> View?,
    private val density: Float,
    dark: Boolean,
    private val pageColor: Int,
    accent: Int
) : Drawable() {
    private val renderer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ChipGlassRenderer(density) else null
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) Color.argb(96, 12, 15, 24) else Color.argb(120, 255, 255, 255) }
    private val selected = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(accent, 205) }
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(accent, if (dark) Color.parseColor("#1C2232") else Color.WHITE, 0.80f), 225)
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private var rimHeight = 0f
    private val chip = RectF()
    private val rowLoc = IntArray(2)
    private val sourceLoc = IntArray(2)

    override fun draw(canvas: Canvas) {
        val w = row.width
        val h = row.height
        if (w <= 0 || h <= 0) return
        val page = source()?.takeIf { canvas.isHardwareAccelerated && it.isShown && it.width > 0 && it.height > 0 }
        val glass = page != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (page != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            row.getLocationInWindow(rowLoc)
            page.getLocationInWindow(sourceLoc)
            renderer?.record(page, (rowLoc[0] - sourceLoc[0]).toFloat(), (rowLoc[1] - sourceLoc[1]).toFloat(), w, h, pageColor or (0xFF shl 24))
        }
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (child.visibility != View.VISIBLE || child.width <= 0) continue
            chip.set(child.left.toFloat(), child.top.toFloat(), child.right.toFloat(), child.bottom.toFloat())
            val r = chip.height() / 2f
            if (glass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) renderer?.draw(canvas, chip)
            canvas.drawRoundRect(chip, r, r, if (child.isSelected) selected else if (glass) shade else plain)
            if (rimHeight != chip.bottom) {
                rimHeight = chip.bottom
                rim.shader = LinearGradient(
                    0f, chip.top, 0f, chip.bottom,
                    intArrayOf(Color.argb(205, 255, 255, 255), Color.argb(55, 255, 255, 255), Color.argb(140, 255, 255, 255)),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
                )
            }
            val half = rim.strokeWidth / 2f
            chip.inset(half, half)
            canvas.drawRoundRect(chip, r - half, r - half, rim)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
