package com.sauravultra.ultramx.ui

import android.content.Context
import android.graphics.Bitmap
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
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.theme.ClearLensArt
import com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import com.sauravultra.ultramx.ui.ClearLensKit.MATCH
import com.sauravultra.ultramx.ui.ClearLensKit.WRAP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a folder card can do. */
class FolderCardActions(
    val open: (VideoFolder) -> Unit,
    val play: (VideoFolder) -> Unit,
    val playVideo: (VideoFolder, VideoItem) -> Unit,
    val menu: (VideoFolder, View) -> Unit,
    val collapseChanged: () -> Unit
)

abstract class ClearFolderVH(
    protected val card: FrameLayout,
    protected val prefs: PreferencesManager,
    private val actions: FolderCardActions
) : RecyclerView.ViewHolder(card) {
    protected val context: Context = card.context
    protected val d = context.resources.displayMetrics.density
    private val jobs = mutableListOf<Job>()

    protected val name = ClearLensKit.label(context, 22f, bold = true)
    protected val newDot = View(context)
    protected val nameRow = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(name, LinearLayout.LayoutParams(WRAP, WRAP, 1f))
        addView(newDot, LinearLayout.LayoutParams(px(8f), px(8f)).apply { marginStart = px(7f) })
    }

    protected var accent = Color.WHITE
        private set
    protected lateinit var look: ThemePalette
        private set

    protected fun px(dp: Float) = (dp * d).toInt()

    init {
        ClearLensKit.keepDrawn(card)
    }

    protected abstract fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float)
    /** Null when a card has no menu button; holding the card opens the menu as well. */
    protected abstract val menuButton: View?

    fun bind(folder: VideoFolder, palette: ThemePalette) {
        jobs.forEach { it.cancel() }
        jobs.clear()
        val visible = folder.videos.filter { !it.title.startsWith(".trashed-") }
        val videos = visible.filter { it.durationMs > 0L }.ifEmpty { visible }
        val collapsed = prefs.isFolderCollapsed(folder.bucketId)
        accent = palette.primary
        look = palette
        name.text = folder.name
        newDot.background = ClearLensKit.oval(ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.28f))
        val hasNew = videos.any { !prefs.isWatched(it.uriString) }
        newDot.visibility = if (hasNew) View.VISIBLE else View.GONE
        show(folder, videos, collapsed, prefs.folderPillSizePct.coerceIn(70, 130) / 100f)
        card.contentDescription = "${folder.name}, ${countText(folder)}${if (hasNew) ", new videos" else ""}"
        card.setOnClickListener { actions.open(folder) }
        card.setOnLongClickListener { actions.menu(folder, it); true }
        menuButton?.let { button ->
            ClearLensKit.menuTaps(button, { actions.menu(folder, button) }) {
                prefs.setFolderCollapsed(folder.bucketId, !prefs.isFolderCollapsed(folder.bucketId))
                actions.collapseChanged()
            }
        }
        ThemeEngine.applyFontRecursively(card, prefs.appFontStyle)
    }

    protected fun play(folder: VideoFolder) = actions.play(folder)
    protected fun play(folder: VideoFolder, video: VideoItem) = actions.playVideo(folder, video)

    protected fun loadArt(video: VideoItem, onReady: (ClearLensArt) -> Unit) {
        jobs += CoroutineScope(Dispatchers.Main.immediate).launch { ClearLensArt.load(context, video)?.let(onReady) }
    }

    protected fun loadThumb(video: VideoItem, into: ImageView) = loadPicture(video) { into.setImageBitmap(it) }

    protected fun loadPicture(video: VideoItem, onReady: (Bitmap) -> Unit) {
        jobs += CoroutineScope(Dispatchers.Main.immediate).launch { MediaScanner.loadThumbnail(context, video)?.let(onReady) }
    }

    /** Live glass showing [source], which must not contain [target]. Plain frosted glass while Clear Lens is off. */
    protected fun glass(target: View, source: View, radiusDp: Float = 99f, shade: Float = 0.24f, softenDp: Float = 3f): FrostedGlassBackdropDrawable {
        val clear = prefs.clearLensEnabled
        return FrostedGlassBackdropDrawable(
            targetView = target,
            backdropSourceProvider = { source },
            cornerRadiusPx = radiusDp * d,
            tintTop = if (clear) Color.TRANSPARENT else Color.argb(70, 60, 66, 82),
            tintBottom = if (clear) Color.TRANSPARENT else Color.argb(130, 16, 20, 30),
            strokeColor = if (clear) Color.TRANSPARENT else Color.argb(150, 255, 255, 255),
            strokeWidthPx = if (clear) 0f else d,
            fallbackBgColor = Color.parseColor("#3A4152"),
            liquidGlass = clear,
            glassIntensity = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f,
            glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f,
            clearShade = shade,
            clearSoftenDp = softenDp,
            clearStill = true
        )
    }

    protected fun countText(folder: VideoFolder) =
        if (folder.videos.size == 1) "1 video" else "${folder.videos.size} videos"

    protected fun quality(videos: List<VideoItem>): String? = when {
        videos.any { it.resolutionBadge == "4K" } -> "4K"
        videos.any { it.resolutionBadge == "2K" } -> "2K"
        videos.any { it.resolutionBadge == "1080p" } -> "1080p"
        videos.any { it.resolutionBadge == "720p" } -> "720p"
        else -> null
    }

    /** Edge brightness from the Card Border slider; 1 at its default. */
    protected fun edge() = (prefs.folderCardBorderAlpha.coerceIn(0, 220) / 136f)

    protected fun heightScale() = prefs.folderCardHeightDp.coerceIn(50, 200) / 126f

    protected companion object {
        fun shell(parent: ViewGroup, bottomDp: Float, radiusDp: Float) = FrameLayout(parent.context).apply {
            val d = resources.displayMetrics.density
            layoutParams = ViewGroup.MarginLayoutParams(MATCH, (112 * d).toInt()).apply {
                marginStart = (14 * d).toInt()
                marginEnd = (14 * d).toInt()
                bottomMargin = (bottomDp * d).toInt()
            }
            background = ClearLensKit.rounded(radiusDp * d, ClearLensKit.COVER_BASE)
            clipToOutline = true
            elevation = 3f * d
        }
    }
}

