package com.sauravultra.ultramx.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.ColorUtils
import com.sauravultra.ultramx.data.PreferencesManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** The page behind all home tabs and the settings screen, as chosen in Themes > Background. */
object PageBackground {
    const val ORIGINAL = 0
    const val PLAIN = 1
    const val GLOW = 2
    const val PHOTO = 3
    const val BLUR = 4
    val STYLES = listOf("Original", "Plain", "Glow", "Photo", "Blur")

    /** Order of the choices on screen. */
    val ORDER = listOf(ORIGINAL, PLAIN, BLUR, GLOW, PHOTO)

    /** Colour sets after "Accent"; the one after the last is the user's own colour. */
    val COLORS = listOf(
        "Sunset" to intArrayOf(0xFFFF6B57.toInt(), 0xFFFF4D8D.toInt(), 0xFFFFC56B.toInt()),
        "Ocean" to intArrayOf(0xFF2F80FF.toInt(), 0xFF22D3EE.toInt(), 0xFF6EA8FE.toInt()),
        "Aurora" to intArrayOf(0xFF22C58B.toInt(), 0xFF7C5CFF.toInt(), 0xFF3BC9DB.toInt()),
        "Lavender" to intArrayOf(0xFF8B5CF6.toInt(), 0xFFE879F9.toInt(), 0xFF93C5FD.toInt()),
        "Forest" to intArrayOf(0xFF2E9E5B.toInt(), 0xFFA3C94A.toInt(), 0xFF3BB8A0.toInt()),
        "Gold" to intArrayOf(0xFFF59E0B.toInt(), 0xFFFB7185.toInt(), 0xFFFDE68A.toInt()),
        "Grey" to intArrayOf(0xFF64748B.toInt(), 0xFF94A3B8.toInt(), 0xFF475569.toInt())
    )
    val CUSTOM = COLORS.size + 1

    private const val FILE = "page_background.jpg"
    private const val LONGEST_SIDE = 1920
    private var photo: Bitmap? = null
    private var photoTop = Color.GRAY
    private var photoKey = ""

    private fun keyOf(prefs: PreferencesManager) = "${prefs.pageBgPhotoStamp}|${prefs.pageBgBlur}"

    fun colors(index: Int, palette: ThemePalette, prefs: PreferencesManager): IntArray = when (index) {
        0 -> intArrayOf(palette.primary, palette.secondary, 0xFF38BDF8.toInt())
        in 1..COLORS.size -> COLORS[index - 1].second
        else -> {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(prefs.pageBgCustomColor, hsl)
            fun turned(by: Float) = ColorUtils.HSLToColor(floatArrayOf((hsl[0] + by + 360f) % 360f, hsl[1], hsl[2]))
            intArrayOf(prefs.pageBgCustomColor, turned(28f), turned(-28f))
        }
    }

    /** Null for the original background, which each screen paints itself. */
    fun create(palette: ThemePalette, prefs: PreferencesManager): Drawable? = when (prefs.pageBgStyle) {
        PLAIN -> PageDrawable(plainColor(palette, prefs))
        GLOW -> PageDrawable(palette.background, glow = colors(prefs.pageBgColors, palette, prefs), dark = palette.isDark, strength = prefs.pageBgStrength / 50f)
        BLUR -> blurColors(palette, prefs).let { PageDrawable(it[0], wash = it) }
        // Until the photo is loaded this is just the page colour it fades into.
        PHOTO -> PageDrawable(palette.background, photo = photo, fade = prefs.pageBgFade / 100f)
        else -> null
    }

    /** Colour at the top of the page, for the fade under the title row. */
    fun topColor(palette: ThemePalette, prefs: PreferencesManager): Int = when (prefs.pageBgStyle) {
        PLAIN -> plainColor(palette, prefs)
        BLUR -> blurColors(palette, prefs)[0]
        GLOW -> ColorUtils.blendARGB(palette.background, colors(prefs.pageBgColors, palette, prefs)[0], (0.22f * prefs.pageBgStrength / 50f).coerceAtMost(0.5f))
        PHOTO -> if (photo == null) palette.background else ColorUtils.blendARGB(photoTop, palette.background, prefs.pageBgFade / 100f)
        else -> palette.background
    }

    // Colours are mixed into the theme's own page colour, so text stays readable in light and dark mode.
    private fun plainColor(palette: ThemePalette, prefs: PreferencesManager) = ColorUtils.blendARGB(
        palette.background, colors(prefs.pageBgColors, palette, prefs)[0], prefs.pageBgStrength / 100f * if (palette.isDark) 0.42f else 0.5f
    )

    /** The frosted page of the original glass look without its colour glows, optionally tinted. */
    private fun blurColors(palette: ThemePalette, prefs: PreferencesManager): IntArray {
        val tint = colors(prefs.pageBgColors, palette, prefs)
        val amount = prefs.pageBgTint / 100f * if (palette.isDark) 0.36f else 0.45f
        val base = if (palette.isDark) intArrayOf(0xFF08080E.toInt(), 0xFF040407.toInt()) else intArrayOf(0xFFDCE4F2.toInt(), 0xFFE8ECF6.toInt())
        return IntArray(2) { ColorUtils.blendARGB(base[it], tint[it], amount) }
    }

    fun needsPhoto(prefs: PreferencesManager) =
        prefs.pageBgStyle == PHOTO && prefs.pageBgPhotoStamp != 0L && photoKey != keyOf(prefs)

