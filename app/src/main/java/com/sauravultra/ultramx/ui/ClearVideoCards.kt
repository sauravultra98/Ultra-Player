package com.sauravultra.ultramx.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.theme.ClearLensArt
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import com.sauravultra.ultramx.ui.ClearLensKit.MATCH
import com.sauravultra.ultramx.ui.ClearLensKit.WRAP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a Clear Lens video card can do. */
class VideoCardActions(
    val open: (VideoItem) -> Unit,
    val select: (VideoItem) -> Unit,
    val menu: (VideoItem, View) -> Unit,
    val collapseChanged: () -> Unit
)

/** Selection state of a video card. */
class CardSelection(val selecting: Boolean, val selected: Boolean)

private fun selectionFrame(radius: Float, density: Float, accent: Int, selected: Boolean) =
    if (!selected) null else ClearLensKit.rounded(radius, ColorUtils.setAlphaComponent(accent, 70)).apply {
        setStroke((3f * density).toInt(), accent)
    }

private fun accentOnDark(palette: ThemePalette) = ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.28f)

/** List row: thumbnail on the left, cleaned-up title and details beside it, nothing covering the picture. */
class ClearVideoRowVH(
    parent: ViewGroup,
    private val prefs: PreferencesManager,
    private val scope: CoroutineScope,
    private val actions: VideoCardActions
) : RecyclerView.ViewHolder(LinearLayout(parent.context)) {

    private val row = itemView as LinearLayout
    private val context: Context = parent.context
    private val d = context.resources.displayMetrics.density
    private val picture = ClearLensKit.thumb(context, 18f)
    private val duration = ClearLensKit.label(context, 10.5f, bold = true).apply {
        setPadding(px(7f), px(3f), px(7f), px(4f))
        background = ClearLensKit.rounded(9f * d, Color.argb(172, 0, 0, 0))
    }
    private val progress = ThinProgress(context)
    private val frame = FrameLayout(context)
    private val title = ClearLensKit.label(context, 15f, bold = true).apply { setLineSpacing(2f * d, 1f) }
    private val newDot = View(context)
    private val meta = ClearLensKit.label(context, 12.5f)
    private val more = ClearLensKit.menuIcon(context, Color.WHITE, 11f)
    private var artJob: Job? = null
    private var fpsJob: Job? = null

    init {
        ClearLensKit.keepDrawn(itemView)
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutParams = ViewGroup.MarginLayoutParams(MATCH, WRAP).apply {
            marginStart = px(14f)
            marginEnd = px(6f)
            bottomMargin = px(12f)
        }
        frame.addView(picture, FrameLayout.LayoutParams(MATCH, MATCH))
        frame.addView(duration, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply { marginEnd = px(7f) })
        frame.addView(progress, FrameLayout.LayoutParams(MATCH, px(3f), Gravity.BOTTOM).apply { setMargins(px(9f), 0, px(9f), px(6f)) })
        row.addView(frame, LinearLayout.LayoutParams(px(150f), px(88f)).apply { marginEnd = px(13f) })
        row.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(newDot, LinearLayout.LayoutParams(px(7f), px(7f)).apply { marginEnd = px(6f) })
                addView(meta)
            }, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(6f) })
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        row.addView(more, LinearLayout.LayoutParams(px(42f), px(42f)))
    }

    fun bind(video: VideoItem, palette: ThemePalette, playlistCount: Int, selection: CardSelection, sizeBytes: Long = video.sizeBytes) {
        artJob?.cancel()
        fpsJob?.cancel()
        val collapsed = prefs.isVideoCollapsed(video.uriString)
        val heightScale = prefs.videoCardHeightPct.coerceIn(60, 140) / 100f
        val textScale = prefs.videoPillSizePct.coerceIn(70, 130) / 100f
        val h = if (collapsed) px(52f) else px(88f * heightScale)
        val w = (if (collapsed) h * 16 / 9f else h * 1.7f).coerceAtMost(context.resources.displayMetrics.widthPixels * 0.5f).toInt()
        frame.layoutParams = frame.layoutParams.apply {
            width = w
            height = h
        }

        val saved = prefs.getSavedPosition(video.uriString)
        val started = playlistCount < 2 && saved > 1500L && video.durationMs > 0L
        val watched = prefs.isWatched(video.uriString)
        progress.visibility = if (started) View.VISIBLE else View.GONE
        if (started) progress.set(saved.toFloat() / video.durationMs, accentOnDark(palette))
        duration.visibility = if (collapsed) View.GONE else View.VISIBLE
        duration.text = if (playlistCount > 1) "$playlistCount videos" else MediaScanner.formatDuration(video.durationMs)
        (duration.layoutParams as FrameLayout.LayoutParams).bottomMargin = px(if (started) 13f else 7f)

        title.text = ClearLensKit.cleanTitle(video.title)
        title.textSize = 15f * textScale
        title.maxLines = if (collapsed) 1 else 2
        title.setTextColor(palette.textPrimary)
        meta.setTextColor(palette.textSecondary)
        meta.textSize = 12.5f * textScale
        fun details(fps: Int) = if (playlistCount > 1) "Playlist · ${MediaScanner.formatSize(sizeBytes)}" else listOfNotNull(
            video.resolutionBadge,
            if (fps > 0) "${fps}fps" else null,
            MediaScanner.formatSize(video.sizeBytes).takeIf { prefs.showVideoProMeta },
            "Watched".takeIf { watched && !started }
        ).joinToString(" · ")
        meta.text = details(0)
        if (prefs.showVideoProMeta && playlistCount < 2) {
            fpsJob = scope.launch(Dispatchers.Main) { meta.text = details(MediaScanner.loadVideoFps(context, video)) }
        }
        newDot.visibility = if (watched || started) View.GONE else View.VISIBLE
        newDot.background = ClearLensKit.oval(if (palette.isDark) accentOnDark(palette) else palette.primary)
        more.setColorFilter(palette.textSecondary)

        picture.setImageDrawable(null)
        val outline = prefs.videoCardBorderAlpha.coerceIn(0, 220)
        picture.foreground = selectionFrame(18f * d, d, palette.primary, selection.selected)
            ?: ClearLensKit.rounded(18f * d, Color.TRANSPARENT).apply { if (outline > 0) setStroke(px(1f), Color.argb(outline / 2, 255, 255, 255)) }
        artJob = scope.launch(Dispatchers.Main) {
            MediaScanner.loadThumbnail(context, video)?.let { picture.setImageBitmap(it) }
        }

        row.alpha = if (selection.selecting && !selection.selected) 0.58f else 1f
        row.setOnClickListener { if (selection.selecting) actions.select(video) else actions.open(video) }
        row.setOnLongClickListener { actions.select(video); true }
        ClearLensKit.menuTaps(more, { actions.menu(video, more) }) {
            prefs.setVideoCollapsed(video.uriString, !collapsed)
            actions.collapseChanged()
        }
        ThemeEngine.applyFontRecursively(row, prefs.appFontStyle)
    }

    private fun px(dp: Float) = (dp * d).toInt()
}

