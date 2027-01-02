package com.sauravultra.ultramx.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.theme.ClearLensDockDrawable
import com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.launch

/** The library as the Home screen last had it, so other screens can preview with the user's own videos. */
internal object PreviewLibrary {
    var folders: List<VideoFolder> = emptyList()
    var videos: List<VideoItem> = emptyList()

    /** Stand-ins that keep the previews working before any video has been found. */
    val sampleVideos: List<VideoItem> = listOf("Mountain Trip", "City Lights", "Beach Day").mapIndexed { i, name ->
        VideoItem(
            id = -1L - i, title = name, displayName = "$name.mp4", uriString = "", path = "", folderName = "Movies",
            bucketId = "preview", durationMs = (12 + 9L * i) * 60_000L, sizeBytes = 840_000_000L + 310_000_000L * i,
            width = 1920, height = 1080, dateAddedSec = 0L, mimeType = "video/mp4"
        )
    }
    val sampleFolder = VideoFolder("preview", "Movies", "", sampleVideos, sampleVideos.sumOf { it.sizeBytes }, 0L)
}

/** Drawing shared by the real bottom bar and its previews, so both always look the same. */
internal object BottomBarGlass {
    fun background(target: View, palette: ThemePalette, prefs: PreferencesManager, source: () -> View?): Drawable {
        val d = target.resources.displayMetrics.density
        val aggrGlass = prefs.aggressiveGlassBlur
        val alphaPct = if (palette.isDark) {
            (58 + (prefs.bottomBarBlurIntensity.coerceIn(0, 100) * 26 / 100)).coerceIn(58, 86)
        } else {
            (68 + (prefs.bottomBarBlurIntensity.coerceIn(0, 100) * 18 / 100)).coerceIn(68, 88)
        }
        val alphaByte = (alphaPct * 255 / 100).coerceIn(135, 225)
        val liquidNav = prefs.liquidGlassTabsEnabled
        val navGlassAmt = (prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f)
        val navBorderPct = (prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f)
        val dockTintTop = if (liquidNav) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, (14 + (6 * navGlassAmt.coerceAtMost(1.5f))).toInt().coerceIn(10, 32))
            else ColorUtils.setAlphaComponent(Color.WHITE, (36 + (10 * navGlassAmt.coerceAtMost(1.5f))).toInt().coerceIn(28, 62))
        } else if (aggrGlass) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.parseColor("#222430"), 88)
            else ColorUtils.setAlphaComponent(Color.WHITE, 124)
        } else if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.parseColor("#20202A"), alphaByte)
        } else {
            ColorUtils.setAlphaComponent(Color.WHITE, alphaByte)
        }
        val dockTintBot = if (liquidNav) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.parseColor("#0A0D14"), 88)
            else ColorUtils.setAlphaComponent(Color.parseColor("#18202E"), 72)
        } else if (aggrGlass) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.parseColor("#12131A"), 98)
            else ColorUtils.setAlphaComponent(Color.parseColor("#EEF2F8"), 96)
        } else if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.parseColor("#101016"), (alphaByte + 18).coerceAtMost(238))
        } else {
            ColorUtils.setAlphaComponent(Color.parseColor("#EDF1F7"), (alphaByte - 10).coerceAtLeast(125))
        }
        val dockStrokeAlpha = if (liquidNav) {
            (navBorderPct * if (palette.isDark) 195f else 230f).toInt().coerceIn(0, 240)
        } else {
            if (palette.isDark) 58 else 145
        }
        val dockStroke = ColorUtils.setAlphaComponent(Color.WHITE, dockStrokeAlpha)
        val dockStrokeW = if (dockStrokeAlpha > 0) (if (liquidNav) 1.35f * d else 1f) else 0f
        val dockFallback = if (palette.isDark) Color.parseColor("#0A0A0E") else Color.parseColor("#EAEEF4")
        val dockGlass = FrostedGlassBackdropDrawable(
            targetView = target,
            backdropSourceProvider = source,
            cornerRadiusPx = 999f * d,
            tintTop = dockTintTop,
            tintBottom = dockTintBot,
            strokeColor = dockStroke,
            strokeWidthPx = dockStrokeW,
            fallbackBgColor = dockFallback,
            aggressive = aggrGlass || liquidNav,
            liquidGlass = liquidNav,
            glassIntensity = navGlassAmt,
            glassBorder = navBorderPct,
            clearShade = 0.46f,
            clearSoftenDp = 2.5f
        )
        return if (prefs.clearLensEnabled) {
            ClearLensDockDrawable(
                bar = dockGlass,
                lens = FrostedGlassBackdropDrawable(
                    targetView = target,
                    backdropSourceProvider = source,
                    cornerRadiusPx = 999f * d,
                    tintTop = dockTintTop,
                    tintBottom = dockTintBot,
                    strokeColor = dockStroke,
                    strokeWidthPx = dockStrokeW,
                    fallbackBgColor = dockFallback,
                    glassIntensity = navGlassAmt,
                    glassBorder = navBorderPct * 1.25f,
                    clearMagnify = 1.22f,
                    clearShade = 0.34f,
                    clearSoftenDp = 1.2f
                ),
                lensInsetPx = (5 * d).toInt()
            )
        } else {
            dockGlass
        }
    }

    private val ICONS = intArrayOf(R.drawable.ic_nav_folders, R.drawable.ic_nav_videos, R.drawable.ic_nav_themes, R.drawable.ic_person)
    private val CLEAR_ICONS = intArrayOf(R.drawable.ic_tab_folders, R.drawable.ic_tab_videos, R.drawable.ic_tab_themes, R.drawable.ic_tab_about)

    /** Clear Lens has its own larger, bolder tab icons. [keepImage] leaves the user's photo on the About tab. */
    fun styleTabIcon(icon: ImageView, tab: Int, clear: Boolean, keepImage: Boolean = false) {
        if (!keepImage) icon.setImageResource((if (clear) CLEAR_ICONS else ICONS)[tab])
        val size = ((if (clear) 29 else 24) * icon.resources.displayMetrics.density).toInt()
        if (icon.layoutParams.width != size) icon.layoutParams = icon.layoutParams.apply { width = size; height = size }
    }

    /** The highlight behind the selected tab when Clear Lens is off. */
    fun selectedPill(palette: ThemePalette, prefs: PreferencesManager, d: Float): Drawable {
        val border = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 62 else 148),
                ColorUtils.setAlphaComponent(if (palette.isDark) Color.parseColor("#181C26") else Color.WHITE, if (palette.isDark) 78 else 112)
            )
        ).apply {
            cornerRadius = 999f * d
            setStroke((1.1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, (border * 205f).toInt().coerceIn(48, 235)))
        }
    }
}

