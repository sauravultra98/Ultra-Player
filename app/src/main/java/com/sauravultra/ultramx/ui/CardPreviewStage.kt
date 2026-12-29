package com.sauravultra.ultramx.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout

/**
 * Shows the app's real cards as a live preview. [buildCard] makes a freshly bound card for each refresh, so the
 * preview always matches the Home tabs. A replaced card stays on top briefly while thumbnails load beneath it.
 */
@SuppressLint("ViewConstructor")
internal class CardPreviewStage(
    context: Context,
    private val maxHeightPx: Int,
    private val fromTop: Boolean = false,
    private val buildCard: (FrameLayout) -> View?
) : FrameLayout(context), LivePreview {

    private var refreshQueued = false

    init {
        clipToOutline = true
        setPadding(0, if (fromTop) 0 else (12 * resources.displayMetrics.density).toInt(), 0, 0)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        rebuild()
    }

    override fun refresh() {
        if (refreshQueued) return
        refreshQueued = true
        postDelayed({
            refreshQueued = false
            rebuild()
        }, 100L)
    }

    private fun rebuild() {
        val previous = (0 until childCount).map { getChildAt(it) }
        val card = buildCard(this) ?: return
        val width = card.layoutParams?.width ?: LayoutParams.MATCH_PARENT
        val height = card.layoutParams?.height ?: LayoutParams.WRAP_CONTENT
        val margins = card.layoutParams as? MarginLayoutParams
        // A card taller than the stage keeps its info bar in view, unless the preview shows it from the top.
        card.layoutParams = LayoutParams(width, height, if (fromTop) Gravity.TOP else Gravity.BOTTOM).apply {
            marginStart = margins?.marginStart ?: 0
            marginEnd = margins?.marginEnd ?: 0
            bottomMargin = (12 * resources.displayMetrics.density).toInt()
        }
        addView(card, 0)
        if (previous.isNotEmpty()) postDelayed({ previous.forEach { removeView(it) } }, 90L)
    }

    // Cards get an open-ended height, as in the Home list. With a limit, the video card grows to fill it.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val widthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        val heightSpec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        var height = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            measureChildWithMargins(child, widthSpec, 0, heightSpec, 0)
            val margins = child.layoutParams as MarginLayoutParams
            height = maxOf(height, child.measuredHeight + margins.topMargin + margins.bottomMargin)
        }
        setMeasuredDimension(width, minOf(height + paddingTop + paddingBottom, maxHeightPx))
    }

    // Preview only: the cards inside must not open folders, videos or menus.
    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
}