/** "Continue watching" cover shown above the list, followed by the list heading. */
class ClearVideoHeroVH(
    parent: ViewGroup,
    private val prefs: PreferencesManager,
    private val scope: CoroutineScope,
    private val actions: VideoCardActions
) : RecyclerView.ViewHolder(LinearLayout(parent.context)) {

    private val root = itemView as LinearLayout
    private val context: Context = parent.context
    private val d = context.resources.displayMetrics.density
    private val card = FrameLayout(context).apply {
        background = ClearLensKit.rounded(RADIUS * d, ClearLensKit.COVER_BASE)
        clipToOutline = true
        elevation = 3f * d
    }
    private val cover = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val fade = View(context)
    private val chip = ClearLensKit.label(context, 11.5f, bold = true).apply {
        text = "Continue watching"
        setPadding(px(12f), px(7f), px(12f), px(8f))
        background = ClearLensKit.rounded(99f * d, Color.argb(120, 12, 15, 24)).apply { setStroke(px(1f), Color.argb(90, 255, 255, 255)) }
    }
    private val title = ClearLensKit.label(context, 20f, bold = true).apply { maxLines = 2 }
    private val meta = ClearLensKit.label(context, 12.5f, Color.argb(208, 255, 255, 255))
    private val resume = ClearLensKit.label(context, 14f, bold = true).apply {
        text = "Resume"
        gravity = Gravity.CENTER
        setPadding(px(12f), 0, px(18f), 0)
        val icon = androidx.appcompat.content.res.AppCompatResources.getDrawable(context, R.drawable.ic_play)?.mutate()
        icon?.setTint(Color.WHITE)
        icon?.setBounds(0, 0, px(21f), px(21f))
        setCompoundDrawablesRelative(icon, null, null, null)
        compoundDrawablePadding = px(3f)
    }
    private val progress = ThinProgress(context)
    private val more = ClearLensKit.menuIcon(context, Color.WHITE, 10f).apply {
        background = ClearLensKit.oval(Color.argb(110, 12, 15, 24))
    }
    private val heading = ClearLensKit.label(context, 18f, bold = true).apply { text = "All videos" }
    private val order = ClearLensKit.label(context, 13f)
    private var artJob: Job? = null

    init {
        ClearLensKit.keepDrawn(itemView)
        root.orientation = LinearLayout.VERTICAL
        root.layoutParams = ViewGroup.MarginLayoutParams(MATCH, WRAP).apply {
            marginStart = px(14f)
            marginEnd = px(14f)
        }
        card.addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
        card.addView(fade, FrameLayout.LayoutParams(MATCH, MATCH))
        card.addView(chip, FrameLayout.LayoutParams(WRAP, WRAP).apply { setMargins(px(14f), px(14f), 0, 0) })
        card.addView(more, FrameLayout.LayoutParams(px(40f), px(40f), Gravity.TOP or Gravity.END).apply { setMargins(0, px(12f), px(12f), 0) })
        card.addView(LinearLayout(context).apply {
            gravity = Gravity.BOTTOM
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(meta, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(5f) })
            }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = px(12f) })
            addView(resume, LinearLayout.LayoutParams(WRAP, px(42f)))
        }, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(px(18f), 0, px(14f), px(27f)) })
        card.addView(progress, FrameLayout.LayoutParams(MATCH, px(4f), Gravity.BOTTOM).apply { setMargins(px(18f), 0, px(18f), px(13f)) })
        root.addView(card, LinearLayout.LayoutParams(MATCH, px(206f)))
        root.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(4f), px(18f), px(4f), px(12f))
            addView(heading, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(order)
        })
    }

    fun bind(video: VideoItem, palette: ThemePalette, selection: CardSelection) {
        artJob?.cancel()
        val textScale = prefs.videoPillSizePct.coerceIn(70, 130) / 100f
        card.layoutParams = card.layoutParams.apply { height = px(206f * prefs.videoCardHeightPct.coerceIn(60, 140) / 100f).coerceAtLeast(px(150f)) }
        val saved = prefs.getSavedPosition(video.uriString)
        title.text = ClearLensKit.cleanTitle(video.title)
        title.textSize = 20f * textScale
        meta.textSize = 12.5f * textScale
        meta.text = listOf(timeLeft(video.durationMs - saved), video.resolutionBadge, MediaScanner.formatSize(video.sizeBytes)).joinToString(" · ")
        progress.set(if (video.durationMs > 0L) saved.toFloat() / video.durationMs else 0f, accentOnDark(palette))
        resume.background = ClearLensKit.rounded(99f * d, palette.primary).apply { setStroke(px(1f), Color.argb(95, 255, 255, 255)) }
        heading.setTextColor(palette.textPrimary)
        order.setTextColor(palette.textSecondary)
        order.text = prefs.sortOrder.label

        cover.setImageDrawable(null)
        paintFade(ClearLensKit.COVER_BASE)
        artJob = scope.launch(Dispatchers.Main) {
            ClearLensArt.load(context, video)?.let {
                cover.setImageBitmap(it.image)
                paintFade(it.tint)
            }
        }
        card.foreground = selectionFrame(RADIUS * d, d, palette.primary, selection.selected)
        root.alpha = if (selection.selecting && !selection.selected) 0.58f else 1f
        val open = View.OnClickListener { if (selection.selecting) actions.select(video) else actions.open(video) }
        card.setOnClickListener(open)
        resume.setOnClickListener(open)
        card.setOnLongClickListener { actions.select(video); true }
        more.setOnClickListener { actions.menu(video, more) }
        ThemeEngine.applyFontRecursively(root, prefs.appFontStyle)
    }

    private fun paintFade(tint: Int) {
        fade.background = CoverFadeDrawable(tint, RADIUS * d, d, prefs.videoCardBorderAlpha.coerceIn(0, 220) / 112f, from = 0.36f, to = 1f)
    }

    private fun timeLeft(ms: Long): String {
        val minutes = (ms / 60_000L).toInt()
        return when {
            minutes < 1 -> "Under a minute left"
            minutes < 60 -> "$minutes min left"
            else -> "${minutes / 60} h ${minutes % 60} min left"
        }
    }

    private fun px(dp: Float) = (dp * d).toInt()

    private companion object {
        const val RADIUS = 28f
    }
}