/** One large cover with the folder name on a glass plate, two more thumbnails and a play button. */
class CinemaFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) :
    ClearFolderVH(shell(parent, 14f, RADIUS), prefs, actions) {

    private val cover = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val fade = View(context)
    /** The picture as seen on the card. The plate bends this, so its text stays readable on bright pictures. */
    private val scene = FrameLayout(context).apply {
        addView(cover, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(fade, FrameLayout.LayoutParams(MATCH, MATCH))
    }
    private val meta = ClearLensKit.label(context, 12.5f, Color.argb(208, 255, 255, 255))
    private val stripBack = stripThumb()
    private val stripFront = stripThumb()
    private val strip = FrameLayout(context).apply {
        addView(stripBack, FrameLayout.LayoutParams(px(50f), px(34f)))
        addView(stripFront, FrameLayout.LayoutParams(px(50f), px(34f)).apply { marginStart = px(28f) })
    }
    private val playButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_play)
        setColorFilter(Color.WHITE)
        contentDescription = "Play folder"
        setPadding(px(14f), px(14f), px(14f), px(14f))
    }
    override val menuButton = ClearLensKit.menuIcon(context, Color.WHITE, 10f)
    private val plate = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(nameRow, LinearLayout.LayoutParams(WRAP, WRAP))
        addView(meta, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(3f) })
    }

    init {
        card.addView(scene, FrameLayout.LayoutParams(MATCH, MATCH))
        // The plate hugs its text; the holder takes the free width and stops long names there.
        val plateHolder = FrameLayout(context).apply { addView(plate, FrameLayout.LayoutParams(WRAP, WRAP)) }
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(plateHolder, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(strip, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = px(8f) })
            addView(playButton, LinearLayout.LayoutParams(px(52f), px(52f)).apply { marginStart = px(10f) })
        }
        card.addView(row, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply {
            setMargins(px(PLATE_GAP), 0, px(14f), px(PLATE_GAP))
        })
        card.addView(menuButton, FrameLayout.LayoutParams(px(40f), px(40f), Gravity.TOP or Gravity.END))
    }

    override fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float) {
        val h = if (collapsed) px(76f) else px(212f * heightScale()).coerceAtLeast(px(128f))
        card.layoutParams = card.layoutParams.apply { height = h }
        val padV = px(if (collapsed) 6f else 9f)
        plate.setPadding(px(14f), padV, px(14f), padV)
        (menuButton.layoutParams as FrameLayout.LayoutParams).apply {
            gravity = (if (collapsed) Gravity.CENTER_VERTICAL else Gravity.TOP) or Gravity.END
            topMargin = if (collapsed) 0 else px(12f)
            marginEnd = px(12f)
        }
        name.textSize = (if (collapsed) 18f else 23f) * textScale
        meta.textSize = 12.5f * textScale
        meta.text = listOfNotNull(countText(folder), MediaScanner.formatSize(folder.totalSizeBytes), quality(videos)).joinToString(" · ")
        playButton.visibility = if (collapsed || videos.isEmpty()) View.GONE else View.VISIBLE
        playButton.setOnClickListener { play(folder) }

        // The extra thumbnails give way when the name and details need the room.
        plate.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val cardWidth = card.width.takeIf { it > 0 } ?: (context.resources.displayMetrics.widthPixels - px(28f))
        val fits = plate.measuredWidth <= cardWidth - px(PLATE_GAP + 8f + 78f + 10f + 52f + 14f)
        strip.visibility = if (collapsed || videos.size < 3 || !fits) View.GONE else View.VISIBLE
        cover.setImageDrawable(null)
        stripBack.setImageDrawable(null)
        stripFront.setImageDrawable(null)
        paintFade(ClearLensKit.COVER_BASE, collapsed)
        playButton.background = ClearLensKit.accentPlay(glass(playButton, cover), accent, px(6f))
        menuButton.background = glass(menuButton, cover)
        plate.background = glass(plate, scene, RADIUS - PLATE_GAP, shade = 0.22f, softenDp = 4f)
        videos.firstOrNull()?.let { video ->
            loadArt(video) { art ->
                cover.setImageBitmap(art.image)
                paintFade(art.tint, collapsed)
                playButton.invalidate()
                plate.invalidate()
                (menuButton.background as? FrostedGlassBackdropDrawable)?.forceRefresh()
            }
        }
        if (strip.visibility == View.VISIBLE) {
            loadThumb(videos[1], stripBack)
            loadThumb(videos[2], stripFront)
        }
    }

    private fun paintFade(tint: Int, collapsed: Boolean) {
        card.setBackgroundTintList(android.content.res.ColorStateList.valueOf(tint))
        fade.background = if (collapsed) CoverFadeDrawable(tint, RADIUS * d, d, edge(), from = -0.9f, to = 1.15f)
        else CoverFadeDrawable(tint, RADIUS * d, d, edge(), from = 0.36f, to = 1f)
    }

    private fun stripThumb() = ClearLensKit.thumb(context, 9f).apply {
        foreground = ClearLensKit.rounded(9f * d, Color.TRANSPARENT).apply { setStroke(px(1.5f), Color.argb(165, 255, 255, 255)) }
    }

    private companion object {
        const val RADIUS = 28f
        const val PLATE_GAP = 10f
    }
}

