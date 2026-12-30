package com.sauravultra.ultramx.player

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.sauravultra.ultramx.R

/**
 * Generates crisp, resolution-independent player UI icons for all 4 packs:
 *  0 = Stock (current flat vector icons tinted white)
 *  1 = Plumpy (soft rounded glossy white 3D-shaded icons)
 *  2 = Colorful Layered (vibrant multi-color dual-layer glassmorphic icons)
 *  3 = Accent Layered (dual-layer glassmorphic icons dynamically tinted with accent color)
 */
object PlayerIconPack {

    enum class IconType {
        BACK, PIP, FILTERS, AUDIO, SUBTITLES, ASPECT,
        PREV, REW10, PLAY, PAUSE, FWD10, NEXT
    }

    val PACK_LABELS = listOf("Stock", "Plumpy", "Colorful", "Accent", "iOS")

    fun getDrawable(
        context: Context,
        type: IconType,
        pack: Int,
        accentColor: Int,
        stockResId: Int
    ): Drawable? {
        return when (pack.coerceIn(0, 4)) {
            0 -> ContextCompat.getDrawable(context, stockResId)?.mutate()
            1 -> LayeredPlayerIconDrawable(type, style = 1, accent = accentColor)
            2 -> getColorfulGlyphDrawable(context, type) ?: LayeredPlayerIconDrawable(type, style = 2, accent = accentColor)
            3 -> getAccentGlyphDrawable(context, type, accentColor) ?: LayeredPlayerIconDrawable(type, style = 3, accent = accentColor)
            4 -> getIosGlyphDrawable(context, type, stockResId)
            else -> ContextCompat.getDrawable(context, stockResId)?.mutate()
        }
    }

    private fun getIosGlyphDrawable(context: Context, type: IconType, stockResId: Int): Drawable {
        return IosControlIconDrawable(type)
    }

    private class IosControlIconDrawable(private val type: IconType) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-rounded", Typeface.BOLD)
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val sc = s / 24f
            strokePaint.strokeWidth = 2.0f * sc
            fillPaint.pathEffect = CornerPathEffect(1.8f * sc)

