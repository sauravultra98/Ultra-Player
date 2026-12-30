package com.sauravultra.ultramx.player

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import kotlin.math.abs

class GestureOverlayHelper(
    context: Context,
    private val hostView: View,
    private val listener: Listener
) {

    interface Listener {
        fun isLocked(): Boolean
        fun areGesturesEnabled(): Boolean
        fun isZoomed(): Boolean
        fun isScreenMoveEnabled(): Boolean
        fun onSingleTap()
        fun onDoubleTapLeft()
        fun onDoubleTapRight()
        fun onDoubleTapCenter()
        /** True shortly after a skip, while each further tap on a side skips again. */
        fun isSkipping(): Boolean
        fun onLongPressSpeed(active: Boolean)
        fun onBrightnessStart(): Float
        fun onBrightnessDelta(startValue: Float, deltaFraction: Float)
        fun onVolumeStart(): Float
        fun onVolumeDelta(startValue: Float, deltaFraction: Float)
        fun onSeekStart()
        fun onSeekDelta(deltaMs: Long)
        fun onSeekCommit(deltaMs: Long)
        fun onPinchZoom(scaleFactor: Float)
        fun onZoomPan(dxNorm: Float, dyNorm: Float)
        fun onGestureEnded()
    }

    private enum class DragMode { NONE, BRIGHTNESS, VOLUME, SEEK, PAN }

    private var dragMode = DragMode.NONE
    private var downX = 0f
    private var downY = 0f
    private var lastPanX = 0f
    private var lastPanY = 0f
    private var startBrightness = 0.5f
    private var startVolume = 0.5f
    private var accumulatedSeekMs = 0L
    private var isLongPressSpeedActive = false
    private var isPinching = false

    private val edgeMarginPx = 16f * context.resources.displayMetrics.density
    private val touchSlopPx = 10f * context.resources.displayMetrics.density

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            private var tapWasSkip = false

            private fun skipAt(x: Float): Boolean {
                val w = hostView.width.coerceAtLeast(1)
                when {
                    x < w * 0.34f -> listener.onDoubleTapLeft()
                    x > w * 0.66f -> listener.onDoubleTapRight()
                    else -> return false
                }
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                tapWasSkip = !listener.isLocked() && listener.isSkipping() && skipAt(e.x)
                return tapWasSkip
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!tapWasSkip) listener.onSingleTap()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (listener.isLocked()) {
                    listener.onSingleTap()
                    return true
                }
                if (!skipAt(e.x)) listener.onDoubleTapCenter()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (listener.isLocked() || !listener.areGesturesEnabled() || dragMode != DragMode.NONE || isPinching) {
                    return
                }
                isLongPressSpeedActive = true
                listener.onLongPressSpeed(true)
            }
        }
    )

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                if (listener.isLocked()) return false
                isPinching = true
                dragMode = DragMode.NONE
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (listener.isLocked()) return false
                listener.onPinchZoom(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinching = false
            }
        }
    )

    fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastPanX = event.x
                lastPanY = event.y
                dragMode = DragMode.NONE
                accumulatedSeekMs = 0L
            }

            MotionEvent.ACTION_MOVE -> {
                if (listener.isLocked() || !listener.areGesturesEnabled() || isPinching || isLongPressSpeedActive) {
                    return true
                }
                if (event.pointerCount > 1) return true

                val dx = event.x - downX
                val dy = event.y - downY
                val w = hostView.width.coerceAtLeast(1).toFloat()
                val h = hostView.height.coerceAtLeast(1).toFloat()

                if (dragMode == DragMode.NONE) {
                    // Respect system gesture margins
                    if (downY < edgeMarginPx || downY > h - edgeMarginPx ||
                        downX < edgeMarginPx || downX > w - edgeMarginPx
                    ) {
                        return true
                    }
                    if (listener.isZoomed() && listener.isScreenMoveEnabled() &&
                        downX in (w * 0.25f)..(w * 0.75f) &&
                        (abs(dx) > touchSlopPx || abs(dy) > touchSlopPx)
                    ) {
                        dragMode = DragMode.PAN
                        lastPanX = event.x
                        lastPanY = event.y
                    } else if (abs(dx) > touchSlopPx && abs(dx) > abs(dy)) {
                        dragMode = DragMode.SEEK
                        listener.onSeekStart()
                    } else if (abs(dy) > touchSlopPx && abs(dy) >= abs(dx)) {
                        if (downX < w * 0.5f) {
                            dragMode = DragMode.BRIGHTNESS
                            startBrightness = listener.onBrightnessStart()
                        } else {
                            dragMode = DragMode.VOLUME
                            startVolume = listener.onVolumeStart()
                        }
                    }
                }

                when (dragMode) {
                    DragMode.BRIGHTNESS -> {
                        val deltaFraction = -dy / (h * 0.65f)
                        listener.onBrightnessDelta(startBrightness, deltaFraction)
                    }
                    DragMode.VOLUME -> {
                        val deltaFraction = -dy / (h * 0.65f)
                        listener.onVolumeDelta(startVolume, deltaFraction)
                    }
                    DragMode.SEEK -> {
                        // Full width swipe = 90 seconds
                        val deltaMs = ((dx / w) * 90_000f).toLong()
                        accumulatedSeekMs = deltaMs
                        listener.onSeekDelta(deltaMs)
                    }
                    DragMode.PAN -> {
                        val panDx = (event.x - lastPanX) / w
                        val panDy = -(event.y - lastPanY) / h
                        listener.onZoomPan(panDx, panDy)
                        lastPanX = event.x
                        lastPanY = event.y
                    }
                    DragMode.NONE -> Unit
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isLongPressSpeedActive) {
                    isLongPressSpeedActive = false
                    listener.onLongPressSpeed(false)
                }
                if (dragMode == DragMode.SEEK) {
                    listener.onSeekCommit(accumulatedSeekMs)
                }
                if (dragMode != DragMode.NONE) {
                    listener.onGestureEnded()
                }
                dragMode = DragMode.NONE
                isPinching = false
            }
        }
        return true
    }
}
