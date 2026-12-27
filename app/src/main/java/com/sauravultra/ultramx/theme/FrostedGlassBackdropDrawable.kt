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
    private val glassBorder: Float = 0.60f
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

    // Android 13+ (API 33) real GPU Liquid Glass AGSL shader matching VideoGlSurfaceView.kt
    private var runtimeShader: Any? = null
    private val shaderMatrix = android.graphics.Matrix()
    private val agslPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        if (liquidGlass && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            runtimeShader = runCatching {
                android.graphics.RuntimeShader(LIQUID_GLASS_AGSL)
            }.getOrNull()
        }
    }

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
                    Color.argb(82, 255, 255, 255),
                    Color.argb(12, 255, 255, 255),
                    Color.TRANSPARENT,
                    Color.argb(24, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.20f, 0.55f, 1f),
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

        val r = min(cornerRadiusPx, min(w.toFloat(), h.toFloat()) * 0.5f)
        val source = backdropSourceProvider()
        val bmp = if (source != null && source.visibility == View.VISIBLE && source.width > 0 && source.height > 0) {
            captureAndBlur(source, w, h)
        } else {
            null
        }

        // Fast GPU AGSL Liquid Glass path on Android 13+ (identical optics to VideoGlSurfaceView.kt)
        if (liquidGlass && bmp != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val rs = runtimeShader as? android.graphics.RuntimeShader
            if (rs != null) {
                val drewAgsl = runCatching {
                    val bShader = android.graphics.BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    shaderMatrix.reset()
                    shaderMatrix.setScale(w.toFloat() / bmp.width.toFloat(), h.toFloat() / bmp.height.toFloat())
                    shaderMatrix.postTranslate(boundsF.left, boundsF.top)
                    bShader.setLocalMatrix(shaderMatrix)
                    rs.setInputShader("uInput", bShader)
                    rs.setFloatUniform("uSize", w.toFloat(), h.toFloat())
                    rs.setFloatUniform("uOffset", boundsF.left, boundsF.top)
                    rs.setFloatUniform("uRadius", r)
                    rs.setFloatUniform("uIntensity", glassIntensity.coerceIn(0f, 3.0f))
                    rs.setFloatUniform("uBorder", glassBorder.coerceIn(0f, 1.0f))
                    agslPaint.shader = rs
                    val save = canvas.save()
                    canvas.clipPath(clipPath)
                    canvas.drawRoundRect(boundsF, r, r, agslPaint)
                    canvas.restoreToCount(save)
                    true
                }.getOrDefault(false)
                if (drewAgsl) return
            }
        }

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

    companion object {
        private const val LIQUID_GLASS_AGSL = """
            uniform shader uInput;
            uniform float2 uSize;
            uniform float2 uOffset;
            uniform float uRadius;
            uniform float uIntensity;
            uniform float uBorder;

            float sdRoundedBox(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + float2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            half4 main(float2 fragCoord) {
                float2 local = fragCoord - uOffset;
                float2 halfSize = max(uSize * 0.5, float2(1.0));
                float2 p = local - halfSize;
                float d = sdRoundedBox(p, halfSize, uRadius);
                float glassAmt = clamp(uIntensity, 0.0, 3.0);
                float borderAmt = clamp(uBorder, 0.0, 1.0);

                float bevelPx = clamp(min(halfSize.x, halfSize.y) * 0.45, 10.0, 34.0);
                float rimMask = smoothstep(-bevelPx, 0.0, d);
                float eps = 2.0;
                float dx = sdRoundedBox(p + float2(eps, 0.0), halfSize, uRadius) - sdRoundedBox(p - float2(eps, 0.0), halfSize, uRadius);
                float dy = sdRoundedBox(p + float2(0.0, eps), halfSize, uRadius) - sdRoundedBox(p - float2(0.0, eps), halfSize, uRadius);
                float2 grad = float2(dx, dy);
                float glen = length(grad);
                float2 rimNormal = glen > 0.0001 ? grad / glen : float2(0.0, -1.0);

                // Curved-bezel optical lens refraction
                float refractPx = rimMask * rimMask * 14.0 * glassAmt;
                float2 samplePt = clamp(fragCoord - rimNormal * refractPx, uOffset + float2(1.0), uOffset + uSize - float2(1.0));
                half4 base4 = uInput.eval(samplePt);
                float3 base = float3(base4.rgb);

                // Subtle chromatic prism dispersion along curved glass lip
                float dispPx = rimMask * 2.8 * glassAmt;
                if (dispPx > 0.05) {
                    float rCh = float(uInput.eval(clamp(samplePt - rimNormal * dispPx, uOffset + float2(1.0), uOffset + uSize - float2(1.0))).r);
                    float bCh = float(uInput.eval(clamp(samplePt + rimNormal * dispPx, uOffset + float2(1.0), uOffset + uSize - float2(1.0))).b);
                    float dMix = clamp(0.45 * rimMask * glassAmt, 0.0, 0.85);
                    base.r = mix(base.r, rCh, dMix);
                    base.b = mix(base.b, bCh, dMix);
                }

                // Liquid glass saturation vibrancy + airy sheen
                float luma = dot(base, float3(0.2126, 0.7152, 0.0722));
                float3 vibrant = clamp(mix(float3(luma), base, 1.16 + 0.14 * min(glassAmt, 1.5)), 0.0, 1.0);
                float3 frosted = mix(vibrant, float3(0.97), 0.06 + 0.04 * min(glassAmt, 1.5));

                // Directional Fresnel specular rim highlight (ColorOS 17 curved glass edge)
                float edgeLine = smoothstep(-3.2, -0.35, d);
                float topLeft = clamp(dot(rimNormal, normalize(float2(-0.62, -0.78))), 0.0, 1.0);
                float botRight = clamp(dot(rimNormal, normalize(float2(0.62, 0.78))), 0.0, 1.0);
                float spec = (edgeLine * (0.28 + 0.62 * topLeft + 0.26 * botRight) * borderAmt + rimMask * 0.07 * topLeft) * min(glassAmt, 1.8);
                frosted = clamp(frosted + float3(spec), 0.0, 1.0);

                float outA = max(float(base4.a), 0.86);
                return half4(half3(frosted * outA), half(outA));
            }
        """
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
            val opaqueFallback = Color.rgb(Color.red(fallbackBgColor), Color.green(fallbackBgColor), Color.blue(fallbackBgColor))
            bmp.eraseColor(opaqueFallback)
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
