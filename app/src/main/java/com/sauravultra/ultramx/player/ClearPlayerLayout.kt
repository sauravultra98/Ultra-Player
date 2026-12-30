package com.sauravultra.ultramx.player

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.databinding.ActivityPlayerBinding

/**
 * The Clear Lens arrangement of the player controls: separate glass pieces for back, title, actions, seek bar and
 * options in place of two full bars. It rearranges the existing views and puts them back when the style is off.
 */
internal class ClearPlayerLayout(private val b: ActivityPlayerBinding, private val prefs: PreferencesManager) {

    private class Place(val view: View, val parent: ViewGroup, val params: LinearLayout.LayoutParams)

    private val context = b.root.context
    private val d = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()

    private val titleRow = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val actions = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private val seekPill = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val icons = listOf(b.btnDecoder, b.btnPipWindow, b.btnFilters, b.btnAudio, b.btnSubtitles, b.btnPip)

    private val places = mutableListOf<Place>()
    private val paddings = mutableMapOf<View, IntArray>()
    private var restyle: (() -> Unit)? = null
    private var styledLandscape = false

    var active = false
        private set

    init {
        b.controlsOverlay.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (active && v.width > 0 && (v.width > v.height) != styledLandscape) v.post { if (active) restyle?.invoke() }
        }
    }

    fun setActive(on: Boolean) {
        if (on == active) return
        active = on
        if (on) arrange() else restore()
    }

    private fun arrange() {
        places.clear()
        paddings.clear()
        listOf(b.playerTopBar, b.centerControls, b.playerBottomBar).forEach { parent ->
            for (i in 0 until parent.childCount) {
                val child = parent.getChildAt(i)
                places += Place(child, parent, LinearLayout.LayoutParams(child.layoutParams as LinearLayout.LayoutParams))
            }
        }
        listOf(b.playerTopBar, b.playerBottomBar, b.tvVideoTitle, b.btnPlayerTools).forEach {
            paddings[it] = intArrayOf(it.paddingLeft, it.paddingTop, it.paddingRight, it.paddingBottom)
        }
        b.playerTopBar.removeAllViews()
        b.playerBottomBar.removeAllViews()
        titleRow.addView(b.btnBack)
        titleRow.addView(b.tvVideoTitle)
        icons.forEach { actions.addView(it) }
        b.playerTopBar.addView(titleRow)
        b.playerTopBar.addView(actions)
        listOf(b.tvCurrentTime, b.seekBar, b.tvTotalTime).forEach { seekPill.addView(it) }
        b.playerBottomBar.addView(seekPill)
        b.playerBottomBar.addView(b.btnPlayerTools)
        b.btnPlayerTools.text = ""
        b.btnPlayerTools.contentDescription = "Options"
        b.btnPlayerTools.foreground = context.getDrawable(R.drawable.ic_tune)?.mutate()?.apply { setTintList(ColorStateList.valueOf(Color.WHITE)) }
        b.btnPlayerTools.foregroundGravity = Gravity.CENTER
    }

    private fun restore() {
        restyle = null
        listOf(titleRow, actions, seekPill, b.playerTopBar, b.playerBottomBar).forEach { it.removeAllViews() }
        places.forEach { place ->
            if (place.parent === b.centerControls) place.view.layoutParams = place.params
            else place.parent.addView(place.view, place.params)
        }
        paddings.forEach { (view, p) -> view.setPadding(p[0], p[1], p[2], p[3]) }
        b.playerTopBar.orientation = LinearLayout.HORIZONTAL
        b.playerTopBar.gravity = Gravity.CENTER_VERTICAL
        b.tvVideoTitle.background = null
        b.tvVideoTitle.gravity = Gravity.START or Gravity.TOP
        b.btnPlayerTools.text = "Options"
        b.btnPlayerTools.contentDescription = null
        b.btnPlayerTools.foreground = null
    }

    /** Space above the title and below the seek bar, clear of a camera cut-out. */
    fun edgeInset(top: Boolean): Int {
        if (!prefs.clearLensEnabled) return 0
        val cutout = if (top && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            b.root.rootWindowInsets?.displayCutout?.safeInsetTop ?: 0
        } else 0
        return maxOf(dp(14f), if (cutout > 0) cutout + dp(6f) else 0)
    }

    /** Sizes everything from the player's own settings. [glass] makes the background of one glass piece. */
    fun style(glass: () -> Drawable) {
        if (!active) return
        restyle = { style(glass) }
        val overlay = b.controlsOverlay
        val landscape = if (overlay.width > 0) overlay.width > overlay.height
        else context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        styledLandscape = landscape
        val icon = dp(prefs.playerTitleIconSizeDp.coerceIn(28, 72).toFloat())
        val rowH = maxOf(dp(prefs.playerBottomBarHeightDp.coerceIn(40, 120) * 0.55f), dp(40f), icon + dp(8f))
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT

        val hasActions = icons.any { it.visibility == View.VISIBLE }
        actions.visibility = if (hasActions) View.VISIBLE else View.GONE
        // Upright, the title gets a row of its own; sideways there is room for both in one.
        b.playerTopBar.background = null
        b.playerTopBar.setPadding(0, 0, 0, 0)
        b.playerTopBar.orientation = if (landscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        b.playerTopBar.gravity = if (landscape) Gravity.CENTER_VERTICAL else Gravity.END
        b.playerTopBar.layoutParams = b.playerTopBar.layoutParams.apply {
            height = if (landscape || !hasActions) rowH else rowH * 2 + dp(10f)
        }
        titleRow.layoutParams = if (landscape) LinearLayout.LayoutParams(0, rowH, 1f) else LinearLayout.LayoutParams(match, rowH)
        actions.layoutParams = LinearLayout.LayoutParams(wrap, rowH).apply {
            if (landscape) marginStart = dp(12f) else topMargin = dp(10f)
        }
        actions.setPadding(dp(8f), 0, dp(8f), 0)
        actions.background = glass()
        icons.forEach { view ->
            view.layoutParams = LinearLayout.LayoutParams(icon, icon).apply { marginStart = dp(3f); marginEnd = dp(3f) }
        }
        b.btnBack.layoutParams = LinearLayout.LayoutParams(rowH, rowH).apply { marginEnd = dp(10f) }
        // The title takes all the width the action icons leave, and the whole row when they are hidden.
        b.tvVideoTitle.layoutParams = LinearLayout.LayoutParams(0, rowH, 1f)
        b.tvVideoTitle.gravity = Gravity.CENTER_VERTICAL
        b.tvVideoTitle.setPadding(dp(20f), 0, dp(20f), 0)
        b.tvVideoTitle.background = glass()

        b.playerBottomBar.background = null
        b.playerBottomBar.setPadding(0, 0, 0, 0)
        b.playerBottomBar.layoutParams = b.playerBottomBar.layoutParams.apply { height = rowH }
        seekPill.layoutParams = LinearLayout.LayoutParams(0, rowH, 1f)
        seekPill.setPadding(dp(18f), 0, dp(18f), 0)
        seekPill.background = glass()
        b.tvTotalTime.layoutParams = LinearLayout.LayoutParams(wrap, wrap)
        b.btnPlayerTools.setPadding(0, 0, 0, 0)
        b.btnPlayerTools.layoutParams = LinearLayout.LayoutParams(rowH, rowH).apply { marginStart = dp(10f) }

        spaceCenterButtons()
    }

    /** Applies the two spacing settings to the five centre buttons, never wider than the screen. Used by both layouts. */
    fun spaceCenterButtons() {
        val row = b.centerControls
        val buttons = (0 until row.childCount).map { row.getChildAt(it) }
        if (buttons.size != 5) return
        val inner = dp(prefs.playerPlayGapDp.toFloat())
        val outer = dp(prefs.playerSideGapDp.toFloat())
        val used = buttons.sumOf { it.layoutParams.width } + row.paddingLeft + row.paddingRight
        val width = b.controlsOverlay.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        val fit = ((width - used - dp(8f)).coerceAtLeast(0) / (2f * (inner + outer)).coerceAtLeast(1f)).coerceAtMost(1f)
        buttons.forEachIndexed { i, button ->
            button.layoutParams = (button.layoutParams as LinearLayout.LayoutParams).apply {
                marginStart = when (i) {
                    0 -> 0
                    1, 4 -> (outer * fit).toInt()
                    else -> (inner * fit).toInt()
                }
                marginEnd = 0
            }
        }
    }

    fun actionsChanged() {
        if (active) restyle?.invoke()
    }

    /** The glass pieces that replace the two bars, for the video shader. */
    fun glassPieces(): List<View> = listOf(b.btnBack, b.tvVideoTitle, actions, seekPill, b.btnPlayerTools)

    /** The round action icons inside their shared pill. */
    fun actionIcons(): List<View> = if (actions.visibility == View.VISIBLE) icons else emptyList()
}
