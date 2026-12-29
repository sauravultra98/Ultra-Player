package com.sauravultra.ultramx.theme

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pixel optics for the "Clear Lens" glass style. Has no Android dependencies, so it runs the same on
 * every GPU and can be exercised off-device.
 *
 * The lens map for a given size is computed once. After that each frame is a table lookup, and pixels in
 * the flat middle of the glass are copied without any lens work.
 */
class ClearLensOptics(
    val width: Int,
    val height: Int,
    radius: Float,
    bevel: Float,
    refraction: Float,
    dispersion: Float,
    magnify: Float,
    rim: Float,
    rimWidth: Float
) {
    private val mapR = IntArray(width * height)
    private val mapG = IntArray(width * height)
    private val mapB = IntArray(width * height)
    private val light = IntArray(width * height)

    init {
        val halfW = width * 0.5f
        val halfH = height * 0.5f
        val r = min(radius, min(halfW, halfH))
        val bevelPx = min(bevel, min(halfW, halfH)).coerceAtLeast(1f)

        fun sdf(px: Float, py: Float): Float {
            val qx = abs(px) - halfW + r
            val qy = abs(py) - halfH + r
            return min(max(qx, qy), 0f) + hypot(max(qx, 0f), max(qy, 0f)) - r
        }

        fun index(sx: Float, sy: Float): Int {
            val ix = (sx + halfW).toInt().coerceIn(0, width - 1)
            val iy = (sy + halfH).toInt().coerceIn(0, height - 1)
            return iy * width + ix
        }

        for (y in 0 until height) {
            val py = y + 0.5f - halfH
            for (x in 0 until width) {
                val px = x + 0.5f - halfW
                val i = y * width + x
                val d = sdf(px, py)
                val t = (1f + d / bevelPx).coerceIn(0f, 1f)
                val mx = px / magnify
                val my = py / magnify
                if (t <= 0f) {
                    val m = index(mx, my)
                    mapR[i] = m
                    mapG[i] = m
                    mapB[i] = m
                    continue
                }
                var nx = sdf(px + 1f, py) - sdf(px - 1f, py)
                var ny = sdf(px, py + 1f) - sdf(px, py - 1f)
                val len = hypot(nx, ny)
                if (len > 1e-4f) {
                    nx /= len
                    ny /= len
                } else {
                    nx = 0f
                    ny = 0f
                }
                // Slope of a circular bevel: nothing at the inner edge, steep at the outer edge.
                val bend = refraction * (1f - sqrt(1f - 0.98f * t * t))
                val bendR = bend * (1f - dispersion)
                val bendB = bend * (1f + dispersion)
                mapR[i] = index(mx - nx * bendR, my - ny * bendR)
                mapG[i] = index(mx - nx * bend, my - ny * bend)
                mapB[i] = index(mx - nx * bendB, my - ny * bendB)

                val facing = nx * LIGHT_X + ny * LIGHT_Y
                val spec = max(0f, facing) + 0.55f * max(0f, -facing).pow(1.3f)
                val line = (d + rimWidth) / rimWidth
                val edge = exp(-line * line)
                light[i] = (255f * rim * (edge * (0.16f + 0.95f * spec) + 0.20f * t * t * t * spec))
                    .toInt().coerceIn(0, 255)
            }
        }
    }

    /**
     * Renders [src] through the lens into [dst].
     *
     * [tint] and [tintAmount] shade the glass. With [protectLightText] the shade gets stronger when the
     * scene behind is bright, which keeps white icons readable; without it, stronger when the scene is
     * dark, which keeps dark icons readable.
     */
    fun render(src: IntArray, dst: IntArray, tint: Int, tintAmount: Float, protectLightText: Boolean) {
        val len = width * height
        var lumaSum = 0L
        var samples = 0
        var s = 0
        while (s < len) {
            val c = src[s]
            lumaSum += (54 * (c shr 16 and 255) + 183 * (c shr 8 and 255) + 19 * (c and 255)) shr 8
            samples++
            s += 7
        }
        val luma = if (samples > 0) lumaSum.toFloat() / samples / 255f else 0f
        val excess = if (protectLightText) luma - 0.30f else 0.70f - luma
        val amount = (tintAmount + max(0f, excess) * 0.75f).coerceIn(0f, 0.62f)
        val a = (amount * 256f).toInt()
        val keep = 256 - a
        val tr = (tint shr 16 and 255) * a
        val tg = (tint shr 8 and 255) * a
        val tb = (tint and 255) * a
        for (i in 0 until len) {
            var r = ((src[mapR[i]] shr 16 and 255) * keep + tr) shr 8
            var g = ((src[mapG[i]] shr 8 and 255) * keep + tg) shr 8
            var b = ((src[mapB[i]] and 255) * keep + tb) shr 8
            val l = light[i]
            if (l != 0) {
                r += (255 - r) * l shr 8
                g += (255 - g) * l shr 8
                b += (255 - b) * l shr 8
            }
            dst[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    companion object {
        private const val LIGHT_X = -0.55f
        private const val LIGHT_Y = -0.83f
    }
}
