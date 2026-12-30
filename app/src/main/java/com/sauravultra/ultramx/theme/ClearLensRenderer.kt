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

/** Records the page behind a surface that sits at [dx], [dy] inside [source]. */
private fun recordBackdrop(rec: Canvas, source: View, dx: Float, dy: Float, baseColor: Int) {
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
}

/**
 * Draws the scene behind a glass surface through a lens, entirely on the GPU.
 *
 * The scene is recorded into a [RenderNode] that points at the views' existing display lists, so nothing is
 * rasterised or copied on the CPU. The bent edge comes from drawing that layer in nested rounded bands, each
 * scaled a little less than the one outside it. It uses standard layers only, no custom runtime shader.
 *
 * A [still] surface, such as a glass plate on a card, is drawn once and kept, so it gets full detail. Moving surfaces
 * are redrawn on every scrolled frame; they use fewer bands and a half-size layer, which the blur hides.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class ClearLensRenderer(
    private val cornerRadiusPx: Float,
    private val density: Float,
    private val strength: Float,
    private val magnify: Float,
    softenPx: Float,
    private val still: Boolean
) {
    private val layerScale = if (still) 1f else 0.5f
    private val node = RenderNode("clearLens").apply {
        setUseCompositingLayer(true, null)
        clipToBounds = true
        if (softenPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(softenPx * layerScale, softenPx * layerScale, Shader.TileMode.CLAMP))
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
        node.setPosition(0, 0, ceil(w * layerScale).toInt(), ceil(h * layerScale).toInt())
        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val bevel = min(11.5f * density, min(halfW, halfH) * 0.55f)
        val bend = min(bevel * 1.5f * strength, min(halfW, halfH) * 0.62f)
        val bands = ceil(bevel / (density * if (still) 1f else 1.8f)).toInt().coerceIn(3, 12)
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
        val rec = node.beginRecording()
        try {
            rec.scale(layerScale, layerScale)
            recordBackdrop(rec, source, dx, dy, baseColor)
        } finally {
            node.endRecording()
        }
        drawBands(canvas, w, h, 0f, 0f, node, layerScale)
    }

    /** Draws using the scene that [other] recorded for this frame. This surface sits at [x], [y] inside that one. */
    fun drawFrom(other: ClearLensRenderer, canvas: Canvas, x: Float, y: Float, w: Int, h: Int) {
        layout(w, h)
        drawBands(canvas, w, h, x, y, other.node, other.layerScale)
    }

    private fun drawBands(canvas: Canvas, w: Int, h: Int, x: Float, y: Float, scene: RenderNode, sceneScale: Float) {
        for (i in insets.indices) {
            val save = canvas.save()
            canvas.clipPath(paths[i])
            canvas.scale(scaleX[i], scaleY[i], w * 0.5f, h * 0.5f)
            canvas.translate(-x, -y)
            canvas.scale(1f / sceneScale, 1f / sceneScale)
            canvas.drawRenderNode(scene)
            canvas.restoreToCount(save)
        }
    }
}

/** Glass for a whole row of chips. All chips share one softened layer, so the cost barely grows with their number. */
@RequiresApi(Build.VERSION_CODES.Q)
internal class ChipGlassRenderer(private val density: Float) {
    private val node = RenderNode("clearLensChips").apply {
        setUseCompositingLayer(true, null)
        clipToBounds = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(3f * density * SCALE, 3f * density * SCALE, Shader.TileMode.CLAMP))
        }
    }
    private val path = Path()

    fun record(source: View, dx: Float, dy: Float, w: Int, h: Int, baseColor: Int) {
        node.setPosition(0, 0, ceil(w * SCALE).toInt(), ceil(h * SCALE).toInt())
        val rec = node.beginRecording()
        try {
            rec.scale(SCALE, SCALE)
            recordBackdrop(rec, source, dx, dy, baseColor)
        } finally {
            node.endRecording()
        }
    }

    /** Nested bands that squeeze the picture towards the rim, like the larger lenses do. */
    fun draw(canvas: Canvas, chip: RectF) {
        val halfW = chip.width() / 2f
        val halfH = chip.height() / 2f
        for (band in 0 until BANDS) {
            val inset = band * 2f * density
            val shift = (BANDS - 1 - band) * 2.6f * density
            val r = halfH - inset
            path.rewind()
            path.addRoundRect(chip.left + inset, chip.top + inset, chip.right - inset, chip.bottom - inset, r, r, Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(path)
            canvas.scale(halfW / (halfW - shift), halfH / (halfH - shift), chip.centerX(), chip.centerY())
            canvas.scale(1f / SCALE, 1f / SCALE)
            canvas.drawRenderNode(node)
            canvas.restoreToCount(save)
        }
    }

    private companion object {
        const val BANDS = 4
        const val SCALE = 0.5f
    }
}
