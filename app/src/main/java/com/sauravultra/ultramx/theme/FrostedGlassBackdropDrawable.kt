package com.sauravultra.ultramx.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.min

/**
 * Lightweight live frosted-glass backdrop drawable for XML Views.
 * Captures the underlying sibling content at 1/8 scale, applies a fast 2-pass blur
 * (equivalent to ~28dp Gaussian blur at full res), and composites a frosted tint + specular rim.
 */
class FrostedGlassBackdropDrawable(
    private val targetView: View,
    private val backdropSourceProvider: () -> View?,
    private val cornerRadiusPx: Float,
    private val tintTop: Int,
    private val tintBottom: Int,
    private val strokeColor: Int,
    private val strokeWidthPx: Float,
    private val fallbackBgColor: Int,
    private val aggressive: Boolean = false,
    private val liquidGlass: Boolean = false
) : Drawable() {

    private var scaledBitmap: Bitmap? = null
    private var captureCanvas: Canvas? = null
    private var blurPixels: IntArray? = null
    private var blurTmp: IntArray? = null
    private var lastCaptureMs = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val clipPath = Path()
    private val boundsF = RectF()
    private val srcRect = Rect()
    private val dstRect = RectF()
    private val rimRect = RectF()
    private val targetLoc = IntArray(2)
    private val sourceLoc = IntArray(2)
    private var isCapturing = false

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        boundsF.set(bounds)
        val r = min(cornerRadiusPx, min(boundsF.width(), boundsF.height()) * 0.5f)
        clipPath.reset()
        clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW)
        tintPaint.shader = LinearGradient(
            0f, boundsF.top, 0f, boundsF.bottom,
            tintTop, tintBottom, Shader.TileMode.CLAMP
        )
        if (liquidGlass) {
            sheenPaint.shader = LinearGradient(
                0f, boundsF.top, 0f, boundsF.bottom,
                intArrayOf(
                    Color.argb(92, 255, 255, 255),
                    Color.argb(14, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(26, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.20f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            val baseA = Color.alpha(strokeColor).coerceIn(0, 255)
            strokePaint.shader = LinearGradient(
                0f, boundsF.top, 0f, boundsF.bottom,
                intArrayOf(
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb((baseA * 0.26f).toInt(), 255, 255, 255),
                    Color.argb((baseA * 0.78f).toInt(), 220, 238, 255)
                ),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            innerRimPaint.shader = LinearGradient(
                0f, boundsF.top, 0f, boundsF.bottom,
                intArrayOf(
                    Color.argb((baseA * 0.65f).toInt(), 255, 255, 255),
                    Color.argb((baseA * 0.12f).toInt(), 255, 255, 255),
                    Color.argb((baseA * 0.42f).toInt(), 200, 230, 255)
                ),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            sheenPaint.shader = null
            strokePaint.shader = null
            innerRimPaint.shader = null
        }
    }

    fun forceRefresh() {
        lastCaptureMs = 0L
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (isCapturing) return
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 2 || h <= 2) return

        val r = min(cornerRadiusPx, min(w.toFloat(), h.toFloat()) * 0.5f)
        val save = canvas.save()
        canvas.clipPath(clipPath)

        val source = backdropSourceProvider()
        val bmp = if (source != null && source.visibility == View.VISIBLE && source.width > 0 && source.height > 0) {
            captureAndBlur(source, w, h)
        } else {
            null
        }

        if (bmp != null) {
            srcRect.set(0, 0, bmp.width, bmp.height)
            if (liquidGlass) {
                // Subtle curved-lens magnification pass for ColorOS 17 refraction depth
                val padX = w * 0.032f
                val padY = h * 0.032f
                dstRect.set(boundsF.left - padX, boundsF.top - padY, boundsF.right + padX, boundsF.bottom + padY)
                canvas.drawBitmap(bmp, srcRect, dstRect, paint)
            } else {
                dstRect.set(boundsF)
                canvas.drawBitmap(bmp, srcRect, dstRect, paint)
            }
        }

        canvas.drawRoundRect(boundsF, r, r, tintPaint)
        if (liquidGlass) {
            canvas.drawRoundRect(boundsF, r, r, sheenPaint)
            val baseA = Color.alpha(strokeColor)
            if (baseA > 0) {
                val inset = strokeWidthPx + 1.4f
                rimRect.set(boundsF.left + inset, boundsF.top + inset, boundsF.right - inset, boundsF.bottom - inset)
                innerRimPaint.strokeWidth = 1.1f
                canvas.drawRoundRect(rimRect, (r - inset).coerceAtLeast(0f), (r - inset).coerceAtLeast(0f), innerRimPaint)
            }
        }
        canvas.restoreToCount(save)

        if (strokeWidthPx > 0f && Color.alpha(strokeColor) > 0) {
            if (!liquidGlass) strokePaint.color = strokeColor
            strokePaint.strokeWidth = strokeWidthPx
            val half = strokeWidthPx * 0.5f
            rimRect.set(
                boundsF.left + half,
                boundsF.top + half,
                boundsF.right - half,
                boundsF.bottom - half
            )
            val sr = (r - half).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, sr, sr, strokePaint)
        }
    }

    private fun captureAndBlur(source: View, w: Int, h: Int): Bitmap? {
        targetView.getLocationInWindow(targetLoc)
        source.getLocationInWindow(sourceLoc)
        val dx = (targetLoc[0] - sourceLoc[0]).toFloat()
        val dy = (targetLoc[1] - sourceLoc[1]).toFloat()

        // Skip capture if target doesn't overlap the source view vertically
        if (dy + h <= 0f || dy >= source.height.toFloat()) return null

        val scale = 0.125f
        val bw = (w * scale).toInt().coerceIn(12, 160)
        val bh = (h * scale).toInt().coerceIn(8, 80)

        var bmp = scaledBitmap
        val now = android.os.SystemClock.uptimeMillis()
        if (bmp != null && bmp.width == bw && bmp.height == bh && (now - lastCaptureMs) < 24L) {
            return bmp
        }
        if (bmp == null || bmp.width != bw || bmp.height != bh) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            scaledBitmap = bmp
            captureCanvas = Canvas(bmp)
        }
        val cc = captureCanvas ?: return null

        isCapturing = true
        try {
            bmp.eraseColor(Color.TRANSPARENT)
            val cSave = cc.save()
            cc.scale(bw.toFloat() / w.toFloat(), bh.toFloat() / h.toFloat())
            cc.translate(-dx, -dy)
            source.draw(cc)
            cc.restoreToCount(cSave)
            if (aggressive) {
                fastBoxBlur(bmp, radius = 4)
                fastBoxBlur(bmp, radius = 3)
            } else {
                fastBoxBlur(bmp, radius = 2)
            }
            lastCaptureMs = now
        } catch (_: Exception) {
            return null
        } finally {
            isCapturing = false
        }
        return bmp
    }

    private fun fastBoxBlur(bmp: Bitmap, radius: Int) {
        val w = bmp.width
        val h = bmp.height
        if (w <= 2 || h <= 2 || radius <= 0) return
        val len = w * h
        val pixels = blurPixels?.takeIf { it.size >= len } ?: IntArray(len).also { blurPixels = it }
        val tmp = blurTmp?.takeIf { it.size >= len } ?: IntArray(len).also { blurTmp = it }
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val px = pixels[row + i.coerceIn(0, w - 1)]
                aSum += (px ushr 24) and 0xFF
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addIdx = (x + radius + 1).coerceAtMost(w - 1)
                val remIdx = (x - radius).coerceAtLeast(0)
                val pAdd = pixels[row + addIdx]
                val pRem = pixels[row + remIdx]
                aSum += ((pAdd ushr 24) and 0xFF) - ((pRem ushr 24) and 0xFF)
                rSum += ((pAdd shr 16) and 0xFF) - ((pRem shr 16) and 0xFF)
                gSum += ((pAdd shr 8) and 0xFF) - ((pRem shr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val py = tmp[i.coerceIn(0, h - 1) * w + x]
                aSum += (py ushr 24) and 0xFF
                rSum += (py shr 16) and 0xFF
                gSum += (py shr 8) and 0xFF
                bSum += py and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = ((aSum / div) shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val addIdx = (y + radius + 1).coerceAtMost(h - 1)
                val remIdx = (y - radius).coerceAtLeast(0)
                val pAdd = tmp[addIdx * w + x]
                val pRem = tmp[remIdx * w + x]
                aSum += ((pAdd ushr 24) and 0xFF) - ((pRem ushr 24) and 0xFF)
                rSum += ((pAdd shr 16) and 0xFF) - ((pRem shr 16) and 0xFF)
                gSum += ((pAdd shr 8) and 0xFF) - ((pRem shr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }

        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
