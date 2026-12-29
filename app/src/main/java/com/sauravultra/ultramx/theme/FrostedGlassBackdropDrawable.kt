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
    private val liquidGlass: Boolean = false,
    private val glassIntensity: Float = 0.75f,
    private val glassBorder: Float = 0.60f,
    private val clearMagnify: Float = 1f,
    private val clearShade: Float = 0.12f,
    private val clearSoften: Int = 0,
    clearLightContent: Boolean? = null
) : Drawable() {

    // Clear Lens state. When the style is off none of this is used and drawing is unchanged.
    private val clearLens = runCatching {
        com.sauravultra.ultramx.UltraMxApp.instance.prefs.clearLensEnabled
    }.getOrDefault(false)
    private val lensLightContent = clearLightContent
        ?: (androidx.core.graphics.ColorUtils.calculateLuminance(fallbackBgColor or (0xFF shl 24)) < 0.5)
    private var lensOptics: ClearLensOptics? = null
    private val lensRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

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
        if (clearLens) {
            val edge = (glassBorder / 0.60f).coerceIn(0f, 1.6f)
            lensRimPaint.shader = LinearGradient(
                boundsF.left, boundsF.top, boundsF.left, boundsF.bottom,
                intArrayOf(
                    Color.argb((150 * edge).toInt().coerceAtMost(255), 255, 255, 255),
                    Color.argb((46 * edge).toInt(), 255, 255, 255),
                    Color.argb((104 * edge).toInt(), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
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
                    Color.argb(38, 255, 255, 255),
                    Color.argb(6, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(14, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.12f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
            val baseA = Color.alpha(strokeColor).coerceIn(0, 255)
            strokePaint.shader = LinearGradient(
                0f, boundsF.top, 0f, boundsF.bottom,
                intArrayOf(
                    Color.argb(baseA, 255, 255, 255),
                    Color.argb((baseA * 0.24f).toInt(), 255, 255, 255),
                    Color.argb((baseA * 0.80f).toInt(), 220, 238, 255)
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
        if (clearLens) {
            drawClearLens(canvas, w, h)
            return
        }

        val r = min(cornerRadiusPx, min(w.toFloat(), h.toFloat()) * 0.5f)
        val source = backdropSourceProvider()
        val bmp = if (source != null && source.visibility == View.VISIBLE && source.width > 0 && source.height > 0) {
            captureAndBlur(source, w, h)
        } else {
            null
        }

        // Reliable hardware-accelerated Canvas Liquid Glass path (never blacks out on vendor GPUs)
        val save = canvas.save()
        canvas.clipPath(clipPath)

        if (bmp != null) {
            srcRect.set(0, 0, bmp.width, bmp.height)
            if (liquidGlass) {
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

    private fun drawClearLens(canvas: Canvas, w: Int, h: Int) {
        val source = backdropSourceProvider()
        val bmp = if (source != null && source.visibility == View.VISIBLE && source.width > 0 && source.height > 0) {
            // A software canvas means another glass surface is capturing this one: reuse the last frame.
            if (!canvas.isHardwareAccelerated && scaledBitmap != null) scaledBitmap else captureClearLens(source, w, h)
        } else {
            null
        }
        val r = min(cornerRadiusPx, min(w, h) * 0.5f)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        if (bmp != null) {
            srcRect.set(0, 0, bmp.width, bmp.height)
            canvas.drawBitmap(bmp, srcRect, boundsF, paint)
        } else {
            canvas.drawRoundRect(boundsF, r, r, tintPaint)
        }
        canvas.restoreToCount(save)
        val hair = targetView.resources.displayMetrics.density
        rimRect.set(boundsF)
        rimRect.inset(hair * 0.5f, hair * 0.5f)
        lensRimPaint.strokeWidth = hair
        canvas.drawRoundRect(rimRect, r - hair * 0.5f, r - hair * 0.5f, lensRimPaint)
    }

    private fun captureClearLens(source: View, w: Int, h: Int): Bitmap? {
        targetView.getLocationInWindow(targetLoc)
        source.getLocationInWindow(sourceLoc)
        val dx = (targetLoc[0] + bounds.left - sourceLoc[0]).toFloat()
        val dy = (targetLoc[1] + bounds.top - sourceLoc[1]).toFloat()
        if (dy + h <= 0f || dy >= source.height.toFloat()) return null

        val scale = min(0.5f, kotlin.math.sqrt(LENS_MAX_PIXELS / (w.toFloat() * h)))
        val bw = (w * scale).toInt().coerceAtLeast(8)
        val bh = (h * scale).toInt().coerceAtLeast(8)
        val now = android.os.SystemClock.uptimeMillis()
        var bmp = scaledBitmap
        val sized = bmp != null && bmp.width == bw && bmp.height == bh
        if (sized && now - lastCaptureMs < 33L) return bmp
        if (!sized) {
            bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            scaledBitmap = bmp
            captureCanvas = Canvas(bmp)
            blurPixels = IntArray(bw * bh)
            blurTmp = IntArray(bw * bh)
            lensOptics = null
        }
        val out = bmp ?: return null
        val cc = captureCanvas ?: return null
        val src = blurPixels ?: return null
        val dst = blurTmp ?: return null
        val px = targetView.resources.displayMetrics.density * scale
        val optics = lensOptics ?: run {
            val bevel = min(11.5f * px, min(bw, bh) * 0.31f)
            ClearLensOptics(
                width = bw,
                height = bh,
                radius = cornerRadiusPx * scale,
                bevel = bevel,
                refraction = bevel * 1.9f * (glassIntensity / 0.75f).coerceIn(0f, 2f),
                dispersion = 0.16f,
                magnify = clearMagnify,
                rim = 0.85f * (glassBorder / 0.60f).coerceIn(0f, 1.6f),
                rimWidth = (0.8f * px).coerceAtLeast(1f)
            ).also { lensOptics = it }
        }

        isCapturing = true
        try {
            out.eraseColor(fallbackBgColor or (0xFF shl 24))
            val save = cc.save()
            cc.scale(bw.toFloat() / w, bh.toFloat() / h)
            cc.translate(-dx, -dy)
            source.draw(cc)
            cc.restoreToCount(save)
            out.getPixels(src, 0, bw, 0, 0, bw, bh)
            // Surfaces with labels soften the scene a little so text behind does not clash with them.
            if (clearSoften > 0) boxBlurArrays(src, dst, bw, bh, clearSoften)
            optics.render(
                src, dst,
                tint = if (lensLightContent) 0x101420 else 0xFFFFFF,
                tintAmount = if (lensLightContent) clearShade else 0.26f,
                protectLightText = lensLightContent
            )
            out.setPixels(dst, 0, bw, 0, 0, bw, bh)
            lastCaptureMs = now
        } catch (_: Exception) {
            return null
        } finally {
            isCapturing = false
        }
        return out
    }

    private var lutW = 0
    private var lutH = 0
    private var lutR = -1f
    private var lutIntensity = -1f
    private var lutBorder = -1f
    private var lutSx = IntArray(0)
    private var lutSy = IntArray(0)
    private var lutRsx = IntArray(0)
    private var lutRsy = IntArray(0)
    private var lutBsx = IntArray(0)
    private var lutBsy = IntArray(0)
    private var lutDMix = FloatArray(0)
    private var lutInnerGlow = FloatArray(0)

    private fun ensureOpticsLut(w: Int, h: Int, radiusPx: Float, intensity: Float, border: Float) {
        if (lutW == w && lutH == h && lutR == radiusPx && lutIntensity == intensity && lutBorder == border) return
        lutW = w
        lutH = h
        lutR = radiusPx
        lutIntensity = intensity
        lutBorder = border
        val len = w * h
        if (lutSx.size < len) {
            lutSx = IntArray(len)
            lutSy = IntArray(len)
            lutRsx = IntArray(len)
            lutRsy = IntArray(len)
            lutBsx = IntArray(len)
            lutBsy = IntArray(len)
            lutDMix = FloatArray(len)
            lutInnerGlow = FloatArray(len)
        }

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val r = min(radiusPx, min(halfW, halfH))
        val bevelPx = (min(halfW, halfH) * 0.52f).coerceIn(2.5f, 10f)
        val glassAmt = intensity.coerceIn(0f, 3.0f)
        val borderAmt = border.coerceIn(0f, 1.0f)
        val lDirX = -0.62f
        val lDirY = -0.78f

        fun sdf(px: Float, py: Float): Float {
            val qx = kotlin.math.abs(px) - halfW + r
            val qy = kotlin.math.abs(py) - halfH + r
            val mx = if (qx > 0f) qx else 0f
            val my = if (qy > 0f) qy else 0f
            val inside = if (qx > qy) qx else qy
            return (if (inside < 0f) inside else 0f) + kotlin.math.sqrt(mx * mx + my * my) - r
        }

        for (y in 0 until h) {
            val py = (y + 0.5f) - halfH
            val row = y * w
            for (x in 0 until w) {
                val px = (x + 0.5f) - halfW
                val idx = row + x
                val d = sdf(px, py)
                val tRim = ((d + bevelPx) / bevelPx).coerceIn(0f, 1f)
                val rimMask = tRim * tRim * (3f - 2f * tRim)
                var nx = 0f
                var ny = -1f
                if (rimMask > 0.01f) {
                    val dx = sdf(px + 1f, py) - sdf(px - 1f, py)
                    val dy = sdf(px, py + 1f) - sdf(px, py - 1f)
                    val glen = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (glen > 0.0001f) {
                        nx = dx / glen
                        ny = dy / glen
                    }
                }
                val refract = rimMask * rimMask * 3.0f * min(glassAmt, 2.2f)
                lutSx[idx] = (x - nx * refract).toInt().coerceIn(0, w - 1)
                lutSy[idx] = (y - ny * refract).toInt().coerceIn(0, h - 1)
                val disp = rimMask * 0.90f * min(glassAmt, 2.0f)
                if (disp > 0.12f) {
                    lutRsx[idx] = (x - nx * (refract + disp)).toInt().coerceIn(0, w - 1)
                    lutRsy[idx] = (y - ny * (refract + disp)).toInt().coerceIn(0, h - 1)
                    lutBsx[idx] = (x - nx * (refract - disp)).toInt().coerceIn(0, w - 1)
                    lutBsy[idx] = (y - ny * (refract - disp)).toInt().coerceIn(0, h - 1)
                    lutDMix[idx] = (0.42f * rimMask * min(glassAmt, 1.5f)).coerceIn(0f, 0.55f)
                } else {
                    lutDMix[idx] = 0f
                }
                val topLeft = (nx * lDirX + ny * lDirY).coerceIn(0f, 1f)
                val botRight = (-nx * lDirX - ny * lDirY).coerceIn(0f, 1f)
                lutInnerGlow[idx] = rimMask * (0.14f * topLeft + 0.06f * botRight) * borderAmt * min(glassAmt, 1.8f)
            }
        }
    }

    private fun applyLiquidGlassOptics(src: IntArray, dst: IntArray, w: Int, h: Int, radiusPx: Float, intensity: Float, border: Float) {
        if (w <= 4 || h <= 4) return
        ensureOpticsLut(w, h, radiusPx, intensity, border)
        val glassAmt = intensity.coerceIn(0f, 3.0f)
        val vib = 1.24f + 0.18f * min(glassAmt, 1.5f)
        val sheenMix = 0.010f
        val len = w * h

        for (idx in 0 until len) {
            val base = src[lutSy[idx] * w + lutSx[idx]]
            var rf = ((base shr 16) and 0xFF) / 255f
            var gf = ((base shr 8) and 0xFF) / 255f
            var bf = (base and 0xFF) / 255f

            val dMix = lutDMix[idx]
            if (dMix > 0.01f) {
                val rSample = ((src[lutRsy[idx] * w + lutRsx[idx]] shr 16) and 0xFF) / 255f
                val bSample = (src[lutBsy[idx] * w + lutBsx[idx]] and 0xFF) / 255f
                rf += (rSample - rf) * dMix
                bf += (bSample - bf) * dMix
            }

            val luma = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
            rf = ((luma + (rf - luma) * vib - 0.5f) * 1.06f + 0.5f).coerceIn(0f, 1f)
            gf = ((luma + (gf - luma) * vib - 0.5f) * 1.06f + 0.5f).coerceIn(0f, 1f)
            bf = ((luma + (bf - luma) * vib - 0.5f) * 1.06f + 0.5f).coerceIn(0f, 1f)

            rf += (0.98f - rf) * sheenMix
            gf += (0.99f - gf) * sheenMix
            bf += (1.0f - bf) * sheenMix

            val innerGlow = lutInnerGlow[idx]
            rf = (rf + innerGlow).coerceIn(0f, 1f)
            gf = (gf + innerGlow).coerceIn(0f, 1f)
            bf = (bf + innerGlow).coerceIn(0f, 1f)

            dst[idx] = (0xFF shl 24) or
                ((rf * 255f).toInt() shl 16) or
                ((gf * 255f).toInt() shl 8) or
                (bf * 255f).toInt()
        }
    }

    private fun captureAndBlur(source: View, w: Int, h: Int): Bitmap? {
        targetView.getLocationInWindow(targetLoc)
        source.getLocationInWindow(sourceLoc)
        val dx = (targetLoc[0] - sourceLoc[0]).toFloat()
        val dy = (targetLoc[1] - sourceLoc[1]).toFloat()

        // Skip capture if target doesn't overlap the source view vertically
        if (dy + h <= 0f || dy >= source.height.toFloat()) return null

        val scale = if (liquidGlass) 0.125f else 0.10f
        val maxW = if (liquidGlass) 96 else 96
        val maxH = if (liquidGlass) 48 else 48
        val bw = (w * scale).toInt().coerceIn(16, maxW)
        val bh = (h * scale).toInt().coerceIn(10, maxH)

        var bmp = scaledBitmap
        val now = android.os.SystemClock.uptimeMillis()
        if (bmp != null && bmp.width == bw && bmp.height == bh && (now - lastCaptureMs) < 33L) {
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
            val opaqueFallback = Color.rgb(Color.red(fallbackBgColor), Color.green(fallbackBgColor), Color.blue(fallbackBgColor))
            bmp.eraseColor(opaqueFallback)
            val cSave = cc.save()
            cc.scale(bw.toFloat() / w.toFloat(), bh.toFloat() / h.toFloat())
            cc.translate(-dx, -dy)
            source.draw(cc)
            cc.restoreToCount(cSave)
            if (liquidGlass) {
                val len = bw * bh
                val pixels = blurPixels?.takeIf { it.size >= len } ?: IntArray(len).also { blurPixels = it }
                val tmp = blurTmp?.takeIf { it.size >= len } ?: IntArray(len).also { blurTmp = it }
                bmp.getPixels(pixels, 0, bw, 0, 0, bw, bh)
                boxBlurArrays(pixels, tmp, bw, bh, radius = 2)
                val rScaled = (min(cornerRadiusPx, min(w.toFloat(), h.toFloat()) * 0.5f) * (bw.toFloat() / w.toFloat()))
                applyLiquidGlassOptics(pixels, tmp, bw, bh, rScaled, glassIntensity, glassBorder)
                bmp.setPixels(tmp, 0, bw, 0, 0, bw, bh)
            } else if (aggressive) {
                fastBoxBlur(bmp, radius = 3)
                fastBoxBlur(bmp, radius = 2)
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
        boxBlurArrays(pixels, tmp, w, h, radius)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun boxBlurArrays(pixels: IntArray, tmp: IntArray, w: Int, h: Int, radius: Int) {
        if (w <= 2 || h <= 2 || radius <= 0) return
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
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        /** Upper bound on the pixels processed per glass surface per frame. */
        const val LENS_MAX_PIXELS = 72_000f
    }
}