            canvas.save()
            canvas.translate(cx, cy)
            when (type) {
                IconType.PLAY -> {
                    fillPaint.pathEffect = CornerPathEffect(2.4f * sc)
                    val p = Path().apply {
                        moveTo(-5.0f * sc, -7.8f * sc)
                        lineTo(7.4f * sc, 0f)
                        lineTo(-5.0f * sc, 7.8f * sc)
                        close()
                    }
                    canvas.drawPath(p, fillPaint)
                }
                IconType.PAUSE -> {
                    fillPaint.pathEffect = null
                    val rw = 4.2f * sc
                    val rh = 13.6f * sc
                    val gap = 2.4f * sc
                    val cr = 2.1f * sc
                    canvas.drawRoundRect(-gap - rw, -rh / 2f, -gap, rh / 2f, cr, cr, fillPaint)
                    canvas.drawRoundRect(gap, -rh / 2f, gap + rw, rh / 2f, cr, cr, fillPaint)
                }
                IconType.PREV -> {
                    fillPaint.pathEffect = CornerPathEffect(1.6f * sc)
                    val p = Path().apply {
                        moveTo(5.8f * sc, -5.8f * sc)
                        lineTo(-2.6f * sc, 0f)
                        lineTo(5.8f * sc, 5.8f * sc)
                        close()
                    }
                    canvas.drawPath(p, fillPaint)
                    fillPaint.pathEffect = null
                    canvas.drawRoundRect(-6.4f * sc, -5.8f * sc, -3.6f * sc, 5.8f * sc, 1.4f * sc, 1.4f * sc, fillPaint)
                }
                IconType.NEXT -> {
                    fillPaint.pathEffect = CornerPathEffect(1.6f * sc)
                    val p = Path().apply {
                        moveTo(-5.8f * sc, -5.8f * sc)
                        lineTo(2.6f * sc, 0f)
                        lineTo(-5.8f * sc, 5.8f * sc)
                        close()
                    }
                    canvas.drawPath(p, fillPaint)
                    fillPaint.pathEffect = null
                    canvas.drawRoundRect(3.6f * sc, -5.8f * sc, 6.4f * sc, 5.8f * sc, 1.4f * sc, 1.4f * sc, fillPaint)
                }
                IconType.REW10, IconType.FWD10 -> {
                    fillPaint.pathEffect = null
                    strokePaint.strokeWidth = 1.9f * sc
                    val r = 7.4f * sc
                    val rect = RectF(-r, -r, r, r)
                    if (type == IconType.REW10) {
                        canvas.drawArc(rect, -90f, 275f, false, strokePaint)
                        val tip = Path().apply {
                            moveTo(-1.2f * sc, -r - 2.7f * sc)
                            lineTo(-4.4f * sc, -r)
                            lineTo(-1.2f * sc, -r + 2.7f * sc)
                        }
                        canvas.drawPath(tip, strokePaint)
                    } else {
                        canvas.drawArc(rect, -90f, -275f, false, strokePaint)
                        val tip = Path().apply {
                            moveTo(1.2f * sc, -r - 2.7f * sc)
                            lineTo(4.4f * sc, -r)
                            lineTo(1.2f * sc, -r + 2.7f * sc)
                        }
                        canvas.drawPath(tip, strokePaint)
                    }
                    textPaint.textSize = 7.4f * sc
                    canvas.drawText("10", 0f, 2.7f * sc, textPaint)
                }
                IconType.BACK -> {
                    strokePaint.strokeWidth = 2.4f * sc
                    val p = Path().apply {
                        moveTo(3.2f * sc, -6.5f * sc)
                        lineTo(-3.4f * sc, 0f)
                        lineTo(3.2f * sc, 6.5f * sc)
                    }
                    canvas.drawPath(p, strokePaint)
                }
                IconType.PIP -> {
                    fillPaint.pathEffect = null
                    canvas.drawRoundRect(-7.5f * sc, -5.5f * sc, 7.5f * sc, 5.5f * sc, 2.2f * sc, 2.2f * sc, strokePaint)
                    canvas.drawRoundRect(0.2f * sc, -0.4f * sc, 5.6f * sc, 3.8f * sc, 1.3f * sc, 1.3f * sc, fillPaint)
                }
                IconType.AUDIO -> {
                    fillPaint.pathEffect = null
                    val bars = listOf(-5.5f to 4.5f, -1.8f to 9.5f, 1.8f to 6.5f, 5.5f to 11.5f)
                    bars.forEach { (x, hh) ->
                        canvas.drawRoundRect(
                            (x - 1.15f) * sc, -hh / 2f * sc, (x + 1.15f) * sc, hh / 2f * sc,
                            1.15f * sc, 1.15f * sc, fillPaint
                        )
                    }
                }
                IconType.SUBTITLES -> {
                    fillPaint.pathEffect = null
                    canvas.drawRoundRect(-7.8f * sc, -5.6f * sc, 7.8f * sc, 5.6f * sc, 2.4f * sc, 2.4f * sc, strokePaint)
                    canvas.drawRoundRect(-4.6f * sc, -1.2f * sc, 4.6f * sc, 0.7f * sc, 0.9f * sc, 0.9f * sc, fillPaint)
                    canvas.drawRoundRect(-4.6f * sc, 1.9f * sc, 1.8f * sc, 3.6f * sc, 0.85f * sc, 0.85f * sc, fillPaint)
                }
                IconType.FILTERS -> {
                    fillPaint.pathEffect = null
                    val lines = listOf(-4.8f to -2.2f, 0f to 3.4f, 4.8f to -0.8f)
                    lines.forEach { (y, knobX) ->
                        canvas.drawLine(-7f * sc, y * sc, 7f * sc, y * sc, strokePaint)
                        canvas.drawCircle(knobX * sc, y * sc, 2.4f * sc, fillPaint)
                    }
                }
                IconType.ASPECT -> {
                    fillPaint.pathEffect = null
                    val e = 6.8f * sc
                    val l = 3.2f * sc
                    canvas.drawLine(-e, -e, -e + l, -e, strokePaint)
                    canvas.drawLine(-e, -e, -e, -e + l, strokePaint)
                    canvas.drawLine(e, -e, e - l, -e, strokePaint)
                    canvas.drawLine(e, -e, e, -e + l, strokePaint)
                    canvas.drawLine(-e, e, -e + l, e, strokePaint)
                    canvas.drawLine(-e, e, -e, e - l, strokePaint)
                    canvas.drawLine(e, e, e - l, e, strokePaint)
                    canvas.drawLine(e, e, e, e - l, strokePaint)
                }
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            fillPaint.alpha = alpha
            strokePaint.alpha = alpha
            textPaint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            strokePaint.colorFilter = colorFilter
            textPaint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private val accentBitmapCache = android.util.LruCache<String, Bitmap>(32)

    private fun getColorfulResSpec(type: IconType): Pair<Int, Boolean> = when (type) {
        IconType.BACK -> Pair(R.drawable.ic_cl_back, false)
        IconType.PIP -> Pair(R.drawable.ic_cl_pip, false)
        IconType.FILTERS -> Pair(R.drawable.ic_cl_filters, false)
        IconType.AUDIO -> Pair(R.drawable.ic_cl_audio, false)
        IconType.SUBTITLES -> Pair(R.drawable.ic_cl_subtitles, false)
        IconType.ASPECT -> Pair(R.drawable.ic_cl_aspect, false)
        IconType.PREV -> Pair(R.drawable.ic_cl_prev, true) // |▶ mirrored -> |◀
        IconType.REW10 -> Pair(R.drawable.ic_cl_rew10, false)
        IconType.PLAY -> Pair(R.drawable.ic_cl_play, false)
        IconType.PAUSE -> Pair(R.drawable.ic_cl_pause, false)
        IconType.FWD10 -> Pair(R.drawable.ic_cl_fwd10, false)
        IconType.NEXT -> Pair(R.drawable.ic_cl_next, false)
    }

    private class NormalizedGlyphDrawable(
        private val inner: Drawable,
        private val mirrorX: Boolean,
        private val scale: Float,
        private val offsetXFrac: Float,
        private val offsetYFrac: Float
    ) : Drawable() {
        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            canvas.save()
            canvas.translate(w * offsetXFrac, h * offsetYFrac)
            val sx = if (mirrorX) -scale else scale
            canvas.scale(sx, scale, bounds.exactCenterX(), bounds.exactCenterY())
            inner.bounds = bounds
            inner.draw(canvas)
            canvas.restore()
        }
        override fun setAlpha(alpha: Int) { inner.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { inner.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    // Measured from drawable-nodpi/ic_cl_*.webp (192x192 canvases):
    //   ic_cl_prev  : 148x144 (77.1% x 75.0%), center (99.5, 101.5)
    //   ic_cl_next  : 145x140 (75.5% x 72.9%), center (101.0, 103.5)
    //   ic_cl_rew10 : 165x167 (85.9% x 87.0%), center (91.0, 92.0)
    //   ic_cl_fwd10 : 145x163 (75.5% x 84.9%), center (111.0, 92.0)
    private fun wrapNormalizedGlyph(type: IconType, dr: Drawable, mirrorX: Boolean): Drawable {
        return when (type) {
            IconType.PREV -> NormalizedGlyphDrawable(dr, mirrorX, 1.0f, 0.018f, -0.028f)
            IconType.NEXT -> NormalizedGlyphDrawable(dr, mirrorX, 1.03f, -0.026f, -0.039f)
            IconType.REW10 -> NormalizedGlyphDrawable(dr, mirrorX, 1.0f, 0.026f, 0.021f)
            IconType.FWD10 -> NormalizedGlyphDrawable(dr, mirrorX, 1.10f, -0.078f, 0.021f)
            else -> if (mirrorX) MirroredGlyphDrawable(dr) else dr
        }
    }

    private fun getWhiteGlyphDrawable(context: Context, type: IconType): Drawable? {
        val (resId, mirrorX) = getColorfulResSpec(type)
        val dr = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
        dr.colorFilter = android.graphics.PorterDuffColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
        return wrapNormalizedGlyph(type, dr, mirrorX)
    }

    private fun getColorfulGlyphDrawable(context: Context, type: IconType): Drawable? {
        val (resId, mirrorX) = getColorfulResSpec(type)
        val dr = ContextCompat.getDrawable(context, resId)?.mutate() ?: return null
        return wrapNormalizedGlyph(type, dr, mirrorX)
    }

    private fun getAccentGlyphDrawable(context: Context, type: IconType, accentColor: Int): Drawable? {
        val (resId, mirrorX) = getColorfulResSpec(type)
        val bmp = getAccentTintedBitmap(context, resId, accentColor) ?: return null
        val dr = android.graphics.drawable.BitmapDrawable(context.resources, bmp)
        return wrapNormalizedGlyph(type, dr, mirrorX)
    }

    private fun getAccentTintedBitmap(context: Context, resId: Int, accentColor: Int): Bitmap? {
        val key = "${resId}_${accentColor}"
        accentBitmapCache.get(key)?.let { return it }
        return runCatching {
            val src = BitmapFactory.decodeResource(context.resources, resId) ?: return null
            val w = src.width
            val h = src.height
            val pixels = IntArray(w * h)
            src.getPixels(pixels, 0, w, 0, 0, w, h)

            val accentHsv = FloatArray(3)
            Color.colorToHSV(accentColor, accentHsv)
            val targetHue = accentHsv[0]
            val targetSatScale = accentHsv[1].coerceIn(0.45f, 1.0f)
            val hsv = FloatArray(3)

            for (i in pixels.indices) {
                val c = pixels[i]
                val a = Color.alpha(c)
                if (a == 0) continue
                Color.colorToHSV(c, hsv)
                val sat = hsv[1]
                // Keep pure white text (HW+, HW, SW, 10) & bright frosted rims crisp white!
                if (sat > 0.08f) {
                    hsv[0] = targetHue
                    hsv[1] = (sat * (0.85f + 0.15f * targetSatScale)).coerceIn(0f, 1f)
                    pixels[i] = Color.HSVToColor(a, hsv)
                }
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888).also {
                accentBitmapCache.put(key, it)
            }
        }.getOrNull()
    }

    private class MirroredGlyphDrawable(private val inner: Drawable) : Drawable() {
        override fun draw(canvas: Canvas) {
            if (bounds.width() <= 0 || bounds.height() <= 0) return
            canvas.save()
            canvas.scale(-1f, 1f, bounds.exactCenterX(), bounds.exactCenterY())
            inner.bounds = bounds
            inner.draw(canvas)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) { inner.alpha = alpha }
        override fun setColorFilter(colorFilter: ColorFilter?) { inner.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    fun isArtIconPack(pack: Int): Boolean = false

    fun isColoredPack(pack: Int): Boolean = pack == 2 || pack == 3

    fun getDecoderTextColor(pack: Int): Int = if (pack == 1) Color.parseColor("#1E293B") else Color.WHITE

    fun getDecoderPillBackground(pack: Int, accentColor: Int, d: Float): Drawable {
        val accentLight = ColorUtils.blendARGB(accentColor, Color.WHITE, 0.22f)
        val accentDark = ColorUtils.blendARGB(accentColor, Color.BLACK, 0.18f)
        return when (pack.coerceIn(0, 3)) {
            1 -> android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.WHITE, Color.parseColor("#D8DEE9"))
            ).apply {
                cornerRadius = 999f * d
                setStroke((1.1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 220))
            }
            2 -> {
                val backLayer = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor("#F472B6"), Color.parseColor("#7C3AED"))
                ).apply { cornerRadius = 999f * d }
                val frontLayer = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, 90),
                        ColorUtils.setAlphaComponent(Color.parseColor("#EC4899"), 165)
                    )
                ).apply {
                    cornerRadius = 999f * d
                    setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 200))
                }
                android.graphics.drawable.LayerDrawable(arrayOf(backLayer, frontLayer)).apply {
                    setLayerInset(1, (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
                }
            }
            3 -> {
                val backLayer = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(accentLight, accentDark)
                ).apply { cornerRadius = 999f * d }
                val frontLayer = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, 84),
                        ColorUtils.setAlphaComponent(accentColor, 175)
                    )
                ).apply {
                    cornerRadius = 999f * d
                    setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 195))
                }
                android.graphics.drawable.LayerDrawable(arrayOf(backLayer, frontLayer)).apply {
                    setLayerInset(1, (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
                }
            }
            else -> android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(accentLight, accentColor)
            ).apply {
                cornerRadius = 999f * d
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 55))
            }
        }
    }

    fun getDecoderIconDrawable(
        label: String,
        pack: Int,
        accentColor: Int,
        context: Context? = null
    ): Drawable {
        if ((pack == 2 || pack == 3) && context != null) {
            val resId = when (label.uppercase()) {
                "HW+" -> R.drawable.ic_cl_hw_plus
                "SW" -> R.drawable.ic_cl_sw
                else -> R.drawable.ic_cl_hw
            }
            if (pack == 2) {
                ContextCompat.getDrawable(context, resId)?.mutate()?.let { return it }
            } else {
                getAccentTintedBitmap(context, resId, accentColor)?.let {
                    return android.graphics.drawable.BitmapDrawable(context.resources, it)
                }
            }
        }
        return LayeredDecoderChipDrawable(label, pack.coerceIn(0, 4), accentColor)
    }

    private class LayeredDecoderChipDrawable(
        private val label: String,
        private val packStyle: Int,
        private val accent: Int
    ) : Drawable() {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val txtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            val cx = bounds.centerX().toFloat()
            val cy = bounds.centerY().toFloat()
            canvas.save()
            val scale = s / 24f
            canvas.translate(cx - 12f * scale, cy - 12f * scale)
            canvas.scale(scale, scale)

            val isLayered = packStyle == 2 || packStyle == 3
            val chipColors = when (packStyle) {
                1 -> intArrayOf(Color.WHITE, Color.parseColor("#CBD5E1"))
                2 -> intArrayOf(Color.parseColor("#FB7185"), Color.parseColor("#DB2777"))
                3 -> intArrayOf(
                    ColorUtils.blendARGB(accent, Color.WHITE, 0.20f),
                    ColorUtils.blendARGB(accent, Color.BLACK, 0.16f)
                )
                else -> intArrayOf(Color.WHITE, Color.WHITE)
            }
            val pinColor = when (packStyle) {
                1 -> Color.parseColor("#E2E8F0")
                2 -> Color.parseColor("#F472B6")
                3 -> ColorUtils.blendARGB(accent, Color.WHITE, 0.28f)
                else -> Color.WHITE
            }
            strokePaint.color = pinColor
            strokePaint.strokeWidth = 1.45f
            val pinOffsets = floatArrayOf(8.2f, 12f, 15.8f)
            pinOffsets.forEach { p ->
                canvas.drawLine(p, 2.8f, p, 5.8f, strokePaint)
                canvas.drawLine(p, 18.2f, p, 21.2f, strokePaint)
                canvas.drawLine(2.8f, p, 5.8f, p, strokePaint)
                canvas.drawLine(18.2f, p, 21.2f, p, strokePaint)
            }

            val bodyRect = RectF(5.5f, 5.5f, 18.5f, 18.5f)
            fillPaint.style = Paint.Style.FILL
            if (packStyle == 0) {
                fillPaint.shader = null
                fillPaint.color = Color.TRANSPARENT
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = 1.7f
                canvas.drawRoundRect(bodyRect, 2.4f, 2.4f, strokePaint)
            } else if (packStyle == 4) {
                fillPaint.shader = null
                fillPaint.color = Color.WHITE
                canvas.drawRoundRect(bodyRect, 3.6f, 3.6f, fillPaint)
            } else {
                fillPaint.shader = LinearGradient(5.5f, 5.5f, 18.5f, 18.5f, chipColors, null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(bodyRect, 2.6f, 2.6f, fillPaint)
                fillPaint.shader = null
                if (packStyle == 1) {
                    strokePaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 210)
                    strokePaint.strokeWidth = 0.6f
                    canvas.drawRoundRect(bodyRect, 2.6f, 2.6f, strokePaint)
                }
            }

            txtPaint.color = if (packStyle == 1 || packStyle == 4) Color.parseColor("#1E293B") else Color.WHITE
            txtPaint.textSize = when (label.length) {
                1, 2 -> 6.0f
                else -> 4.9f
            }
            val fm = txtPaint.fontMetrics
            val textY = 12f - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(label, 12f, textY, txtPaint)

            if (isLayered) {
                val frostRect = RectF(13.4f, 13.4f, 20.6f, 20.6f)
                fillPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 145)
                canvas.drawRoundRect(frostRect, 1.8f, 1.8f, fillPaint)
                strokePaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 225)
                strokePaint.strokeWidth = 0.55f
                canvas.drawRoundRect(frostRect, 1.8f, 1.8f, strokePaint)
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class LayeredPlayerIconDrawable(
        private val type: IconType,
        private val style: Int, // 1=Plumpy, 2=Colorful, 3=Accent
        private val accent: Int
    ) : Drawable() {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        private fun backLayerColors(): IntArray = when (style) {
            1 -> intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#D8DEE9"))
            2 -> when (type) {
                IconType.BACK, IconType.PREV, IconType.NEXT ->
                    intArrayOf(Color.parseColor("#818CF8"), Color.parseColor("#4F46E5"))
                IconType.PIP ->
                    intArrayOf(Color.parseColor("#38BDF8"), Color.parseColor("#2563EB"))
                IconType.FILTERS ->
                    intArrayOf(Color.parseColor("#F472B6"), Color.parseColor("#A855F7"))
                IconType.AUDIO ->
                    intArrayOf(Color.parseColor("#A78BFA"), Color.parseColor("#6366F1"))
                IconType.SUBTITLES ->
                    intArrayOf(Color.parseColor("#FB7185"), Color.parseColor("#EC4899"))
                IconType.ASPECT ->
                    intArrayOf(Color.parseColor("#FB923C"), Color.parseColor("#F97316"))
                IconType.REW10, IconType.FWD10 ->
                    intArrayOf(Color.parseColor("#F472B6"), Color.parseColor("#C026D3"))
                IconType.PLAY, IconType.PAUSE ->
                    intArrayOf(Color.parseColor("#FB7185"), Color.parseColor("#E11D48"))
            }
            else -> intArrayOf(
                ColorUtils.blendARGB(accent, Color.WHITE, 0.18f),
                ColorUtils.blendARGB(accent, Color.BLACK, 0.16f)
            )
        }

        private fun frontFillColor(): Int = when (style) {
            1 -> Color.WHITE
            2, 3 -> ColorUtils.setAlphaComponent(Color.WHITE, 215)
            else -> Color.WHITE
        }

        override fun draw(canvas: Canvas) {
            val w = bounds.width().toFloat()
            val h = bounds.height().toFloat()
            if (w <= 0f || h <= 0f) return
            val s = minOf(w, h)
            val cx = bounds.centerX().toFloat()
            val cy = bounds.centerY().toFloat()

            canvas.save()
            // Normalize drawing space to 0..24 around center
            val scale = s / 24f
            canvas.translate(cx - 12f * scale, cy - 12f * scale)
            canvas.scale(scale, scale)

            val gradColors = backLayerColors()
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(4f, 4f, 20f, 20f, gradColors, null, Shader.TileMode.CLAMP)

            val isLayered = style == 2 || style == 3
            val frontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = frontFillColor()
                if (this@LayeredPlayerIconDrawable.style == 1) {
                    setShadowLayer(1.6f, 0f, 0.9f, Color.argb(115, 0, 0, 0))
                    shader = LinearGradient(0f, 4f, 0f, 20f, Color.WHITE, Color.parseColor("#DCE3EC"), Shader.TileMode.CLAMP)
                }
            }
            val rimStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = if (this@LayeredPlayerIconDrawable.style == 1) 0.45f else 0.5f
                color = ColorUtils.setAlphaComponent(Color.WHITE, if (this@LayeredPlayerIconDrawable.style == 1) 180 else 190)
            }

            when (type) {
                IconType.BACK -> {
                    if (isLayered) {
                        drawArrowLeft(canvas, 13.5f, 12f, paint)
                    }
                    drawArrowLeft(canvas, if (isLayered) 10.5f else 12f, 12f, if (style == 1) frontPaint else frontPaint)
                    if (isLayered) drawArrowLeft(canvas, 10.5f, 12f, rimStroke)
                }
                IconType.PIP -> {
                    val backR = RectF(4.2f, 5.5f, 16.5f, 14.5f)
                    val frontR = RectF(8.5f, 10.2f, 19.8f, 18.2f)
                    if (isLayered) {
                        canvas.drawRoundRect(backR, 2.2f, 2.2f, paint)
                        canvas.drawRoundRect(frontR, 2.0f, 2.0f, frontPaint)
                        canvas.drawRoundRect(frontR, 2.0f, 2.0f, rimStroke)
                    } else {
                        val outer = RectF(3.5f, 5.5f, 20.5f, 18.5f)
                        strokePaint.color = Color.WHITE
                        strokePaint.strokeWidth = 2.1f
                        canvas.drawRoundRect(outer, 2.6f, 2.6f, strokePaint)
                        canvas.drawRoundRect(RectF(11.5f, 11.5f, 18.2f, 16.4f), 1.4f, 1.4f, frontPaint)
                    }
                }
                IconType.FILTERS -> {
                    if (isLayered) {
                        canvas.drawCircle(9.8f, 13.2f, 5.2f, paint)
                    }
                    path.reset()
                    path.addCircle(if (isLayered) 12.8f else 12f, 12f, 7.2f, Path.Direction.CW)
                    val pUse = if (style == 1) frontPaint else frontPaint
                    canvas.drawPath(path, pUse)
                    if (isLayered) {
                        canvas.drawCircle(12.8f, 12f, 7.2f, rimStroke)
                    }
                    // Palette color dots
                    val dotP = Paint(Paint.ANTI_ALIAS_FLAG)
                    dotP.color = if (style == 1) Color.parseColor("#64748B") else gradColors[1]
                    canvas.drawCircle(if (isLayered) 10.5f else 9.5f, 9.8f, 1.3f, dotP)
                    dotP.color = if (style == 1) Color.parseColor("#475569") else gradColors[0]
                    canvas.drawCircle(if (isLayered) 13.8f else 13f, 8.6f, 1.3f, dotP)
                    dotP.color = if (style == 1) Color.parseColor("#334155") else gradColors[1]
                    canvas.drawCircle(if (isLayered) 16.2f else 15.6f, 11.2f, 1.3f, dotP)
                    canvas.drawCircle(if (isLayered) 14.5f else 13.8f, 14.8f, 1.8f, dotP)
                }
                IconType.AUDIO -> {
                    if (isLayered) {
                        canvas.drawCircle(8.6f, 16.8f, 3.2f, paint)
                        canvas.drawRoundRect(RectF(10.6f, 5.2f, 13.2f, 16.8f), 1.3f, 1.3f, paint)
                        canvas.drawRoundRect(RectF(10.6f, 5.2f, 17.8f, 8.4f), 1.3f, 1.3f, paint)
                    }
                    val shift = if (isLayered) 1.0f else 0f
                    canvas.drawCircle(9.0f + shift, 16.8f, 3.0f, frontPaint)
                    canvas.drawRoundRect(RectF(10.8f + shift, 6.2f, 13.2f + shift, 16.8f), 1.2f, 1.2f, frontPaint)
                    canvas.drawRoundRect(RectF(10.8f + shift, 6.2f, 17.2f + shift, 9.0f), 1.2f, 1.2f, frontPaint)
                    if (isLayered) {
                        canvas.drawCircle(9.0f + shift, 16.8f, 3.0f, rimStroke)
                    }
                }
                IconType.SUBTITLES -> {
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(3.5f, 4.8f, 15.8f, 13.8f), 2.4f, 2.4f, paint)
                    }
                    val bubble = RectF(if (isLayered) 6.2f else 3.8f, if (isLayered) 7.4f else 5.8f, 20.2f, 17.8f)
                    canvas.drawRoundRect(bubble, 2.6f, 2.6f, frontPaint)
                    // Little speech tail
                    path.reset()
                    path.moveTo(bubble.left + 3f, bubble.bottom - 0.5f)
                    path.lineTo(bubble.left + 1.5f, bubble.bottom + 2.8f)
                    path.lineTo(bubble.left + 7f, bubble.bottom - 0.5f)
                    path.close()
                    canvas.drawPath(path, frontPaint)
                    if (isLayered) canvas.drawRoundRect(bubble, 2.6f, 2.6f, rimStroke)
                    // Subtitle lines
                    val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (this@LayeredPlayerIconDrawable.style == 1) Color.parseColor("#475569") else ColorUtils.setAlphaComponent(gradColors[1], 190)
                        strokeWidth = 1.3f
                        strokeCap = Paint.Cap.ROUND
                    }
                    val lx = bubble.left + 2.4f
                    val rx = bubble.right - 2.4f
                    canvas.drawLine(lx, bubble.top + 3.2f, rx, bubble.top + 3.2f, lineP)
                    canvas.drawLine(lx, bubble.top + 5.8f, rx - 2.2f, bubble.top + 5.8f, lineP)
                    canvas.drawLine(lx, bubble.top + 8.3f, rx - 4.5f, bubble.top + 8.3f, lineP)
                }
                IconType.ASPECT -> {
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(6.2f, 6.2f, 17.8f, 17.8f), 2.5f, 2.5f, paint)
                    }
                    strokePaint.color = if (style == 1) Color.WHITE else ColorUtils.setAlphaComponent(Color.WHITE, 230)
                    strokePaint.strokeWidth = 2.0f
                    val m = 4.2f
                    val l = 4.2f
                    // 4 rounded corners
                    canvas.drawLine(m, m, m + l, m, strokePaint)
                    canvas.drawLine(m, m, m, m + l, strokePaint)
                    canvas.drawLine(24f - m, m, 24f - m - l, m, strokePaint)
                    canvas.drawLine(24f - m, m, 24f - m, m + l, strokePaint)
                    canvas.drawLine(m, 24f - m, m + l, 24f - m, strokePaint)
                    canvas.drawLine(m, 24f - m, m, 24f - m - l, strokePaint)
                    canvas.drawLine(24f - m, 24f - m, 24f - m - l, 24f - m, strokePaint)
                    canvas.drawLine(24f - m, 24f - m, 24f - m, 24f - m - l, strokePaint)
                }
                IconType.PREV -> {
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(5.5f, 6.0f, 8.2f, 18.0f), 1.3f, 1.3f, paint)
                        drawPlayTriangleLeft(canvas, 13.5f, 12f, 5.4f, paint)
                    } else {
                        canvas.drawRoundRect(RectF(5.4f, 6.0f, 8.2f, 18.0f), 1.4f, 1.4f, frontPaint)
                    }
                    drawPlayTriangleLeft(canvas, if (isLayered) 14.5f else 13.8f, 12f, 5.0f, frontPaint)
                    if (isLayered) drawPlayTriangleLeft(canvas, 14.5f, 12f, 5.0f, rimStroke)
                }
                IconType.NEXT -> {
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(15.8f, 6.0f, 18.5f, 18.0f), 1.3f, 1.3f, paint)
                        drawPlayTriangleRight(canvas, 10.5f, 12f, 5.4f, paint)
                    } else {
                        canvas.drawRoundRect(RectF(15.8f, 6.0f, 18.6f, 18.0f), 1.4f, 1.4f, frontPaint)
                    }
                    drawPlayTriangleRight(canvas, if (isLayered) 9.5f else 10.2f, 12f, 5.0f, frontPaint)
                    if (isLayered) drawPlayTriangleRight(canvas, 9.5f, 12f, 5.0f, rimStroke)
                }
                IconType.REW10 -> drawSeek10(canvas, forward = false, backPaint = paint, frontPaint = frontPaint, isLayered = isLayered)
                IconType.FWD10 -> drawSeek10(canvas, forward = true, backPaint = paint, frontPaint = frontPaint, isLayered = isLayered)
                IconType.PLAY -> {
                    if (isLayered) {
                        drawPlayTriangleRight(canvas, 10.2f, 12f, 6.8f, paint)
                    }
                    drawPlayTriangleRight(canvas, if (isLayered) 13.2f else 12.6f, 12f, 6.4f, frontPaint)
                    if (isLayered) drawPlayTriangleRight(canvas, 13.2f, 12f, 6.4f, rimStroke)
                }
                IconType.PAUSE -> {
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(6.2f, 5.8f, 10.6f, 18.2f), 2.0f, 2.0f, paint)
                        canvas.drawRoundRect(RectF(12.2f, 5.8f, 16.6f, 18.2f), 2.0f, 2.0f, paint)
                    }
                    val dx = if (isLayered) 1.2f else 0f
                    canvas.drawRoundRect(RectF(6.8f + dx, 6.0f, 10.6f + dx, 18.0f), 1.9f, 1.9f, frontPaint)
                    canvas.drawRoundRect(RectF(13.4f + dx, 6.0f, 17.2f + dx, 18.0f), 1.9f, 1.9f, frontPaint)
                    if (isLayered) {
                        canvas.drawRoundRect(RectF(6.8f + dx, 6.0f, 10.6f + dx, 18.0f), 1.9f, 1.9f, rimStroke)
                        canvas.drawRoundRect(RectF(13.4f + dx, 6.0f, 17.2f + dx, 18.0f), 1.9f, 1.9f, rimStroke)
                    }
                }
            }
            canvas.restore()
        }

        private fun drawArrowLeft(canvas: Canvas, cx: Float, cy: Float, p: Paint) {
            val prevEffect = p.pathEffect
            p.pathEffect = CornerPathEffect(1.0f)
            path.reset()
            path.moveTo(cx - 6.6f, cy)
            path.lineTo(cx + 0.3f, cy - 6.2f)
            path.lineTo(cx + 0.3f, cy - 2.6f)
            path.lineTo(cx + 6.4f, cy - 2.6f)
            path.lineTo(cx + 6.4f, cy + 2.6f)
            path.lineTo(cx + 0.3f, cy + 2.6f)
            path.lineTo(cx + 0.3f, cy + 6.2f)
            path.close()
            canvas.drawPath(path, p)
            p.pathEffect = prevEffect
        }

        private fun drawPlayTriangleRight(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            val prevEffect = p.pathEffect
            p.pathEffect = CornerPathEffect(1.4f)
            path.reset()
            path.moveTo(cx - r * 0.72f, cy - r * 0.92f)
            path.lineTo(cx + r * 0.92f, cy)
            path.lineTo(cx - r * 0.72f, cy + r * 0.92f)
            path.close()
            canvas.drawPath(path, p)
            p.pathEffect = prevEffect
        }

        private fun drawPlayTriangleLeft(canvas: Canvas, cx: Float, cy: Float, r: Float, p: Paint) {
            val prevEffect = p.pathEffect
            p.pathEffect = CornerPathEffect(1.4f)
            path.reset()
            path.moveTo(cx + r * 0.72f, cy - r * 0.92f)
            path.lineTo(cx - r * 0.92f, cy)
            path.lineTo(cx + r * 0.72f, cy + r * 0.92f)
            path.close()
            canvas.drawPath(path, p)
            p.pathEffect = prevEffect
        }

        private fun drawSeek10(canvas: Canvas, forward: Boolean, backPaint: Paint, frontPaint: Paint, isLayered: Boolean) {
            strokePaint.color = Color.WHITE
            strokePaint.strokeWidth = 2.4f
            val arc = RectF(5.0f, 5.8f, 19.0f, 19.8f)
            val prevEffect = backPaint.pathEffect
            backPaint.pathEffect = CornerPathEffect(0.8f)
            frontPaint.pathEffect = CornerPathEffect(0.8f)
            if (forward) {
                canvas.drawArc(arc, -68f, 286f, false, strokePaint)
                path.reset()
                path.moveTo(14.2f, 3.0f)
                path.lineTo(18.0f, 6.4f)
                path.lineTo(13.6f, 8.8f)
                path.close()
                canvas.drawPath(path, if (isLayered) backPaint else frontPaint)
            } else {
                canvas.drawArc(arc, 248f, -286f, false, strokePaint)
                path.reset()
                path.moveTo(9.8f, 3.0f)
                path.lineTo(6.0f, 6.4f)
                path.lineTo(10.4f, 8.8f)
                path.close()
                canvas.drawPath(path, if (isLayered) backPaint else frontPaint)
            }
            backPaint.pathEffect = prevEffect
            frontPaint.pathEffect = prevEffect
            textPaint.color = Color.WHITE
            textPaint.textSize = 7.7f
            val fm = textPaint.fontMetrics
            val textY = 12.8f - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText("10", 12f, textY, textPaint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