    /** Reads and blurs the saved photo. Returns false when it cannot be read. */
    suspend fun loadPhoto(context: Context, prefs: PreferencesManager): Boolean {
        val key = keyOf(prefs)
        val blur = prefs.pageBgBlur
        val loaded = withContext(Dispatchers.Default) {
            runCatching {
                BitmapFactory.decodeFile(File(context.filesDir, FILE).path)?.let { if (blur > 0) blurred(it, blur) else it }
            }.getOrNull()
        } ?: return false
        photo = loaded
        photoTop = averageTop(loaded)
        photoKey = key
        return true
    }

    /** Keeps an own, screen-sized copy, so the background survives when the original is moved or deleted. */
    suspend fun savePhoto(context: Context, prefs: PreferencesManager, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, size) }
            val options = BitmapFactory.Options()
            while (max(size.outWidth, size.outHeight) / (options.inSampleSize.coerceAtLeast(1) * 2) >= LONGEST_SIDE) {
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            }
            val raw = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options) }!!
            val turn = runCatching {
                resolver.openInputStream(uri)!!.use {
                    when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                }
            }.getOrDefault(0f)
            val scale = (LONGEST_SIDE.toFloat() / max(raw.width, raw.height)).coerceAtMost(1f)
            val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postScale(scale, scale); postRotate(turn) }, true)
            val part = File(context.filesDir, "$FILE.part")
            part.outputStream().use { check(upright.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            check(part.renameTo(File(context.filesDir, FILE)))
            prefs.pageBgPhotoStamp = System.currentTimeMillis()
        }.isSuccess
    }

    private fun averageTop(image: Bitmap): Int {
        val small = Bitmap.createScaledBitmap(image, 24, 48, true)
        val pixels = IntArray(24 * 6)
        small.getPixels(pixels, 0, 24, 0, 0, 24, 6)
        return Color.rgb(
            pixels.sumOf { Color.red(it) } / pixels.size, pixels.sumOf { Color.green(it) } / pixels.size, pixels.sumOf { Color.blue(it) } / pixels.size
        )
    }

    private fun blurred(source: Bitmap, percent: Int): Bitmap {
        val w = if (source.width > source.height) 480 else 320
        val h = (w * source.height / source.width.toFloat()).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val radius = (percent * 0.2f).toInt().coerceAtLeast(1)
        val other = IntArray(w * h)
        repeat(3) {
            blurLines(pixels, other, w, h, radius)
            blurLines(other, pixels, h, w, radius)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Averages along each line and writes the result turned on its side, so two calls blur both ways. */
    private fun blurLines(from: IntArray, to: IntArray, w: Int, h: Int, radius: Int) {
        val n = 2 * radius + 1
        for (y in 0 until h) {
            val row = y * w
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val c = from[row + i.coerceIn(0, w - 1)]
                r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
            }
            for (x in 0 until w) {
                to[x * h + y] = (0xFF shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
                val add = from[row + (x + radius + 1).coerceAtMost(w - 1)]
                val drop = from[row + (x - radius).coerceAtLeast(0)]
                r += (add shr 16 and 255) - (drop shr 16 and 255)
                g += (add shr 8 and 255) - (drop shr 8 and 255)
                b += (add and 255) - (drop and 255)
            }
        }
    }
}

/** One page: a flat colour or an even two-colour wash, optionally with three soft glows or a photo that fades into that colour. */
private class PageDrawable(
    private val base: Int,
    private val glow: IntArray? = null,
    private val dark: Boolean = false,
    private val strength: Float = 1f,
    private val photo: Bitmap? = null,
    private val fade: Float = 0f,
    private val wash: IntArray? = null
) : Drawable() {
    private val glows = List(glow?.size ?: 0) { Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG) }
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val washPaint = Paint(Paint.DITHER_FLAG)
    private val crop = Rect()
    private val target = RectF()

    override fun onBoundsChange(bounds: Rect) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return
        glow?.forEachIndexed { i, color ->
            val alpha = ((if (dark) DARK_ALPHA else LIGHT_ALPHA)[i] * strength).toInt().coerceIn(0, 225)
            glows[i].shader = RadialGradient(
                bounds.left + w * CENTER_X[i], bounds.top + h * CENTER_Y[i], max(w, h) * REACH[i],
                ColorUtils.setAlphaComponent(color, alpha), color and 0x00FFFFFF, Shader.TileMode.CLAMP
            )
        }
        wash?.let {
            washPaint.shader = LinearGradient(
                bounds.left.toFloat(), bounds.top.toFloat(), bounds.right.toFloat(), bounds.bottom.toFloat(), it[0], it[1], Shader.TileMode.CLAMP
            )
        }
        photo?.let {
            val scale = max(w / it.width, h / it.height)
            val cw = (w / scale).toInt().coerceIn(1, it.width)
            val ch = (h / scale).toInt().coerceIn(1, it.height)
            val left = (it.width - cw) / 2
            val top = (it.height - ch) / 2
            crop.set(left, top, left + cw, top + ch)
        }
    }

    override fun draw(canvas: Canvas) {
        target.set(bounds)
        val save = canvas.save()
        canvas.clipRect(target)
        if (photo != null) {
            canvas.drawBitmap(photo, crop, target, picture)
            canvas.drawColor(ColorUtils.setAlphaComponent(base, (fade * 255).toInt().coerceIn(0, 255)))
        } else if (wash != null) {
            canvas.drawRect(target, washPaint)
        } else {
            canvas.drawColor(base)
            glows.forEach { canvas.drawRect(target, it) }
        }
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    private companion object {
        val CENTER_X = floatArrayOf(0.15f, 0.86f, 0.28f)
        val CENTER_Y = floatArrayOf(0.18f, 0.62f, 0.88f)
        val REACH = floatArrayOf(0.66f, 0.61f, 0.54f)
        val LIGHT_ALPHA = intArrayOf(82, 70, 54)
        val DARK_ALPHA = intArrayOf(108, 92, 68)
    }
}
