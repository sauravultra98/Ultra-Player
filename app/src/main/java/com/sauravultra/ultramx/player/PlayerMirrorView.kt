package com.sauravultra.ultramx.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider

/**
 * Small live copy of the player: the current video frame, including its glass, with the real controls on top.
 * Upright, only the strips around [parts] are shown so the controls stay large enough to judge.
 * It never gets taller than [maxHeight]; it becomes narrower instead.
 */
@SuppressLint("ViewConstructor")
internal class PlayerMirrorView(
    context: Context,
    private val controls: View,
    private val maxHeight: Int,
    private val video: () -> View,
    private val parts: () -> List<View>
) : View(context) {

    private val main = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var frame: Bitmap? = null
    private var pending: Bitmap? = null
    private var ui: Bitmap? = null
    private var copying = false
    private var strips = listOf<Rect>()
    private val src = Rect()
    private val dst = RectF()

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            main.postDelayed(this, 150L)
        }
    }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, 16f * density)
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        main.post(tick)
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun findStrips(): List<Rect> {
        val w = controls.width
        val h = controls.height
        if (w <= 0 || h <= 0) return emptyList()
        if (w > h) return listOf(Rect(0, 0, w, h))
        val pad = (12 * density).toInt()
        return parts().filter { it.height > 0 }.map {
            Rect(0, (it.top - pad).coerceAtLeast(0), w, (it.bottom + pad).coerceAtMost(h))
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val areas = strips.ifEmpty { findStrips() }
        val h = if (areas.isEmpty()) w * 9 / 16 else areas.sumOf { it.height() } * w / controls.width
        if (h > maxHeight) setMeasuredDimension(w * maxHeight / h, maxHeight) else setMeasuredDimension(w, h)
    }

    fun refresh() {
        val w = controls.width
        val h = controls.height
        if (width <= 0 || w <= 0 || h <= 0) return
        val areas = findStrips()
        if (areas != strips) {
            strips = areas
            requestLayout()
        }
        val scale = (width.toFloat() / w).coerceAtMost(1f)
        val bw = (w * scale).toInt().coerceAtLeast(1)
        val bh = (h * scale).toInt().coerceAtLeast(1)
        val target = ui?.takeIf { it.width == bw && it.height == bh } ?: Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888).also { ui = it }
        target.eraseColor(Color.TRANSPARENT)
        Canvas(target).apply {
            scale(scale, scale)
            controls.draw(this)
        }
        copyFrame(bw, bh)
        invalidate()
    }

    private fun copyFrame(w: Int, h: Int) {
        if (copying) return
        val source = video()
        val into = pending?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        pending = null
        fun done(ok: Boolean) {
            copying = false
            if (ok) {
                pending = frame
                frame = into
                invalidate()
            } else {
                pending = into
            }
        }
        when {
            source is SurfaceView && source.holder.surface?.isValid == true -> {
                copying = true
                runCatching { PixelCopy.request(source, into, { done(it == PixelCopy.SUCCESS) }, main) }.onFailure { done(false) }
            }
            source is TextureView && source.isAvailable -> done(runCatching { source.getBitmap(into) }.isSuccess)
            else -> pending = into
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.BLACK)
        val w = controls.width.takeIf { it > 0 } ?: return
        val k = width.toFloat() / w
        var y = 0f
        strips.forEach { strip ->
            dst.set(0f, y, width.toFloat(), y + strip.height() * k)
            listOf(frame, ui).forEach { bitmap ->
                if (bitmap != null) {
                    val s = bitmap.width.toFloat() / w
                    src.set(0, (strip.top * s).toInt(), bitmap.width, (strip.bottom * s).toInt().coerceAtMost(bitmap.height))
                    canvas.drawBitmap(bitmap, src, dst, paint)
                }
            }
            y = dst.bottom
        }
    }
}
