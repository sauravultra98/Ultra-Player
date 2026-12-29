package com.sauravultra.ultramx.theme

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Draws the scene behind a glass surface through a lens, entirely on the GPU.
 *
 * The scene is recorded into a [RenderNode] that points at the views' existing display lists, so nothing is
 * rasterised or copied on the CPU. The bent edge comes from drawing that layer in nested rounded bands, each
 * scaled a little less than the one outside it. It uses standard layers only, no custom runtime shader.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class ClearLensRenderer(
    private val cornerRadiusPx: Float,
    private val density: Float,
    private val strength: Float,
    private val magnify: Float,
    softenPx: Float
) {
    private val node = RenderNode("clearLens").apply {
        setUseCompositingLayer(true, null)
        clipToBounds = true
        if (softenPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(softenPx, softenPx, Shader.TileMode.CLAMP))
        }
    }
    private var width = 0
    private var height = 0
    private var insets = FloatArray(0)
    private var scaleX = FloatArray(0)
    private var scaleY = FloatArray(0)
    private var paths = emptyArray<Path>()

    private fun layout(w: Int, h: Int) {
        if (w == width && h == height) return
        width = w
        height = h
        node.setPosition(0, 0, w, h)
        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val bevel = min(11.5f * density, min(halfW, halfH) * 0.55f)
        val bend = min(bevel * 1.5f * strength, min(halfW, halfH) * 0.62f)
        val bands = ceil(bevel / density).toInt().coerceIn(3, 12)
        insets = FloatArray(bands + 1)
        scaleX = FloatArray(bands + 1)
        scaleY = FloatArray(bands + 1)
        paths = Array(bands + 1) { Path() }
        val radius = min(cornerRadiusPx, min(halfW, halfH))
        for (i in 0..bands) {
            val inset = bevel * i / bands
            // Same circular-bevel slope as the player shader, sampled at the middle of the band.
            val t = if (i == bands) 0f else 1f - (i + 0.5f) / bands
            val shift = bend * (1f - sqrt(1f - 0.98f * t * t))
            insets[i] = inset
            scaleX[i] = magnify * halfW / (halfW - shift)
            scaleY[i] = magnify * halfH / (halfH - shift)
            val r = (radius - inset).coerceAtLeast(0f)
            paths[i].addRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, Path.Direction.CW)
        }
    }

    /** Draws at the canvas origin. [dx], [dy] locate this surface inside [source]. */
    fun draw(canvas: Canvas, source: View, dx: Float, dy: Float, w: Int, h: Int, baseColor: Int) {
        layout(w, h)
        val rec = node.beginRecording(w, h)
        try {
            rec.drawColor(baseColor)
            rec.translate(-dx, -dy)
            // The lists are transparent; the page colour they sit on belongs to their parent.
            (source.parent as? View)?.background?.let { page ->
                val save = rec.save()
                rec.translate(-source.left.toFloat(), -source.top.toFloat())
                page.draw(rec)
                rec.restoreToCount(save)
            }
            // A view's own scroll offset is normally applied by its parent.
            rec.translate(-source.scrollX.toFloat(), -source.scrollY.toFloat())
            source.draw(rec)
        } finally {
            node.endRecording()
        }
        for (i in insets.indices) {
            val save = canvas.save()
            canvas.clipPath(paths[i])
            canvas.scale(scaleX[i], scaleY[i], w * 0.5f, h * 0.5f)
            canvas.drawRenderNode(node)
            canvas.restoreToCount(save)
        }
    }
}