/** Slim glass row with a fanned stack of thumbnails, coloured by the front one. */
class StackFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) :
    ClearFolderVH(shell(parent, 12f, RADIUS), prefs, actions) {

    private val wash = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    private val stack = FrameLayout(context)
    private val thumbs = List(3) { i ->
        ClearLensKit.thumb(context, 15f).apply {
            foreground = ClearLensKit.rounded(15f * d, Color.argb(i * 36, 0, 0, 0)).apply { setStroke(px(1f), Color.argb(90, 255, 255, 255)) }
            elevation = (3 - i) * d
        }
    }
    private val line1 = ClearLensKit.label(context, 12.5f, Color.argb(216, 255, 255, 255))
    private val line2 = ClearLensKit.label(context, 12.5f, Color.argb(165, 255, 255, 255))
    override val menuButton = ClearLensKit.menuIcon(context, Color.WHITE, 11f)

    init {
        card.addView(wash, FrameLayout.LayoutParams(MATCH, MATCH))
        thumbs.reversed().forEach { stack.addView(it, FrameLayout.LayoutParams(0, 0)) }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(nameRow, LinearLayout.LayoutParams(WRAP, WRAP))
            addView(line1, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(6f) })
            addView(line2, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(3f) })
        }
        card.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14f), 0, px(6f), 0)
            addView(stack, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = px(16f) })
            addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(menuButton, LinearLayout.LayoutParams(px(42f), px(42f)))
        }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    override fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float) {
        val h = if (collapsed) px(68f) else px(112f * heightScale()).coerceIn(px(84f), px(178f))
        card.layoutParams = card.layoutParams.apply { height = h }
        val frontH = h - px(if (collapsed) 20f else 28f)
        val frontW = (frontH * 4 / 3f).toInt()
        val shown = if (collapsed) 1 else videos.size.coerceIn(1, 3)
        thumbs.forEachIndexed { i, view ->
            view.visibility = if (i < shown) View.VISIBLE else View.GONE
            view.setImageDrawable(null)
            view.layoutParams = FrameLayout.LayoutParams(frontW, frontH - px(16f) * i, Gravity.CENTER_VERTICAL).apply {
                marginStart = px(19f) * i
            }
        }
        // Every row reserves the full stack width so names line up down the list.
        stack.minimumWidth = frontW + if (collapsed) 0 else px(38f)
        name.textSize = (if (collapsed) 16f else 18f) * textScale
        line1.textSize = 12.5f * textScale
        line2.textSize = 12.5f * textScale
        val details = listOfNotNull(MediaScanner.formatSize(folder.totalSizeBytes), quality(videos))
        line1.text = if (collapsed) (listOf(countText(folder)) + details).joinToString(" · ") else countText(folder)
        line2.text = details.joinToString(" · ")
        line2.visibility = if (collapsed) View.GONE else View.VISIBLE

        wash.setImageDrawable(null)
        wash.foreground = CoverFadeDrawable(Color.TRANSPARENT, RADIUS * d, d, edge() * 0.85f)
        videos.take(shown).forEachIndexed { i, video ->
            if (i == 0) loadArt(video) { art ->
                wash.setImageBitmap(art.soft)
                thumbs[0].setImageBitmap(art.image)
            } else loadThumb(video, thumbs[i])
        }
    }

    private companion object {
        const val RADIUS = 26f
    }
}
