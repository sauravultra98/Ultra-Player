package com.sauravultra.ultramx.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A video thumbnail with the colours the Clear Lens cards take from it. */
class ClearLensArt private constructor(
    val image: Bitmap,
    /** Dark, slightly saturated colour of the lower half. White text stays readable on it. */
    val tint: Int,
    /** Tiny, heavily blurred copy. Stretched over a card it looks like frosted glass at almost no cost. */
    val soft: Bitmap
) {
    companion object {
        private const val W = 32
        private const val H = 18
        private val cache = LruCache<Long, ClearLensArt>(80)

        suspend fun load(context: Context, video: VideoItem): ClearLensArt? {
            val image = MediaScanner.loadThumbnail(context, video) ?: return null
            cache.get(video.id)?.takeIf { it.image === image }?.let { return it }
            return withContext(Dispatchers.Default) { runCatching { from(image) }.getOrNull() }
                ?.also { cache.put(video.id, it) }
        }

        fun from(image: Bitmap): ClearLensArt {
            var small = Bitmap.createScaledBitmap(image, W, H, true)
            if (small.config != Bitmap.Config.ARGB_8888) small = small.copy(Bitmap.Config.ARGB_8888, false)
            val pixels = IntArray(W * H)
            small.getPixels(pixels, 0, W, 0, 0, W, H)
            val tint = tintOf(pixels)
            repeat(3) { blur(pixels, 3) }
            val hsv = FloatArray(3)
            for (i in pixels.indices) {
                Color.colorToHSV(pixels[i], hsv)
                hsv[1] = (hsv[1] * 1.45f).coerceAtMost(0.85f)
                hsv[2] = hsv[2] * 0.58f
                pixels[i] = Color.HSVToColor(hsv)
            }
            val base = Bitmap.createBitmap(pixels, W, H, Bitmap.Config.ARGB_8888)
            return ClearLensArt(image, tint, Bitmap.createScaledBitmap(base, W * 4, H * 4, true))
        }

        private fun tintOf(pixels: IntArray): Int {
            var r = 0
            var g = 0
            var b = 0
            val start = W * (H / 2)
            for (i in start until pixels.size) {
                r += Color.red(pixels[i])
                g += Color.green(pixels[i])
                b += Color.blue(pixels[i])
            }
            val n = pixels.size - start
            val hsv = FloatArray(3)
            Color.RGBToHSV(r / n, g / n, b / n, hsv)
            hsv[1] = (hsv[1] * 1.35f).coerceAtMost(0.62f)
            hsv[2] = (hsv[2] * 0.72f).coerceIn(0.17f, 0.38f)
            return Color.HSVToColor(hsv)
        }

        private fun blur(p: IntArray, radius: Int) {
            val src = p.copyOf()
            for (y in 0 until H) for (x in 0 until W) {
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (dy in -radius..radius) for (dx in -radius..radius) {
                    val c = src[(y + dy).coerceIn(0, H - 1) * W + (x + dx).coerceIn(0, W - 1)]
                    r += Color.red(c)
                    g += Color.green(c)
                    b += Color.blue(c)
                    n++
                }
                p[y * W + x] = Color.rgb(r / n, g / n, b / n)
            }
        }
    }
}
