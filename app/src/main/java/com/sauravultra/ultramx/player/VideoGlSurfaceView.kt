package com.sauravultra.ultramx.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Surface
import android.view.SurfaceHolder
import com.sauravultra.ultramx.data.AspectMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class VideoGlSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val renderer: VideoRenderer

    var onSurfaceReady: ((Surface) -> Unit)? = null
    var onSurfaceDestroyedCallback: (() -> Unit)? = null

    @Volatile
    private var surfaceNotified = false

    init {
        setEGLContextClientVersion(2)
        // The picture is flat, so the depth buffer that comes by default would only cost memory traffic.
        setEGLConfigChooser(8, 8, 8, 0, 0, 0)
        preserveEGLContextOnPause = false
        renderer = VideoRenderer()
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceNotified = false
        onSurfaceDestroyedCallback?.invoke()
        super.surfaceDestroyed(holder)
    }

    fun setFilterConfig(config: VideoFilterConfig) {
        renderer.filterConfig = config
        requestRender()
    }

    fun setBypassFilter(bypass: Boolean) {
        renderer.bypassFilter = bypass
        requestRender()
    }

    fun setFrameBlendEnabled(enabled: Boolean) {
        renderer.frameBlendEnabled = enabled
        renderer.solidFrames = 3
        requestRender()
    }

    fun setVideoSize(width: Int, height: Int, pixelAspectRatio: Float = 1f) {
        renderer.setVideoSize(width, height, pixelAspectRatio)
        requestRender()
    }

    fun setAspectMode(mode: AspectMode) {
        renderer.aspectMode = mode
        requestRender()
    }

    fun setZoomAndPan(zoom: Float, panX: Float, panY: Float) {
        renderer.zoomScale = zoom.coerceIn(0.5f, 4.0f)
        renderer.panX = panX.coerceIn(-1.5f, 1.5f)
        renderer.panY = panY.coerceIn(-1.5f, 1.5f)
        requestRender()
    }

    fun setPopupBlur(blur: Float) {
        renderer.backdropBlur = blur.coerceIn(0f, 1.5f)
        requestRender()
    }

    /** Switches the glass regions to the Clear Lens look. [frost] softens the scene behind text-heavy sheets. */
    fun setClearLens(enabled: Boolean, density: Float, frost: Float) {
        renderer.lensDensity = density.coerceAtLeast(1f)
        renderer.lensFrost = frost.coerceIn(0f, 1f)
        renderer.clearLens = enabled
        requestRender()
    }

    fun setHudBlurRegions(
        regions: FloatArray,
        radii: FloatArray,
        count: Int,
        strength: Float,
        glassIntensity: Float = 0.75f,
        glassBorder: Float = 0.60f
    ) {
        if (!renderer.setHudRegions(regions, radii, count.coerceIn(0, 24), strength.coerceIn(0f, 3.3f), glassIntensity.coerceIn(0f, 3.0f), glassBorder.coerceIn(0f, 1f))) return
        requestRender()
    }

    fun captureFrame(callback: (Bitmap?) -> Unit) {
        renderer.pendingScreenshotCallback = callback
        renderer.captureRequested.set(true)
        requestRender()
    }

    fun releaseOutputSurface() {
        queueEvent { renderer.releaseSurfaceObjects() }
    }

    private inner class VideoRenderer : Renderer, SurfaceTexture.OnFrameAvailableListener {

        @Volatile
        var filterConfig = VideoFilterConfig()

        @Volatile
        var bypassFilter = false

        @Volatile
        var aspectMode = AspectMode.FIT

        @Volatile
        var zoomScale = 1.0f

        @Volatile
        var panX = 0.0f

        @Volatile
        var panY = 0.0f

        val captureRequested = AtomicBoolean(false)

        @Volatile
        var pendingScreenshotCallback: ((Bitmap?) -> Unit)? = null

        private var videoWidth = 16
        private var videoHeight = 9
        private var pixelRatio = 1f
        private var viewWidth = 1
        private var viewHeight = 1

        private var programId = 0
        private var oesTextureId = 0
        private var surfaceTexture: SurfaceTexture? = null
        private var outputSurface: Surface? = null

        private val stMatrix = FloatArray(16)
        private val mvpMatrix = FloatArray(16)

        private var aPositionLoc = 0
        private var aTexCoordLoc = 0
        private var uMVPMatrixLoc = 0
        private var uSTMatrixLoc = 0
        private var uTextureLoc = 0
        private var uBlurTextureLoc = 0
        private var uHasBlurTexLoc = 0
        private var uBrightnessLoc = 0
        private var uContrastLoc = 0
        private var uSaturationLoc = 0
        private var uVibranceLoc = 0
        private var uWarmthLoc = 0
        private var uTintLoc = 0
        private var uGammaLoc = 0
        private var uSharpnessLoc = 0
        private var uVignetteLoc = 0
        private var uTexelSizeLoc = 0
        private var uBypassLoc = 0
        private var uFrameAlphaLoc = 0
        private var uBackdropBlurLoc = 0
        private var uViewSizeLoc = 0
        private var uHudBlurStrengthLoc = 0
        private var uHudGlassIntensityLoc = 0
        private var uHudGlassBorderLoc = 0
        private var uHudRegionCountLoc = 0
        private var uHudRegionsLoc = 0
        private var uHudRadiiLoc = 0
        private var uStFragLoc = -1
        private var uPxToQuadLoc = -1
        private var uLensLoc = -1
        @Volatile var clearLens: Boolean = false
        @Volatile var lensDensity: Float = 3f
        @Volatile var lensFrost: Float = 0f
        private var programIsClearLens = false
        private var clearLensUnavailable = false
        // Downsampled 2-pass separable Gaussian blur FBOs (eliminates stipple/grain on popups & bars)
        private var oesCopyProgramId = 0
        private var copyAPosLoc = 0
        private var copyATexLoc = 0
        private var copyUMvpLoc = 0
        private var copyUStLoc = 0
        private var copyUTexLoc = 0

        private var blurProgramId = 0
        private var blurAPosLoc = 0
        private var blurATexLoc = 0
        private var blurUTexLoc = 0
        private var blurUDirLoc = 0

        private var blurFboA = 0
        private var blurTexA = 0
        private var blurFboB = 0
        private var blurTexB = 0
        private var blurW = 0
        private var blurH = 0
        @Volatile var backdropBlur: Float = 0f
        @Volatile var frameBlendEnabled: Boolean = false
        /** Frames drawn without blending first, so old or empty buffers never show through. */
        @Volatile var solidFrames: Int = 3
        val hudLock = Any()
        var hudRegionCount: Int = 0
        var hudBlurStrength: Float = 0f
        var hudGlassIntensity: Float = 0.75f
        var hudGlassBorder: Float = 0.60f
        val hudRegions = FloatArray(24 * 4)
        val hudRadii = FloatArray(24)
        private val uploadRegions = FloatArray(24 * 4)
        private val uploadRadii = FloatArray(24)
        /** End index of each group of glass pieces that share a horizontal strip of the screen. */
        private val hudRowEnds = IntArray(24)
        private var hudRowCount = 0
        private val rowEnds = IntArray(24)

        /** Stores the glass pieces from top to bottom. Returns false when nothing changed. */
        fun setHudRegions(regions: FloatArray, radii: FloatArray, count: Int, strength: Float, intensity: Float, border: Float): Boolean {
            synchronized(hudLock) {
                val order = (0 until count).sortedBy { regions[it * 4 + 1] }
                val same = count == hudRegionCount && strength == hudBlurStrength && intensity == hudGlassIntensity && border == hudGlassBorder &&
                    order.withIndex().all { (to, from) -> hudRadii[to] == radii[from] && (0..3).all { hudRegions[to * 4 + it] == regions[from * 4 + it] } }
                if (same) return false
                hudRegionCount = count
                hudBlurStrength = strength
                hudGlassIntensity = intensity
                hudGlassBorder = border
                hudRowCount = 0
                var bottom = 0f
                order.forEachIndexed { to, from ->
                    for (k in 0..3) hudRegions[to * 4 + k] = regions[from * 4 + k]
                    hudRadii[to] = radii[from]
                    if (to == 0 || regions[from * 4 + 1] > bottom + 2 * GLASS_EDGE_PX) hudRowCount++
                    bottom = if (to == 0) regions[from * 4 + 3] else maxOf(bottom, regions[from * 4 + 3])
                    hudRowEnds[hudRowCount - 1] = to + 1
                }
                return true
            }
        }

        /** Draws the picture again with glass, limited to the strips of the screen that have any. */
        private fun drawGlassRows(rows: Int) {
            GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
            var start = 0
            for (row in 0 until rows) {
                val end = rowEnds[row]
                var left = Float.MAX_VALUE
                var top = Float.MAX_VALUE
                var right = 0f
                var bottom = 0f
                for (i in start until end) {
                    left = minOf(left, uploadRegions[i * 4])
                    top = minOf(top, uploadRegions[i * 4 + 1])
                    right = maxOf(right, uploadRegions[i * 4 + 2])
                    bottom = maxOf(bottom, uploadRegions[i * 4 + 3])
                }
                val x0 = (left - GLASS_EDGE_PX).toInt().coerceIn(0, viewWidth)
                val x1 = (right + GLASS_EDGE_PX).toInt().coerceIn(x0, viewWidth)
                val y0 = (viewHeight - bottom - GLASS_EDGE_PX).toInt().coerceIn(0, viewHeight)
                val y1 = (viewHeight - top + GLASS_EDGE_PX).toInt().coerceIn(y0, viewHeight)
                GLES20.glScissor(x0, y0, x1 - x0, y1 - y0)
                GLES20.glUniform1i(uHudRegionCountLoc, end - start)
                GLES20.glUniform4fv(uHudRegionsLoc, end - start, uploadRegions, start * 4)
                GLES20.glUniform1fv(uHudRadiiLoc, end - start, uploadRadii, start)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                start = end
            }
            GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
        }

        private val vertexBuffer: FloatBuffer = ByteBuffer
            .allocateDirect(QUAD_VERTICES.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(QUAD_VERTICES)
                position(0)
            }

        fun setVideoSize(width: Int, height: Int, ratio: Float) {
            if (width > 0 && height > 0) {
                videoWidth = width
                videoHeight = height
                pixelRatio = if (ratio > 0f) ratio else 1f
            }
        }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            Matrix.setIdentityM(stMatrix, 0)
            Matrix.setIdentityM(mvpMatrix, 0)

            clearLensUnavailable = false
            loadMainProgram(clearLens)

            oesCopyProgramId = createProgram(VERTEX_SHADER, OES_COPY_FRAGMENT_SHADER)
            copyAPosLoc = GLES20.glGetAttribLocation(oesCopyProgramId, "aPosition")
            copyATexLoc = GLES20.glGetAttribLocation(oesCopyProgramId, "aTexCoord")
            copyUMvpLoc = GLES20.glGetUniformLocation(oesCopyProgramId, "uMVPMatrix")
            copyUStLoc = GLES20.glGetUniformLocation(oesCopyProgramId, "uSTMatrix")
            copyUTexLoc = GLES20.glGetUniformLocation(oesCopyProgramId, "sTexture")

            blurProgramId = createProgram(BLUR_VERTEX_SHADER, BLUR_FRAGMENT_SHADER)
            blurAPosLoc = GLES20.glGetAttribLocation(blurProgramId, "aPosition")
            blurATexLoc = GLES20.glGetAttribLocation(blurProgramId, "aTexCoord")
            blurUTexLoc = GLES20.glGetUniformLocation(blurProgramId, "sTexture")
            blurUDirLoc = GLES20.glGetUniformLocation(blurProgramId, "uDir")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            oesTextureId = textures[0]

            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )

            releaseSurfaceObjects()
            val st = SurfaceTexture(oesTextureId).apply {
                setOnFrameAvailableListener(this@VideoRenderer)
            }
            val surf = Surface(st)
            surfaceTexture = st
            outputSurface = surf
            surfaceNotified = true

            mainHandler.post {
                onSurfaceReady?.invoke(surf)
            }
        }

        /** Builds the video program. The Clear Lens variant only adds code behind an #ifdef. */
        private fun loadMainProgram(lens: Boolean) {
            var program = 0
            if (lens) {
                program = createProgram(VERTEX_SHADER, "#define CLEAR_LENS 1\n" + FRAGMENT_SHADER.trimIndent())
                val linked = IntArray(1)
                GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
                if (linked[0] == 0) {
                    GLES20.glDeleteProgram(program)
                    program = 0
                    clearLensUnavailable = true
                }
            }
            programIsClearLens = program != 0
            programId = if (program != 0) program else createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            aPositionLoc = GLES20.glGetAttribLocation(programId, "aPosition")
            aTexCoordLoc = GLES20.glGetAttribLocation(programId, "aTexCoord")
            uMVPMatrixLoc = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
            uSTMatrixLoc = GLES20.glGetUniformLocation(programId, "uSTMatrix")
            uTextureLoc = GLES20.glGetUniformLocation(programId, "sTexture")
            uBlurTextureLoc = GLES20.glGetUniformLocation(programId, "sBlurTexture")
            uHasBlurTexLoc = GLES20.glGetUniformLocation(programId, "uHasBlurTex")
            uBrightnessLoc = GLES20.glGetUniformLocation(programId, "uBrightness")
            uContrastLoc = GLES20.glGetUniformLocation(programId, "uContrast")
            uSaturationLoc = GLES20.glGetUniformLocation(programId, "uSaturation")
            uVibranceLoc = GLES20.glGetUniformLocation(programId, "uVibrance")
            uWarmthLoc = GLES20.glGetUniformLocation(programId, "uWarmth")
            uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
            uGammaLoc = GLES20.glGetUniformLocation(programId, "uGamma")
            uSharpnessLoc = GLES20.glGetUniformLocation(programId, "uSharpness")
            uVignetteLoc = GLES20.glGetUniformLocation(programId, "uVignette")
            uTexelSizeLoc = GLES20.glGetUniformLocation(programId, "uTexelSize")
            uBypassLoc = GLES20.glGetUniformLocation(programId, "uBypass")
            uFrameAlphaLoc = GLES20.glGetUniformLocation(programId, "uFrameAlpha")
            uBackdropBlurLoc = GLES20.glGetUniformLocation(programId, "uBackdropBlur")
            uViewSizeLoc = GLES20.glGetUniformLocation(programId, "uViewSize")
            uHudBlurStrengthLoc = GLES20.glGetUniformLocation(programId, "uHudBlurStrength")
            uHudGlassIntensityLoc = GLES20.glGetUniformLocation(programId, "uHudGlassIntensity")
            uHudGlassBorderLoc = GLES20.glGetUniformLocation(programId, "uHudGlassBorder")
            uHudRegionCountLoc = GLES20.glGetUniformLocation(programId, "uHudRegionCount")
            uHudRegionsLoc = GLES20.glGetUniformLocation(programId, "uHudRegions")
            uHudRadiiLoc = GLES20.glGetUniformLocation(programId, "uHudRadii")
            uStFragLoc = GLES20.glGetUniformLocation(programId, "uStFrag")
            uPxToQuadLoc = GLES20.glGetUniformLocation(programId, "uPxToQuad")
            uLensLoc = GLES20.glGetUniformLocation(programId, "uLens")
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            viewWidth = width.coerceAtLeast(1)
            viewHeight = height.coerceAtLeast(1)
            solidFrames = 3
            GLES20.glViewport(0, 0, viewWidth, viewHeight)
            if (!surfaceNotified) {
                val surf = outputSurface
                if (surf != null && surf.isValid) {
                    surfaceNotified = true
                    mainHandler.post {
                        onSurfaceReady?.invoke(surf)
                    }
                }
            }
        }

        override fun onDrawFrame(gl: GL10?) {
            try {
                surfaceTexture?.updateTexImage()
                surfaceTexture?.getTransformMatrix(stMatrix)
            } catch (_: Exception) {
            }

            computeMvpMatrix()

            val wantLens = clearLens && !clearLensUnavailable
            if (wantLens != programIsClearLens) {
                GLES20.glDeleteProgram(programId)
                loadMainProgram(wantLens)
            }

            val countSnap: Int
            val strengthSnap: Float
            val glassSnap: Float
            val borderSnap: Float
            val rowSnap: Int
            synchronized(hudLock) {
                countSnap = hudRegionCount
                rowSnap = hudRowCount
                strengthSnap = hudBlurStrength
                glassSnap = hudGlassIntensity
                borderSnap = hudGlassBorder
                if (countSnap > 0) {
                    System.arraycopy(hudRegions, 0, uploadRegions, 0, countSnap * 4)
                    System.arraycopy(hudRadii, 0, uploadRadii, 0, countSnap)
                    System.arraycopy(hudRowEnds, 0, rowEnds, 0, hudRowCount)
                }
            }

            val needBlurFbo = backdropBlur > 0.01f || (countSnap > 0 && strengthSnap > 0.01f)
            val blurReady = if (needBlurFbo) {
                val eff = if (backdropBlur > 0.01f) backdropBlur else strengthSnap
                renderBlurPasses(eff)
            } else {
                false
            }

            val blend = frameBlendEnabled && solidFrames <= 0
            if (solidFrames > 0) solidFrames--
            if (blend) {
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            } else {
                GLES20.glDisable(GLES20.GL_BLEND)
                GLES20.glClearColor(0f, 0f, 0f, 1f)
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            }

            // Most of the time there is no filter and nothing blurred: then a plain copy is enough, and the big
            // program only runs for the strips that have glass.
            val plain = !blend && backdropBlur <= 0.01f && (bypassFilter || filterConfig.isDefault())
            if (plain) drawPlainPicture()
            if (!plain || countSnap > 0) drawWithMainProgram(plain, blend, blurReady, countSnap, rowSnap, strengthSnap, glassSnap, borderSnap)

            if (captureRequested.compareAndSet(true, false)) {
                val bmp = readCurrentFrameBitmap()
                val cb = pendingScreenshotCallback
                pendingScreenshotCallback = null
                mainHandler.post { cb?.invoke(bmp) }
            }
        }

        private fun drawPlainPicture() {
            GLES20.glUseProgram(oesCopyProgramId)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniform1i(copyUTexLoc, 0)
            GLES20.glUniformMatrix4fv(copyUMvpLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(copyUStLoc, 1, false, stMatrix, 0)
            vertexBuffer.position(0)
            GLES20.glVertexAttribPointer(copyAPosLoc, 3, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(copyAPosLoc)
            vertexBuffer.position(3)
            GLES20.glVertexAttribPointer(copyATexLoc, 2, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(copyATexLoc)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        /** Draws filters, blur and glass. With [glassOnly] the picture itself is already on screen. */
        private fun drawWithMainProgram(
            glassOnly: Boolean, blend: Boolean, blurReady: Boolean,
            countSnap: Int, rowSnap: Int, strengthSnap: Float, glassSnap: Float, borderSnap: Float
        ) {
            GLES20.glUseProgram(programId)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniform1i(uTextureLoc, 0)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, if (blurReady) blurTexB else 0)
            GLES20.glUniform1i(uBlurTextureLoc, 1)
            GLES20.glUniform1i(uHasBlurTexLoc, if (blurReady) 1 else 0)

            GLES20.glUniformMatrix4fv(uMVPMatrixLoc, 1, false, mvpMatrix, 0)
            GLES20.glUniformMatrix4fv(uSTMatrixLoc, 1, false, stMatrix, 0)

            val cfg = filterConfig
            GLES20.glUniform1f(uBrightnessLoc, cfg.brightness)
            GLES20.glUniform1f(uContrastLoc, cfg.contrast)
            GLES20.glUniform1f(uSaturationLoc, cfg.saturation)
            GLES20.glUniform1f(uVibranceLoc, cfg.vibrance)
            GLES20.glUniform1f(uWarmthLoc, cfg.warmth)
            GLES20.glUniform1f(uTintLoc, cfg.tint)
            GLES20.glUniform1f(uGammaLoc, cfg.gamma)
            GLES20.glUniform1f(uSharpnessLoc, cfg.sharpness)
            GLES20.glUniform1f(uVignetteLoc, cfg.vignette)
            GLES20.glUniform2f(
                uTexelSizeLoc,
                1f / videoWidth.coerceAtLeast(1),
                1f / videoHeight.coerceAtLeast(1)
            )
            GLES20.glUniform1i(uBypassLoc, if (bypassFilter) 1 else 0)
            GLES20.glUniform1f(uFrameAlphaLoc, if (blend) 0.55f else 1.0f)
            GLES20.glUniform1f(uBackdropBlurLoc, backdropBlur)
            GLES20.glUniform2f(uViewSizeLoc, viewWidth.toFloat(), viewHeight.toFloat())
            GLES20.glUniform1f(uHudBlurStrengthLoc, strengthSnap)
            GLES20.glUniform1f(uHudGlassIntensityLoc, glassSnap)
            GLES20.glUniform1f(uHudGlassBorderLoc, borderSnap)
            // Frame blending and a full-screen blur need everything in one pass.
            val glassAfter = countSnap > 0 && !blend && backdropBlur <= 0.01f
            GLES20.glUniform1i(uHudRegionCountLoc, if (glassAfter) 0 else countSnap)
            if (countSnap > 0 && !glassAfter) {
                GLES20.glUniform4fv(uHudRegionsLoc, countSnap, uploadRegions, 0)
                GLES20.glUniform1fv(uHudRadiiLoc, countSnap, uploadRadii, 0)
            }

            if (programIsClearLens) {
                GLES20.glUniformMatrix4fv(uStFragLoc, 1, false, stMatrix, 0)
                GLES20.glUniform2f(
                    uPxToQuadLoc,
                    1f / (mvpMatrix[0] * viewWidth).coerceAtLeast(1f),
                    1f / (mvpMatrix[5] * viewHeight).coerceAtLeast(1f)
                )
                GLES20.glUniform2f(uLensLoc, lensDensity, lensFrost)
            }

            vertexBuffer.position(0)
            GLES20.glVertexAttribPointer(aPositionLoc, 3, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aPositionLoc)

            vertexBuffer.position(3)
            GLES20.glVertexAttribPointer(aTexCoordLoc, 2, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(aTexCoordLoc)

            if (!glassOnly) GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            if (glassAfter) drawGlassRows(rowSnap)
        }

        private fun computeMvpMatrix() {
            Matrix.setIdentityM(mvpMatrix, 0)
            val viewAspect = viewWidth.toFloat() / viewHeight.toFloat()
            val rawVideoAspect = (videoWidth.toFloat() * pixelRatio) / videoHeight.toFloat()

            var sx = 1f
            var sy = 1f

            when (aspectMode) {
                AspectMode.FIT -> {
                    if (rawVideoAspect > viewAspect) {
                        sy = viewAspect / rawVideoAspect
                    } else {
                        sx = rawVideoAspect / viewAspect
                    }
                }
                AspectMode.FILL -> {
                    if (rawVideoAspect > viewAspect) {
                        sx = rawVideoAspect / viewAspect
                    } else {
                        sy = viewAspect / rawVideoAspect
                    }
                }
                AspectMode.STRETCH -> {
                    sx = 1f
                    sy = 1f
                }
                AspectMode.RATIO_16_9 -> {
                    val target = 16f / 9f
                    if (target > viewAspect) sy = viewAspect / target else sx = target / viewAspect
                }
                AspectMode.RATIO_4_3 -> {
                    val target = 4f / 3f
                    if (target > viewAspect) sy = viewAspect / target else sx = target / viewAspect
                }
                AspectMode.ORIGINAL -> {
                    sx = (videoWidth.toFloat() / viewWidth.toFloat()).coerceAtMost(2f)
                    sy = (videoHeight.toFloat() / viewHeight.toFloat()).coerceAtMost(2f)
                }
            }

            Matrix.translateM(mvpMatrix, 0, panX, panY, 0f)
            Matrix.scaleM(mvpMatrix, 0, sx * zoomScale, sy * zoomScale, 1f)
        }

        private fun readCurrentFrameBitmap(): Bitmap? {
            return try {
                val w = viewWidth
                val h = viewHeight
                val buffer = IntArray(w * h)
                val intBuffer = IntBuffer.wrap(buffer)
                intBuffer.position(0)
                GLES20.glFinish()
                GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, intBuffer)

                val flipped = IntArray(w * h)
                for (y in 0 until h) {
                    val srcOffset = y * w
                    val dstOffset = (h - 1 - y) * w
                    for (x in 0 until w) {
                        val rgba = buffer[srcOffset + x]
                        val b = (rgba shr 16) and 0xFF
                        val r = (rgba shl 16) and 0xFF0000
                        val ga = rgba and 0xFF00FF00.toInt()
                        flipped[dstOffset + x] = ga or r or b
                    }
                }
                Bitmap.createBitmap(flipped, w, h, Bitmap.Config.ARGB_8888)
            } catch (_: Exception) {
                null
            }
        }

        override fun onFrameAvailable(st: SurfaceTexture?) {
            requestRender()
        }

        fun releaseSurfaceObjects() {
            releaseBlurObjects()
            outputSurface?.release()
            outputSurface = null
            surfaceTexture?.release()
            surfaceTexture = null
        }

        private fun releaseBlurObjects() {
            if (blurFboA != 0 || blurFboB != 0) {
                GLES20.glDeleteFramebuffers(2, intArrayOf(blurFboA, blurFboB), 0)
                blurFboA = 0
                blurFboB = 0
            }
            if (blurTexA != 0 || blurTexB != 0) {
                GLES20.glDeleteTextures(2, intArrayOf(blurTexA, blurTexB), 0)
                blurTexA = 0
                blurTexB = 0
            }
            blurW = 0
            blurH = 0
        }

        private fun ensureBlurFbos(): Boolean {
            val targetW = (viewWidth / 8).coerceIn(96, 256)
            val targetH = (viewHeight / 8).coerceIn(54, 144)
            if (blurFboA != 0 && blurFboB != 0 && blurTexA != 0 && blurTexB != 0 && blurW == targetW && blurH == targetH) {
                return true
            }
            releaseBlurObjects()
            val fbos = IntArray(2)
            val texs = IntArray(2)
            GLES20.glGenFramebuffers(2, fbos, 0)
            GLES20.glGenTextures(2, texs, 0)
            for (i in 0..1) {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texs[i])
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    targetW, targetH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
                )
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[i])
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, texs[i], 0
                )
            }
            val complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            if (!complete) {
                GLES20.glDeleteFramebuffers(2, fbos, 0)
                GLES20.glDeleteTextures(2, texs, 0)
                return false
            }
            blurFboA = fbos[0]
            blurTexA = texs[0]
            blurFboB = fbos[1]
            blurTexB = texs[1]
            blurW = targetW
            blurH = targetH
            return true
        }

        private fun renderBlurPasses(strength: Float): Boolean {
            if (oesCopyProgramId == 0 || blurProgramId == 0 || oesTextureId == 0) return false
            if (!ensureBlurFbos()) return false

            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glViewport(0, 0, blurW, blurH)

            // Pass 1: Downsample OES video frame into blurFboB using exact screen MVP/ST transform
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboB)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            drawPlainPicture()

            // Pass 2 & 3: Ping-pong separable 9-tap Gaussian blur (silky smooth, zero grain)
            GLES20.glUseProgram(blurProgramId)
            GLES20.glUniform1i(blurUTexLoc, 0)
            vertexBuffer.position(0)
            GLES20.glVertexAttribPointer(blurAPosLoc, 3, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(blurAPosLoc)
            vertexBuffer.position(3)
            GLES20.glVertexAttribPointer(blurATexLoc, 2, GLES20.GL_FLOAT, false, 20, vertexBuffer)
            GLES20.glEnableVertexAttribArray(blurATexLoc)

            val tx = 1f / blurW.toFloat()
            val ty = 1f / blurH.toFloat()
            val scale = strength.coerceIn(0.35f, 1.35f)

            // Iteration 1: H -> A, V -> B
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboA)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTexB)
            GLES20.glUniform2f(blurUDirLoc, tx * (0.85f * scale), 0f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboB)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTexA)
            GLES20.glUniform2f(blurUDirLoc, 0f, ty * (0.85f * scale))
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            // Iteration 2: silky optical liquid glass diffusion (preserves color & shape clarity, zero grain)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboA)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTexB)
            GLES20.glUniform2f(blurUDirLoc, tx * (1.25f * scale), 0f)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, blurFboB)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, blurTexA)
            GLES20.glUniform2f(blurUDirLoc, 0f, ty * (1.25f * scale))
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            // Restore screen framebuffer & viewport
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, viewWidth, viewHeight)
            return true
        }

        private fun createProgram(vertexSrc: String, fragmentSrc: String): Int {
            val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
            val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vShader)
            GLES20.glAttachShader(program, fShader)
            GLES20.glLinkProgram(program)
            GLES20.glDeleteShader(vShader)
            GLES20.glDeleteShader(fShader)
            return program
        }

        private fun compileShader(type: Int, src: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, src)
            GLES20.glCompileShader(shader)
            return shader
        }
    }

    companion object {
        /** The glass edge is softened over a pixel or two, so each strip is drawn a little larger. */
        private const val GLASS_EDGE_PX = 3f
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f, 0f, 0f, 0f,
            1f, -1f, 0f, 1f, 0f,
            -1f, 1f, 0f, 0f, 1f,
            1f, 1f, 0f, 1f, 1f
        )

        private const val VERTEX_SHADER = """
            uniform mat4 uMVPMatrix;
            uniform mat4 uSTMatrix;
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            varying vec2 vTexCoord;
            varying vec2 vScreenCoord;
            void main() {
                gl_Position = uMVPMatrix * aPosition;
                vTexCoord = (uSTMatrix * aTexCoord).xy;
                vScreenCoord = aTexCoord.xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef CLEAR_LENS
            precision highp float;
            uniform mat4 uStFrag;
            uniform vec2 uPxToQuad;
            uniform vec2 uLens;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES sTexture;
            uniform sampler2D sBlurTexture;
            uniform int uHasBlurTex;
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            varying highp vec2 vTexCoord;
            #else
            varying vec2 vTexCoord;
            #endif
            varying vec2 vScreenCoord;

            uniform float uBrightness;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uVibrance;
            uniform float uWarmth;
            uniform float uTint;
            uniform float uGamma;
            uniform float uSharpness;
            uniform float uVignette;
            uniform vec2 uTexelSize;
            uniform int uBypass;
            uniform float uFrameAlpha;
            uniform float uBackdropBlur;
            uniform vec2 uViewSize;
            uniform float uHudBlurStrength;
            uniform float uHudGlassIntensity;
            uniform float uHudGlassBorder;
            uniform int uHudRegionCount;
            uniform vec4 uHudRegions[24];
            uniform float uHudRadii[24];

            float sdRoundedBox(vec2 p, vec2 b, float r) {
                vec2 q = abs(p) - b + vec2(r);
                return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
            }

            #ifdef CLEAR_LENS
            // Reads the video at an offset in screen pixels (y down). Outside the picture is black.
            vec3 lensSample(vec2 offsetPx) {
                vec2 q = vScreenCoord + vec2(offsetPx.x, -offsetPx.y) * uPxToQuad;
                vec2 inside = step(vec2(0.0), q) * step(q, vec2(1.0));
                return texture2D(sTexture, (uStFrag * vec4(clamp(q, 0.0, 1.0), 0.0, 1.0)).xy).rgb * inside.x * inside.y;
            }

            vec3 clearLens(vec2 p, vec2 b, float r, float d, vec3 behind) {
                float bevel = min(min(b.x, b.y) * 0.62, 11.5 * uLens.x);
                float t = clamp(1.0 + d / bevel, 0.0, 1.0);
                vec2 g = vec2(
                    sdRoundedBox(p + vec2(1.0, 0.0), b, r) - sdRoundedBox(p - vec2(1.0, 0.0), b, r),
                    sdRoundedBox(p + vec2(0.0, 1.0), b, r) - sdRoundedBox(p - vec2(0.0, 1.0), b, r)
                );
                float len = length(g);
                vec2 n = len > 0.0001 ? g / len : vec2(0.0);
                float bend = bevel * 1.9 * clamp(uHudGlassIntensity / 0.75, 0.0, 2.0) * (1.0 - sqrt(1.0 - 0.98 * t * t));
                vec3 c;
                c.r = lensSample(-n * bend * 0.84).r;
                c.g = lensSample(-n * bend).g;
                c.b = lensSample(-n * bend * 1.16).b;
                c = mix(c, behind, uLens.y);
                float luma = dot(behind, vec3(0.2126, 0.7152, 0.0722));
                c = mix(c, vec3(0.063, 0.078, 0.125), clamp(0.12 + max(0.0, luma - 0.30) * 0.75 + uLens.y * 0.22, 0.0, 0.62));
                float facing = dot(n, vec2(-0.55, -0.83));
                float spec = max(facing, 0.0) + 0.55 * pow(max(-facing, 0.0001), 1.3);
                float line = (d + 0.8 * uLens.x) / (0.8 * uLens.x);
                float light = exp(-line * line) * (0.16 + 0.95 * spec) + 0.20 * t * t * t * spec;
                return mix(c, vec3(1.0), clamp(light * 0.85 * uHudGlassBorder / 0.60, 0.0, 1.0));
            }
            #endif

            void main() {
                vec3 color = texture2D(sTexture, vTexCoord).rgb;
                vec2 screenUv = clamp(gl_FragCoord.xy / max(uViewSize, vec2(1.0)), 0.0, 1.0);
                float hudMask = 0.0;
                float bestDist = 9999.0;
                float bestArea = 1e12;
                vec2 bestP = vec2(0.0);
                vec2 bestB = vec2(1.0);
                float bestR = 0.0;
                if ((uHudBlurStrength > 0.01 || uHudGlassIntensity > 0.01) && uHudRegionCount > 0 && uViewSize.y > 1.0) {
                    vec2 viewPx = vec2(gl_FragCoord.x, uViewSize.y - gl_FragCoord.y);
                    for (int i = 0; i < 24; i++) {
                        if (i >= uHudRegionCount) break;
                        vec4 rect = uHudRegions[i];
                        vec2 center = (rect.xy + rect.zw) * 0.5;
                        vec2 halfSize = (rect.zw - rect.xy) * 0.5;
                        if (halfSize.x > 0.5 && halfSize.y > 0.5) {
                            vec2 p = viewPx - center;
                            float d = sdRoundedBox(p, halfSize, uHudRadii[i]);
                            float m = smoothstep(1.5, -1.5, d);
                            float area = halfSize.x * halfSize.y;
                            if (m > 0.01 && (hudMask <= 0.01 || area < bestArea)) {
                                hudMask = m;
                                bestDist = d;
                                bestArea = area;
                                bestP = p;
                                bestB = halfSize;
                                bestR = uHudRadii[i];
                            }
                        }
                    }
                }
                if (uBackdropBlur > 0.01 && uHasBlurTex == 1) {
                    vec3 bCol = texture2D(sBlurTexture, screenUv).rgb;
                    color = mix(color, bCol, clamp(uBackdropBlur / 0.75, 0.0, 1.0));
                } else if (hudMask > 0.01) {
                    #ifdef CLEAR_LENS
                    vec3 behind = uHasBlurTex == 1 ? texture2D(sBlurTexture, screenUv).rgb : color;
                    color = mix(color, clearLens(bestP, bestB, bestR, bestDist, behind), hudMask);
                    #else
                    vec2 sampleUv = vTexCoord;
                    vec2 blurUv = screenUv;
                    float glassAmt = clamp(uHudGlassIntensity, 0.0, 3.0);
                    float gSafe = min(glassAmt, 1.35);
                    float rimMask = 0.0;
                    vec2 rimNormal = vec2(0.0, -1.0);
                    if (gSafe > 0.01) {
                        float bevelPx = clamp(min(bestB.x, bestB.y) * 0.36, 6.0, 22.0);
                        rimMask = smoothstep(-bevelPx, 0.0, bestDist);
                        float eps = 2.0;
                        float dx = sdRoundedBox(bestP + vec2(eps, 0.0), bestB, bestR) - sdRoundedBox(bestP - vec2(eps, 0.0), bestB, bestR);
                        float dy = sdRoundedBox(bestP + vec2(0.0, eps), bestB, bestR) - sdRoundedBox(bestP - vec2(0.0, eps), bestB, bestR);
                        vec2 grad = vec2(dx, dy);
                        float glen = length(grad);
                        if (glen > 0.0001) rimNormal = grad / glen;
                        // Smooth curved-glass lens refraction along bezel
                        float refractMag = rimMask * rimMask * 0.0085 * gSafe;
                        sampleUv = clamp(vTexCoord - rimNormal * refractMag, 0.0, 1.0);
                        // Screen UV has Y pointing up, while rimNormal has Y pointing down
                        blurUv = clamp(screenUv - vec2(rimNormal.x, -rimNormal.y) * refractMag, 0.0, 1.0);
                    }
                    vec3 baseSample = texture2D(sTexture, sampleUv).rgb;
                    vec3 blurred = baseSample;
                    if (uHudBlurStrength > 0.01 && uHasBlurTex == 1) {
                        vec3 smoothBlur = texture2D(sBlurTexture, blurUv).rgb;
                        float mixAmt = clamp(uHudBlurStrength / 0.65, 0.0, 1.0);
                        blurred = mix(baseSample, smoothBlur, mixAmt);
                    }
                    if (gSafe > 0.01 && uHasBlurTex == 1) {
                        // Subtle clean chromatic prism sheen sampled from the smooth blur buffer (zero grain!)
                        float disp = rimMask * 0.0022 * gSafe;
                        if (disp > 0.0001) {
                            vec2 nScr = vec2(rimNormal.x, -rimNormal.y);
                            float rCh = texture2D(sBlurTexture, clamp(blurUv - nScr * disp, 0.0, 1.0)).r;
                            float bCh = texture2D(sBlurTexture, clamp(blurUv + nScr * disp, 0.0, 1.0)).b;
                            float dMix = clamp(0.22 * rimMask * gSafe, 0.0, 0.28);
                            blurred.r = mix(blurred.r, rCh, dMix);
                            blurred.b = mix(blurred.b, bCh, dMix);
                        }
                    }
                    float luma = dot(blurred, vec3(0.2126, 0.7152, 0.0722));
                    vec3 vibrant = clamp(mix(vec3(luma), blurred, 1.18 + 0.14 * gSafe), 0.0, 1.0);
                    vec3 frosted = clamp((vibrant - 0.5) * 1.06 + 0.5 + vec3(0.012), 0.0, 1.0);
                    if (gSafe > 0.01) {
                        // Crisp wet Fresnel specular rim highlight (crystal-clear liquid glass edge)
                        float isSmallLens = 1.0 - smoothstep(1400.0, 9000.0, bestArea);
                        float borderAmt = clamp(uHudGlassBorder, 0.0, 1.0);
                        float edgeLine = smoothstep(-2.8, -0.25, bestDist);
                        float topLeft = clamp(dot(rimNormal, normalize(vec2(-0.62, -0.78))), 0.0, 1.0);
                        float botRight = clamp(dot(rimNormal, normalize(vec2(0.62, 0.78))), 0.0, 1.0);
                        float rimBoost = 1.0 + 0.45 * isSmallLens;
                        float spec = (edgeLine * (0.28 + 0.62 * topLeft + 0.26 * botRight) * borderAmt * rimBoost + rimMask * 0.045 * topLeft * rimBoost) * gSafe;
                        // Subtle inner concave shadow at bottom-right makes small buttons pop over bars/sheets
                        float innerDepth = isSmallLens * rimMask * (0.10 * botRight) * gSafe;
                        frosted = clamp(frosted - vec3(innerDepth) + vec3(spec), 0.0, 1.0);
                    }
                    color = mix(color, frosted, hudMask);
                    #endif
                }
                if (uBypass == 1) {
                    gl_FragColor = vec4(color, uFrameAlpha);
                    return;
                }

                if (uSharpness > 0.01) {
                    vec3 n = texture2D(sTexture, vTexCoord + vec2(0.0, uTexelSize.y)).rgb;
                    vec3 s = texture2D(sTexture, vTexCoord - vec2(0.0, uTexelSize.y)).rgb;
                    vec3 e = texture2D(sTexture, vTexCoord + vec2(uTexelSize.x, 0.0)).rgb;
                    vec3 w = texture2D(sTexture, vTexCoord - vec2(uTexelSize.x, 0.0)).rgb;
                    vec3 blur = (n + s + e + w) * 0.25;
                    float sharpAmt = uSharpness * 1.8 * (1.0 - hudMask);
                    color = clamp(color + (color - blur) * sharpAmt, 0.0, 1.0);
                }

                if (abs(uGamma - 1.0) > 0.01) {
                    color = pow(max(color, vec3(0.0001)), vec3(1.0 / max(uGamma, 0.1)));
                }
                if (abs(uContrast - 1.0) > 0.01 || abs(uBrightness) > 0.005) {
                    color = (color - 0.5) * uContrast + 0.5 + uBrightness;
                }

                if (abs(uWarmth) > 0.005 || abs(uTint) > 0.005) {
                    color.r += uWarmth * 0.12 - uTint * 0.04;
                    color.g += uTint * 0.08;
                    color.b -= uWarmth * 0.12 + uTint * 0.04;
                }

                if (abs(uSaturation - 1.0) > 0.01) {
                    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    color = mix(vec3(luma), color, uSaturation);
                }

                if (abs(uVibrance) > 0.005) {
                    float maxC = max(color.r, max(color.g, color.b));
                    float minC = min(color.r, min(color.g, color.b));
                    float sat = maxC - minC;
                    float amt = uVibrance * (1.0 - sat);
                    float lum = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    color = mix(vec3(lum), color, 1.0 + amt);
                }

                if (uVignette > 0.01) {
                    vec2 d = vScreenCoord - vec2(0.5);
                    float dist = dot(d, d);
                    color *= clamp(1.0 - dist * uVignette * 1.5, 0.0, 1.0);
                }

                gl_FragColor = vec4(clamp(color, 0.0, 1.0), uFrameAlpha);
            }
        """

        private const val OES_COPY_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES sTexture;
            // Medium precision cannot tell neighbouring pixels of a large picture apart.
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            varying highp vec2 vTexCoord;
            #else
            varying vec2 vTexCoord;
            #endif
            void main() {
                gl_FragColor = vec4(texture2D(sTexture, vTexCoord).rgb, 1.0);
            }
        """

        private const val BLUR_VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord.xy;
            }
        """

        private const val BLUR_FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D sTexture;
            uniform vec2 uDir;
            varying vec2 vTexCoord;
            void main() {
                vec3 sum = texture2D(sTexture, vTexCoord).rgb * 0.22702703;
                vec2 o1 = uDir * 1.38461538;
                vec2 o2 = uDir * 3.23076923;
                sum += texture2D(sTexture, clamp(vTexCoord + o1, 0.0, 1.0)).rgb * 0.31621622;
                sum += texture2D(sTexture, clamp(vTexCoord - o1, 0.0, 1.0)).rgb * 0.31621622;
                sum += texture2D(sTexture, clamp(vTexCoord + o2, 0.0, 1.0)).rgb * 0.07027027;
                sum += texture2D(sTexture, clamp(vTexCoord - o2, 0.0, 1.0)).rgb * 0.07027027;
                gl_FragColor = vec4(sum, 1.0);
            }
        """
    }
}