/** Builds its content the first time it becomes visible, so previews in closed sections cost nothing. */
@SuppressLint("ViewConstructor")
internal class LazyPreview(context: Context, private var build: (() -> View)?) : FrameLayout(context) {
    val content: View? get() = getChildAt(0)

    // Views in a closed section or another tab are never measured, so this only runs once the preview is on screen.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        build?.let { make ->
            build = null
            addViewInLayout(make(), -1, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT), true)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun refresh() {
        (content as? LivePreview)?.refresh()
    }
}

internal interface LivePreview {
    fun refresh()
}

/** Rounded, touch-proof frame that redraws at most every 60 ms while a slider moves. */
@SuppressLint("ViewConstructor")
internal open class PreviewFrame(context: Context, private val heightPx: Int, radiusDp: Float = 20f) : FrameLayout(context), LivePreview {
    var restyle: () -> Unit = {}
    private var queued = false

    init {
        val r = radiusDp * resources.displayMetrics.density
        ClearLensKit.keepDrawn(this)
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, r)
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun refresh() {
        if (queued) return
        queued = true
        postDelayed({
            queued = false
            restyle()
        }, 60L)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(heightPx, MeasureSpec.EXACTLY))

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true
}

/** Live previews made from the app's real cards and bars, for every place where the look can be changed. */
internal class SettingPreviews(
    private val activity: AppCompatActivity,
    private val prefs: PreferencesManager,
    private val palette: () -> ThemePalette,
    private val pageBackground: () -> Drawable?,
    private val folders: () -> List<VideoFolder>,
    private val videos: () -> List<VideoItem>,
    private val styleLogo: ((TextView, () -> View?) -> Unit)? = null
) {
    private val density get() = activity.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()

    /** Real Home cards. [fromTop] shows the top of a tall card instead of its lower part. */
    fun cards(forFolders: Boolean, maxHeightPx: Int, plain: Boolean = false, fromTop: Boolean = false): CardPreviewStage {
        val folderList = folders().filter { it.videos.isNotEmpty() }.sortedBy { prefs.isFolderCollapsed(it.bucketId) }
            .ifEmpty { List(3) { PreviewLibrary.sampleFolder } }
        val videoList = videos().filter { !it.title.startsWith(".trashed-") && it.durationMs > 0L }
            .sortedBy { prefs.isVideoCollapsed(it.uriString) }
            .ifEmpty { PreviewLibrary.sampleVideos }
        return CardPreviewStage(activity, maxHeightPx, fromTop) { stage ->
            val look = palette()
            if (!plain) stage.background = ClearLensKit.rounded(20f * density, look.background)
            val cols = (if (forFolders) prefs.homeGridColumns else prefs.videoGridColumns).coerceIn(1, 3)
            val adapter: RecyclerView.Adapter<RecyclerView.ViewHolder> =
                if (forFolders) {
                    FolderAdapter(prefs, look, onFolderClick = {}).apply { submit(folderList.take(cols), look) }
                } else {
                    VideoAdapter(prefs, look, cols > 1, activity.lifecycleScope, { _, _ -> }, { _, _ -> }).apply {
                        cinematicMode = prefs.cinematicUiEnabled
                        submit(videoList.take(if (prefs.clearVideoListActive) 2 else cols), look, cinematicMode || cols > 1)
                    }
                }
            fun card(parent: ViewGroup, index: Int): View =
                adapter.createViewHolder(parent, adapter.getItemViewType(index)).also { adapter.bindViewHolder(it, index) }.itemView
            val view = if (!forFolders && prefs.clearVideoListActive) {
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    for (i in 0 until adapter.itemCount) addView(card(this, i))
                }
            } else if (cols == 1) {
                card(stage, 0)
            } else {
                LinearLayout(activity).apply {
                    for (i in 0 until adapter.itemCount) {
                        val item = card(this, i)
                        val margins = item.layoutParams as? ViewGroup.MarginLayoutParams
                        addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginStart = margins?.marginStart ?: 0
                            marginEnd = margins?.marginEnd ?: 0
                        })
                    }
                }
            }
            ThemeEngine.applyFontRecursively(view, prefs.appFontStyle)
            view
        }
    }

    /** A piece of the Home screen: page colour, logo, a folder card and the bottom bar with its glass. */
    fun home(): PreviewFrame {
        val top = if (styleLogo != null) dp(58f) else 0
        val frame = PreviewFrame(activity, dp(228f) + top)
        val cards = cards(forFolders = true, maxHeightPx = dp(228f), plain = true, fromTop = true)
        val scene = FrameLayout(activity).apply {
            addView(cards, FrameLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP).apply { topMargin = top })
        }
        frame.addView(scene, FrameLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.MATCH))
        val logo = styleLogo?.let {
            TextView(activity).apply {
                textSize = 18f
                maxLines = 1
                gravity = Gravity.CENTER
                setPadding(dp(20f), 0, dp(20f), 0)
                frame.addView(this, FrameLayout.LayoutParams(ClearLensKit.WRAP, dp(50.4f)).apply {
                    marginStart = dp(14f)
                    topMargin = dp(8f)
                })
            }
        }
        val bar = LinearLayout(activity).apply { gravity = Gravity.CENTER }
        val tabs = listOf(
            activity.getString(R.string.tab_folders), activity.getString(R.string.tab_videos), "Themes", "About"
        ).map { name ->
            val iv = ImageView(activity)
            val tv = TextView(activity).apply {
                text = name
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val tab = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                addView(iv, LinearLayout.LayoutParams(dp(24f), dp(24f)))
                addView(tv)
            }
            bar.addView(tab, LinearLayout.LayoutParams(0, dp(62f), 1f))
            Triple(tab, iv, tv)
        }
        frame.addView(bar, FrameLayout.LayoutParams(ClearLensKit.MATCH, dp(84f), Gravity.BOTTOM))
        bar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeLens(bar, tabs[0].first) }

        frame.restyle = {
            val look = palette()
            frame.background = pageBackground() ?: ClearLensKit.rounded(0f, look.background)
            logo?.let { styleLogo?.invoke(it) { scene } }
            ThemeEngine.applyBottomBarStyle(bar, look, prefs.bottomBarStyle, prefs.bottomBarBlurEnabled, cornerDp = prefs.bottomBarCornerDp)
            bar.background = BottomBarGlass.background(bar, look, prefs) { scene }
            bar.clipToOutline = true
            val clear = prefs.clearLensEnabled
            tabs.forEachIndexed { i, (tab, iv, tv) ->
                val color = if (i == 0) look.primary else ColorUtils.setAlphaComponent(Color.WHITE, 245)
                BottomBarGlass.styleTabIcon(iv, i, clear)
                ThemeEngine.applyIconPackToBarIcon(iv, prefs.iconPackStyle)
                iv.setColorFilter(color)
                iv.scaleX = if (clear && i == 0) 1.1f else 1f
                iv.scaleY = iv.scaleX
                tv.setTextColor(if (clear) Color.WHITE else color)
                tv.setShadowLayer(4f, 0f, 1.5f, ColorUtils.setAlphaComponent(Color.BLACK, if (i == 0) 90 else 165))
                tab.background = if (i == 0 && !clear) BottomBarGlass.selectedPill(look, prefs, density) else null
            }
            placeLens(bar, tabs[0].first)
            ThemeEngine.applyFontRecursively(frame, prefs.appFontStyle)
        }
        frame.restyle()
        // The glass samples the card, whose thumbnail arrives a moment later.
        longArrayOf(250L, 900L).forEach { delay -> frame.postDelayed({ bar.invalidate(); logo?.invalidate() }, delay) }
        val barOnly = frame.restyle
        frame.restyle = {
            barOnly()
            cards.refresh()
            frame.postDelayed({ bar.invalidate() }, 300L)
        }
        return frame
    }

    private fun placeLens(bar: View, tab: View) {
        if (tab.width > 0) (bar.background as? ClearLensDockDrawable)?.setLens(tab.left + tab.width / 2f, tab.width)
    }

    /** A video frame with the player's title and seek bars at a reduced size. */
    fun player(): PreviewFrame = if (prefs.clearLensEnabled) clearPlayer() else classicPlayer()

    /** The Clear Lens player: separate glass pieces around the video. */
    private fun clearPlayer(): PreviewFrame {
        val frame = PreviewFrame(activity, dp(196f))
        val cover = cover(frame)
        fun text(label: String, size: Float) = ClearLensKit.label(activity, size, bold = true).apply { text = label }
        fun icon(res: Int, padDp: Float) = ImageView(activity).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            setPadding(dp(padDp), dp(padDp), dp(padDp), dp(padDp))
        }
        fun row(gravity: Int, vararg views: Pair<View, LinearLayout.LayoutParams>) = LinearLayout(activity).apply {
            this.gravity = gravity
            views.forEach { (view, params) -> addView(view, params) }
        }
        fun size(w: Int, h: Int = ClearLensKit.MATCH, weight: Float = 0f, start: Float = 0f) =
            LinearLayout.LayoutParams(w, h, weight).apply { marginStart = dp(start) }

        val back = icon(R.drawable.ic_back, 8f)
        val title = text(ClearLensKit.cleanTitle(firstVideo().title), 11f).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), 0, dp(12f), 0)
        }
        val actions = row(Gravity.CENTER, *listOf(R.drawable.ic_palette, R.drawable.ic_audio, R.drawable.ic_subtitles)
            .map { icon(it, 5f) to size(dp(27f), dp(27f)) }.toTypedArray()).apply { setPadding(dp(5f), 0, dp(5f), 0) }
        val titleSide = row(Gravity.CENTER_VERTICAL, back to size(dp(32f)), title to size(ClearLensKit.WRAP, start = 6f))
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 42
        }
        val seek = row(Gravity.CENTER_VERTICAL,
            text("12:34", 10f) to size(ClearLensKit.WRAP, ClearLensKit.WRAP),
            progress to size(0, dp(6f), 1f, 8f),
            text("29:50", 10f) to size(ClearLensKit.WRAP, ClearLensKit.WRAP, start = 8f)
        ).apply { setPadding(dp(13f), 0, dp(13f), 0) }
        val options = icon(R.drawable.ic_tune, 8f)
        val rows = listOf(
            row(Gravity.CENTER_VERTICAL, titleSide to size(0, weight = 1f), actions to size(ClearLensKit.WRAP, start = 8f)) to Gravity.TOP,
            row(Gravity.CENTER_VERTICAL, seek to size(0, weight = 1f), options to size(dp(32f), start = 7f)) to Gravity.BOTTOM
        ).map { (bar, gravity) ->
            LinearLayout(activity).apply {
                addView(View(activity), LinearLayout.LayoutParams(0, 1, 0f))
                addView(bar, LinearLayout.LayoutParams(0, ClearLensKit.MATCH, 1f))
                addView(View(activity), LinearLayout.LayoutParams(0, 1, 0f))
                frame.addView(this, FrameLayout.LayoutParams(ClearLensKit.MATCH, dp(32f), gravity).apply {
                    topMargin = dp(10f)
                    bottomMargin = dp(10f)
                })
            }
        }
        val side = listOf(R.drawable.ic_skip_prev, R.drawable.ic_replay_10, R.drawable.ic_forward_10, R.drawable.ic_skip_next).map { icon(it, 8f) }
        val play = icon(R.drawable.ic_play, 15f)
        frame.addView(row(Gravity.CENTER,
            side[0] to size(dp(34f), dp(34f)), side[1] to size(dp(34f), dp(34f), start = 13f),
            play to size(dp(56f), dp(56f), start = 13f),
            side[2] to size(dp(34f), dp(34f), start = 13f), side[3] to size(dp(34f), dp(34f), start = 13f)
        ), FrameLayout.LayoutParams(ClearLensKit.WRAP, ClearLensKit.WRAP, Gravity.CENTER))

        frame.restyle = {
            val look = palette()
            val width = prefs.playerSeekWidthPct.coerceIn(50, 100) / 100f
            val h = dp((prefs.playerBottomBarHeightDp.coerceIn(40, 120) * 0.34f).coerceAtLeast(26f))
            rows.forEach { row ->
                row.layoutParams = row.layoutParams.apply { height = h }
                for (i in 0..2) row.getChildAt(i).let { child ->
                    child.layoutParams = (child.layoutParams as LinearLayout.LayoutParams).apply { weight = if (i == 1) width else (1f - width) / 2f }
                }
            }
            listOf(back, options).forEach { it.layoutParams = it.layoutParams.apply { this.width = h } }
            (listOf(back, title, actions, seek, options) + side).forEach {
                it.background = playerGlass(it, cover)
                it.clipToOutline = true
            }
            // The preview buttons are about two thirds of their real size.
            listOf(side[1] to prefs.playerSideGapDp, play to prefs.playerPlayGapDp, side[2] to prefs.playerPlayGapDp, side[3] to prefs.playerSideGapDp).forEach { (view, gap) ->
                view.layoutParams = (view.layoutParams as LinearLayout.LayoutParams).apply { marginStart = dp(gap.coerceAtMost(30) * 0.66f) }
            }
            play.background = ClearLensKit.accentPlay(playerGlass(play, cover), look.primary, dp(5.5f))
            val thickness = prefs.progressThicknessDp
            progress.layoutParams = progress.layoutParams.apply { height = dp(thickness.toFloat()).coerceAtLeast(3) }
            progress.progressDrawable = ThemeEngine.createProgressDrawable(density, thickness, look.primary, Color.argb(72, 255, 255, 255))
        }
        frame.restyle()
        return frame
    }

    private fun classicPlayer(): PreviewFrame {
        val frame = PreviewFrame(activity, dp(172f))
        val cover = cover(frame)
        fun text(label: String, size: Float) = ClearLensKit.label(activity, size, bold = true).apply { text = label }
        val titleBar = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), 0, dp(14f), 0)
            addView(text("‹", 18f), LinearLayout.LayoutParams(dp(16f), ClearLensKit.WRAP))
            addView(text(ClearLensKit.cleanTitle(firstVideo().title), 11.5f), LinearLayout.LayoutParams(0, ClearLensKit.WRAP, 1f))
        }
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 42
        }
        val seekBar = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), 0, dp(14f), 0)
            addView(text("12:34", 10f))
            addView(progress, LinearLayout.LayoutParams(0, dp(6f), 1f).apply { marginStart = dp(9f); marginEnd = dp(9f) })
            addView(text("29:50", 10f))
        }
        val play = ImageView(activity).apply {
            setImageResource(R.drawable.ic_theme_play)
            setColorFilter(Color.WHITE)
            setPadding(dp(11f), dp(11f), dp(11f), dp(11f))
        }
        val rows = listOf(titleBar to Gravity.TOP, seekBar to Gravity.BOTTOM).map { (bar, gravity) ->
            // Side spacers take up what the bar's width setting leaves free.
            val row = LinearLayout(activity).apply {
                addView(View(activity), LinearLayout.LayoutParams(0, 1, 0f))
                addView(bar, LinearLayout.LayoutParams(0, ClearLensKit.MATCH, 1f))
                addView(View(activity), LinearLayout.LayoutParams(0, 1, 0f))
            }
            frame.addView(row, FrameLayout.LayoutParams(ClearLensKit.MATCH, dp(40f), gravity).apply {
                topMargin = dp(8f)
                bottomMargin = dp(8f)
            })
            row
        }
        frame.addView(play, FrameLayout.LayoutParams(dp(44f), dp(44f), Gravity.CENTER))
        frame.restyle = {
            val look = palette()
            val width = prefs.playerSeekWidthPct.coerceIn(50, 100) / 100f
            rows.forEach { row ->
                row.layoutParams = row.layoutParams.apply { height = dp(prefs.playerBottomBarHeightDp.coerceIn(40, 120) * 0.45f) }
                for (i in 0..2) {
                    val child = row.getChildAt(i)
                    child.layoutParams = (child.layoutParams as LinearLayout.LayoutParams).apply { weight = if (i == 1) width else (1f - width) / 2f }
                }
            }
            val glass = prefs.playerLiquidGlassActive
            listOf(titleBar, seekBar, play).forEach { part ->
                part.background = if (glass) playerGlass(part, cover) else GradientDrawable().apply {
                    cornerRadius = 22f * density
                    setColor(Color.argb((prefs.playerUiOpacity / 100f * 215f).toInt(), 18, 20, 26))
                    setStroke(1, Color.argb(60, 255, 255, 255))
                }
                part.clipToOutline = true
            }
            val thickness = prefs.progressThicknessDp
            progress.layoutParams = progress.layoutParams.apply { height = dp(thickness.toFloat()).coerceAtLeast(3) }
            progress.progressDrawable = ThemeEngine.createProgressDrawable(density, thickness, look.primary, Color.argb(72, 255, 255, 255))
        }
        frame.restyle()
        return frame
    }

    private fun playerGlass(target: View, source: View) = FrostedGlassBackdropDrawable(
        targetView = target,
        backdropSourceProvider = { source },
        cornerRadiusPx = 99f * density,
        tintTop = Color.argb(24, 255, 255, 255),
        tintBottom = Color.argb(70, 10, 13, 20),
        strokeColor = Color.argb(150, 255, 255, 255),
        strokeWidthPx = 1.2f * density,
        fallbackBgColor = Color.parseColor("#14161E"),
        liquidGlass = true,
        glassIntensity = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f,
        glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f,
        clearShade = 0.30f
    )

    /** A popup menu over a video frame, with the popup's own opacity and blur. */
    fun popup(): PreviewFrame {
        val frame = PreviewFrame(activity, dp(150f))
        val cover = cover(frame)
        frame.addView(View(activity).apply { setBackgroundColor(Color.argb(70, 0, 0, 0)) }, FrameLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.MATCH))
        val labels = listOf("Popup menu", "Play from start", "Share").mapIndexed { i, label ->
            ClearLensKit.label(activity, if (i == 0) 14f else 12.5f, bold = i == 0).apply {
                text = label
                setPadding(0, if (i == 0) 0 else dp(11f), 0, 0)
            }
        }
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
            labels.forEach { addView(it) }
        }
        frame.addView(card, FrameLayout.LayoutParams(dp(216f), ClearLensKit.WRAP, Gravity.CENTER))
        frame.restyle = {
            val look = palette()
            if (look.isFluid || prefs.clearLensEnabled) {
                card.background = ThemeEngine.frostedGradientDrawable(activity, look, 24f, elevated = true, opacityPct = ThemeEngine.popupOpacity(activity, prefs))
            } else {
                ThemeEngine.applyCardSurface(card, look, cornerDp = 24f, elevated = true, clickableRipple = false)
            }
            labels.forEachIndexed { i, tv -> tv.setTextColor(if (i == 0) look.textPrimary else look.textSecondary) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val r = ThemeEngine.popupBlurRadius(prefs).toFloat()
                cover.setRenderEffect(if (r > 0f) RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP) else null)
            }
        }
        frame.restyle()
        return frame
    }

    /** Sample text and icon that follow the font and size sliders before the screen reloads. */
    inner class FontPreview : LinearLayout(activity), LivePreview {
        private val icon = ImageView(activity).apply {
            setImageResource(R.drawable.ic_theme_play)
            setColorFilter(Color.WHITE)
        }
        private val title = ClearLensKit.label(activity, 16f, bold = true).apply { text = ClearLensKit.cleanTitle(firstVideo().title) }
        private val sub = ClearLensKit.label(activity, 12.5f).apply { text = "Aa Bb Cc 123 · 1080p · 24 min left" }
        private var fontPct = prefs.appDpiScale * 100f
        private var displayPct = prefs.appDisplayDensityScale * 100f

        init {
            gravity = Gravity.CENTER_VERTICAL
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(icon)
            addView(LinearLayout(activity).apply {
                orientation = VERTICAL
                addView(title)
                addView(sub, LayoutParams(ClearLensKit.WRAP, ClearLensKit.WRAP).apply { topMargin = dp(5f) })
            }, LayoutParams(0, ClearLensKit.WRAP, 1f))
            refresh()
        }

        fun show(font: Int? = null, display: Int? = null) {
            font?.let { fontPct = it.toFloat() }
            display?.let { displayPct = it.toFloat() }
            refresh()
        }

        override fun refresh() {
            val look = palette()
            // This screen already uses the saved sizes, so only the difference is applied here.
            val size = displayPct / (prefs.appDisplayDensityScale * 100f).coerceIn(50f, 135f)
            val text = size * fontPct / (prefs.appDpiScale * 100f).coerceIn(30f, 135f)
            background = ClearLensKit.rounded(18f * density * size, look.background)
            val pad = dp(14f * size)
            setPadding(pad, pad, pad, pad)
            icon.background = ClearLensKit.rounded(13f * density * size, look.primary)
            icon.setPadding(dp(11f * size), dp(11f * size), dp(11f * size), dp(11f * size))
            icon.layoutParams = LayoutParams(dp(46f * size), dp(46f * size)).apply { marginEnd = dp(12f * size) }
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * text)
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f * text)
            title.setTextColor(look.textPrimary)
            sub.setTextColor(look.textSecondary)
        }
    }

    private fun firstVideo(): VideoItem = videos().firstOrNull { it.durationMs > 0L } ?: PreviewLibrary.sampleVideos[0]

    /** Puts a frame of the user's own video, or a coloured backdrop, behind a preview. */
    private fun cover(frame: PreviewFrame): ImageView {
        val image = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2A5B8C"), Color.parseColor("#7A4B8E"), Color.parseColor("#D9774A"))
            )
        }
        frame.addView(image, FrameLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.MATCH))
        val video = firstVideo()
        if (video.uriString.isNotEmpty()) activity.lifecycleScope.launch {
            MediaScanner.loadThumbnail(activity, video)?.let {
                image.setImageBitmap(it)
                frame.restyle()
            }
        }
        return image
    }
}
