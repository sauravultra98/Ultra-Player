package com.sauravultra.ultramx.ui

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Clear Lens folder card: an edge-to-edge thumbnail mosaic with one floating glass bar. */
class ModernFolderVH(
    parent: ViewGroup,
    private val prefs: PreferencesManager,
    private val onClick: (VideoFolder) -> Unit,
    private val onMenu: (VideoFolder, View) -> Unit,
    private val onCollapseChanged: () -> Unit
) : RecyclerView.ViewHolder(FrameLayout(parent.context)) {

    private val card = itemView as FrameLayout
    private val context = parent.context
    private val d = context.resources.displayMetrics.density
    private val mosaic = LinearLayout(context)
    private val sideColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val hero = thumb()
    private val sideTop = thumb()
    private val sideBottom = thumb()
    private val moreCount = label(15f, bold = true).apply {
        gravity = Gravity.CENTER
        setShadowLayer(6f * d, 0f, 0f, Color.BLACK)
    }
    private val newBadge = label(9.5f, bold = true).apply {
        text = "NEW"
        setPadding(px(9f), px(4f), px(9f), px(4f))
    }
    private val bar = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private val name = label(16f, bold = true)
    private val meta = label(11.5f, bold = false).apply { setTextColor(Color.argb(222, 255, 255, 255)) }
    private val more = ImageView(context).apply {
        setImageResource(R.drawable.ic_more)
        setColorFilter(Color.WHITE)
        contentDescription = "Folder menu"
        setPadding(px(9f), px(9f), px(9f), px(9f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(38, 255, 255, 255))
        }
    }
    private val sideBottomBox = FrameLayout(context)
    private val jobs = mutableListOf<Job>()
    private var pendingMenu: Runnable? = null
    private var taps = 0
    private var lastTapMs = 0L

    init {
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        card.layoutParams = ViewGroup.MarginLayoutParams(match, px(190f)).apply {
            marginStart = px(10f)
            marginEnd = px(10f)
            bottomMargin = px(14f)
        }
        card.clipToOutline = true
        card.elevation = 4f * d
        card.background = GradientDrawable().apply {
            cornerRadius = CORNER_DP * d
            setColor(Color.parseColor("#14171E"))
        }

        mosaic.addView(hero, LinearLayout.LayoutParams(0, match, 1.75f))
        mosaic.addView(sideColumn, LinearLayout.LayoutParams(0, match, 1f).apply { marginStart = px(2f) })
        sideColumn.addView(sideTop, LinearLayout.LayoutParams(match, 0))
        sideColumn.addView(sideBottomBox, LinearLayout.LayoutParams(match, 0, 1f).apply { topMargin = px(2f) })
        sideBottomBox.addView(sideBottom, FrameLayout.LayoutParams(match, match))
        sideBottomBox.addView(moreCount, FrameLayout.LayoutParams(match, match, Gravity.TOP))
        card.addView(mosaic, FrameLayout.LayoutParams(match, match))
        card.addView(newBadge, FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.START).apply {
            topMargin = px(12f)
            marginStart = px(12f)
        })

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(name)
            addView(meta)
        }
        bar.setPadding(px(16f), 0, px(9f), 0)
        bar.addView(texts, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginEnd = px(8f) })
        bar.addView(more, LinearLayout.LayoutParams(px(38f), px(38f)))
        // The bar is a sibling of the mosaic: glass must never sit inside the view it looks through.
        card.addView(bar, FrameLayout.LayoutParams(match, px(56f), Gravity.BOTTOM).apply {
            setMargins(px(BAR_INSET_DP), 0, px(BAR_INSET_DP), px(BAR_INSET_DP))
        })
    }

    fun bind(folder: VideoFolder, palette: ThemePalette) {
        jobs.forEach { it.cancel() }
        jobs.clear()
        pendingMenu?.let { more.removeCallbacks(it) }
        taps = 0

        val shown = folder.videos.filter { !it.title.startsWith(".trashed-") }
        val videos = shown.filter { it.durationMs > 0L }.ifEmpty { shown }
        val collapsed = prefs.isFolderCollapsed(folder.bucketId)
        val textScale = prefs.folderPillSizePct.coerceIn(70, 130) / 100f
        val barH = px((40f + prefs.folderFrostHeightDp.coerceIn(2, 32) * 2f) * textScale.coerceAtLeast(0.85f))
        val barSpace = barH + px(BAR_INSET_DP)
        val cardH = if (collapsed) {
            barSpace + px(BAR_INSET_DP)
        } else {
            px(190f * prefs.folderCardHeightDp / 126f).coerceAtLeast(barSpace + px(56f))
        }
        card.layoutParams = card.layoutParams.apply { height = cardH }
        bar.layoutParams = bar.layoutParams.apply { height = barH }

        val borderA = prefs.folderCardBorderAlpha.coerceIn(0, 220)
        card.foreground = GradientDrawable().apply {
            cornerRadius = CORNER_DP * d
            setColor(Color.TRANSPARENT)
            if (borderA > 0) setStroke(px(1f).coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, borderA / 3))
        }

        val glass = FrostedGlassBackdropDrawable(
            targetView = bar,
            backdropSourceProvider = { mosaic },
            cornerRadiusPx = (prefs.folderFooterRadiusDp.coerceIn(0, 32) + 3) * d,
            tintTop = Color.TRANSPARENT,
            tintBottom = Color.TRANSPARENT,
            strokeColor = Color.TRANSPARENT,
            strokeWidthPx = 0f,
            fallbackBgColor = Color.parseColor("#14171E"),
            liquidGlass = true,
            glassIntensity = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f,
            glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f,
            clearShade = 0.42f,
            clearSoftenDp = 3f
        )
        bar.background = glass

        // Extra tiles split the area above the bar evenly; the lower one runs on underneath the glass.
        val tiles = if (collapsed) 1 else videos.size.coerceIn(1, 3)
        val visibleHalf = (cardH - barSpace - px(2f)) / 2
        sideColumn.visibility = if (tiles > 1) View.VISIBLE else View.GONE
        sideBottomBox.visibility = if (tiles > 2) View.VISIBLE else View.GONE
        sideTop.layoutParams = sideTop.layoutParams.apply {
            height = if (tiles > 2) visibleHalf else ViewGroup.LayoutParams.MATCH_PARENT
        }
        val extra = videos.size - 3
        moreCount.visibility = if (tiles > 2 && extra > 0) View.VISIBLE else View.GONE
        moreCount.text = "+$extra"
        moreCount.setBackgroundColor(Color.TRANSPARENT)
        moreCount.layoutParams = moreCount.layoutParams.apply { height = visibleHalf }
        sideBottom.setColorFilter(if (tiles > 2 && extra > 0) Color.argb(120, 0, 0, 0) else Color.TRANSPARENT)

        listOf(hero, sideTop, sideBottom).forEachIndexed { i, view ->
            view.setImageDrawable(null)
            val video = videos.getOrNull(i) ?: return@forEachIndexed
            if (i >= tiles) return@forEachIndexed
            jobs += CoroutineScope(Dispatchers.Main).launch {
                MediaScanner.loadThumbnail(context, video)?.let {
                    view.setImageBitmap(it)
                    glass.forceRefresh()
                }
            }
        }

        name.text = folder.name
        name.textSize = 16f * textScale
        val quality = when {
            videos.any { it.resolutionBadge.contains("4K", true) || it.resolutionBadge.contains("2160") } -> "4K"
            videos.any { it.resolutionBadge.contains("1080") } -> "1080p"
            videos.any { it.resolutionBadge.contains("720") } -> "720p"
            else -> null
        }
        val count = folder.videos.size
        meta.text = listOfNotNull(
            if (count == 1) "1 video" else "$count videos",
            MediaScanner.formatSize(folder.totalSizeBytes),
            quality
        ).joinToString(" · ")
        meta.textSize = 11.5f * textScale

        newBadge.visibility = if (!collapsed && videos.any { !prefs.isWatched(it.uriString) }) View.VISIBLE else View.GONE
        newBadge.background = GradientDrawable().apply {
            cornerRadius = 99f * d
            setColor(palette.primary)
        }

        card.setOnClickListener { onClick(folder) }
        card.setOnLongClickListener { onMenu(folder, it); true }
        more.setOnClickListener { onMoreTap(folder) }
        ThemeEngine.applyFontRecursively(card, prefs.appFontStyle)
    }

    /** One tap opens the folder menu; three quick taps collapse or expand the card, as on the other folder cards. */
    private fun onMoreTap(folder: VideoFolder) {
        val now = SystemClock.uptimeMillis()
        taps = if (now - lastTapMs < 450L) taps + 1 else 1
        lastTapMs = now
        pendingMenu?.let { more.removeCallbacks(it) }
        if (taps >= 3) {
            taps = 0
            more.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            prefs.setFolderCollapsed(folder.bucketId, !prefs.isFolderCollapsed(folder.bucketId))
            onCollapseChanged()
            return
        }
        val open = Runnable {
            if (taps == 1) onMenu(folder, more)
            taps = 0
        }
        pendingMenu = open
        more.postDelayed(open, 340L)
    }

    private fun px(dp: Float) = (dp * d).toInt()

    private fun thumb() = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        setBackgroundColor(Color.parseColor("#20242E"))
    }

    private fun label(sizeSp: Float, bold: Boolean) = TextView(context).apply {
        textSize = sizeSp
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setTextColor(Color.WHITE)
        if (bold) setTypeface(null, Typeface.BOLD)
        if (!bold) setPadding(0, (3 * d).toInt(), 0, 0)
    }

    private companion object {
        const val CORNER_DP = 26f
        const val BAR_INSET_DP = 8f
    }
}
