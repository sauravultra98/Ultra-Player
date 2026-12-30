package com.sauravultra.ultramx.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.graphics.ColorUtils
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.theme.ClearLensArt
import com.sauravultra.ultramx.ui.ClearLensKit.MATCH
import com.sauravultra.ultramx.ui.ClearLensKit.WRAP
import kotlin.math.abs

/** Room around the glass folder inside its view, so the soft shadow is not cut off. */
private const val SIDE = 6f
private const val TOP = 1f
private const val BOTTOM = 12f

/** Cards that show three of a folder's videos at once. They work with Clear Lens on or off. */
abstract class TrioFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) :
    ClearFolderVH(plainShell(parent), prefs, actions) {

    override val menuButton: View? = null
    protected val ink get() = if (look.isDark) Color.WHITE else Color.parseColor("#141A2B")
    protected val quietInk get() = ColorUtils.setAlphaComponent(ink, if (look.isDark) 180 else 155)

    protected fun details(folder: VideoFolder) = "${countText(folder)} · ${MediaScanner.formatSize(folder.totalSizeBytes)}"

    protected fun paintName(sizeSp: Float) {
        name.textSize = sizeSp
        name.setTextColor(ink)
        newDot.background = ClearLensKit.oval(if (look.isDark) ColorUtils.blendARGB(accent, Color.WHITE, 0.2f) else accent)
    }

    protected fun playIcon(padDp: Float) = ImageView(context).apply {
        setImageResource(R.drawable.ic_theme_play)
        setColorFilter(Color.WHITE)
        setPadding(px(padDp), px(padDp), px(padDp), px(padDp))
    }

    protected fun accentDisc() = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(ColorUtils.blendARGB(accent, Color.WHITE, 0.20f), accent, ColorUtils.blendARGB(accent, Color.BLACK, 0.12f))
    ).apply {
        shape = GradientDrawable.OVAL
        setStroke(1, Color.argb(95, 255, 255, 255))
    }

    private companion object {
        fun plainShell(parent: ViewGroup) = FrameLayout(parent.context).apply {
            val d = resources.displayMetrics.density
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            layoutParams = ViewGroup.MarginLayoutParams(MATCH, (208 * d).toInt()).apply {
                marginStart = ((14f - SIDE) * d).toInt()
                marginEnd = marginStart
            }
        }
    }
}

/** The two glass folders with a 3D row of videos: swipe the row to look through the folder. */
abstract class DeckFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions, frameDp: Float, heroRadiusDp: Float, sideRadiusDp: Float) :
    TrioFolderVH(parent, prefs, actions) {

    private val left = FramedPicture(context, frameDp, sideRadiusDp)
    private val right = FramedPicture(context, frameDp, sideRadiusDp)
    protected val hero = FramedPicture(context, frameDp, heroRadiusDp)
    protected val deck = TrioDeck(context, left, hero, right, ::step, { card.performClick() }, { card.performLongClick() })
    protected val title = ClearLensKit.label(context, 11.5f, bold = true)
    protected val time = ClearLensKit.label(context, 11.5f, bold = true)
    private var videos: List<VideoItem> = emptyList()
    private var index = 0
    private var shown = 0

    protected val current get() = videos.getOrNull(index)

    protected fun deckScale(): Float {
        val rows = if (!prefs.clearFolderCardsActive && prefs.acrylicFolderRows == 3) 1.3f else 1f
        return (heightScale() * rows).coerceIn(0.75f, 1.6f)
    }

    protected fun showDeck(list: List<VideoItem>) {
        deck.reset()
        videos = list
        index = 0
        val frame = if (look.isDark) Color.argb(74, 255, 255, 255) else Color.argb(214, 255, 255, 255)
        val line = Color.argb((if (look.isDark) 120 * edge() else 255f).toInt().coerceIn(0, 255), 255, 255, 255)
        listOf(left, right, hero).forEach {
            it.paint(frame, line)
            it.picture.setImageDrawable(null)
        }
        left.visibility = if (list.size > 1) View.VISIBLE else View.INVISIBLE
        right.visibility = left.visibility
        deck.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        deck.canSwipe = list.size > 1
        loadShown()
    }

    private fun step(by: Int) {
        if (videos.isEmpty()) return
        index = (index + by).mod(videos.size)
        loadShown()
    }

    private fun loadShown() {
        val video = current ?: return
        val turn = ++shown
        title.text = ClearLensKit.cleanTitle(video.title)
        time.text = MediaScanner.formatDuration(video.durationMs)
        loadPicture(video) { if (turn == shown) { hero.picture.setImageBitmap(it); pictureChanged() } }
        if (videos.size < 2) return
        loadPicture(videos[(index - 1).mod(videos.size)]) { if (turn == shown) left.picture.setImageBitmap(it) }
        loadPicture(videos[(index + 1) % videos.size]) { if (turn == shown) right.picture.setImageBitmap(it) }
    }

    protected open fun pictureChanged() = Unit
}

/** "3 Cards": folder icon, details under the name, framed videos and the title on a glass pill. */
class ThreeCardsFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) :
    DeckFolderVH(parent, prefs, actions, frameDp = 4f, heroRadiusDp = 18f, sideRadiusDp = 14f) {

    private val icon = ImageView(context).apply {
        setImageResource(R.drawable.ic_folder_solid)
        setPadding(px(8.5f), px(8.5f), px(8.5f), px(8.5f))
        elevation = 3 * d
    }
    private val meta = ClearLensKit.label(context, 11.5f)
    private val badge = ClearLensKit.label(context, 10f, bold = true).apply {
        text = "NEW"
        gravity = Gravity.CENTER
        setPadding(px(10f), 0, px(10f), 0)
        elevation = 3 * d
    }
    private val header = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        addView(icon, LinearLayout.LayoutParams(px(38f), px(38f)).apply { marginEnd = px(11f) })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(nameRow, LinearLayout.LayoutParams(WRAP, WRAP))
            addView(meta, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(3f) })
        }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = px(10f) })
        addView(badge, LinearLayout.LayoutParams(WRAP, px(22f)))
    }
    private val play = playIcon(7.5f).apply { contentDescription = "Play video" }
    private val pill = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(5f), 0, px(13f), 0)
        addView(play, LinearLayout.LayoutParams(px(30f), px(30f)).apply { marginEnd = px(8f) })
        addView(title, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = px(8f) })
        addView(time, LinearLayout.LayoutParams(WRAP, WRAP))
    }

    init {
        card.addView(header, FrameLayout.LayoutParams(MATCH, px(38f)).apply {
            setMargins(px(SIDE + 14f), px(TOP + 17f), px(SIDE + 14f), 0)
        })
        card.addView(deck, FrameLayout.LayoutParams(MATCH, px(122f)).apply {
            setMargins(px(SIDE), px(TOP + 64f), px(SIDE), 0)
        })
        // The pill is the picture's sibling, so its glass can bend the picture without drawing itself.
        hero.addView(pill, FrameLayout.LayoutParams(MATCH, px(40f), Gravity.BOTTOM).apply { setMargins(px(8f), 0, px(8f), px(8f)) })
        deck.sizes(heroWidth = 0.64f, sideWidth = 0.28f, sideInset = 0.038f, sideHeight = 0.754f, angle = 24f, distanceDp = 260f)
    }

    override fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float) {
        val hasVideos = videos.isNotEmpty()
        val deckHeight = px(122f * deckScale())
        val body = px(64f) + (if (hasVideos) deckHeight + px(10f) else px(8f))
        card.layoutParams = card.layoutParams.apply { height = body + px(TOP + BOTTOM) }
        deck.layoutParams = deck.layoutParams.apply { height = deckHeight }
        card.background = FolderShellDrawable(d, look.isDark, prefs.aggressiveGlassBlur, edge(), accent, tabRight = 90f, tabDrop = 7f, notch = true)

        paintName(16f * textScale)
        // The badge already says "new".
        badge.visibility = newDot.visibility
        newDot.visibility = View.GONE
        badge.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ColorUtils.blendARGB(accent, Color.WHITE, 0.10f), ColorUtils.blendARGB(accent, Color.BLACK, 0.08f))
        ).apply { cornerRadius = 11 * d }
        meta.textSize = 11.5f * textScale
        meta.setTextColor(quietInk)
        meta.text = details(folder)
        icon.setColorFilter(accent)
        icon.background = ClearLensKit.oval(
            if (look.isDark) ColorUtils.blendARGB(accent, Color.parseColor("#17181F"), 0.74f) else ColorUtils.blendARGB(accent, Color.WHITE, 0.86f)
        ).apply { setStroke(px(1.5f), Color.argb(if (look.isDark) 60 else 235, 255, 255, 255)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            icon.outlineSpotShadowColor = accent
            badge.outlineSpotShadowColor = accent
        }
        play.background = accentDisc()
        play.setOnClickListener { current?.let { video -> play(folder, video) } }
        pill.background = glass(pill, hero.picture, radiusDp = 20f, shade = 0.26f)
        showDeck(videos)
    }

    override fun pictureChanged() = pill.invalidate()
}

/** "Folder Tab": the name sits in the folder's own tab. */
class TabFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) :
    DeckFolderVH(parent, prefs, actions, frameDp = 2.5f, heroRadiusDp = 19f, sideRadiusDp = 15f) {

    private val icon = ImageView(context).apply { setImageResource(R.drawable.ic_folder_solid) }
    private val meta = ClearLensKit.label(context, 12f).apply { gravity = Gravity.END }
    private val tab = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(icon, LinearLayout.LayoutParams(px(20f), px(20f)).apply { marginEnd = px(8f) })
        addView(nameRow, LinearLayout.LayoutParams(0, WRAP, 1f))
    }
    private val play = playIcon(10.5f).apply { contentDescription = "Play video" }
    private val caption = LinearLayout(context).apply {
        gravity = Gravity.BOTTOM
        setPadding(px(12f), px(18f), px(12f), px(9f))
        addView(title, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = px(8f) })
        addView(time, LinearLayout.LayoutParams(WRAP, WRAP))
    }

    init {
        card.addView(tab, FrameLayout.LayoutParams(px(150f), px(34f)).apply { setMargins(px(SIDE + 14f), px(TOP), 0, 0) })
        card.addView(meta, FrameLayout.LayoutParams(px(150f), WRAP, Gravity.END).apply { setMargins(0, px(TOP + 11f), px(SIDE + 12f), 0) })
        card.addView(deck, FrameLayout.LayoutParams(MATCH, px(143f)).apply { setMargins(px(SIDE), px(TOP + 44f), px(SIDE), 0) })
        hero.addView(caption, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(px(2.5f), 0, px(2.5f), px(2.5f)) })
        hero.addView(play, FrameLayout.LayoutParams(px(42f), px(42f), Gravity.CENTER))
        deck.sizes(heroWidth = 0.664f, sideWidth = 0.31f, sideInset = 0.028f, sideHeight = 0.755f, angle = 30f, distanceDp = 330f)
    }

    override fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float) {
        val deckHeight = px(143f * deckScale())
        val body = px(44f) + if (videos.isNotEmpty()) deckHeight + px(12f) else px(12f)
        card.layoutParams = card.layoutParams.apply { height = body + px(TOP + BOTTOM) }
        deck.layoutParams = deck.layoutParams.apply { height = deckHeight }

        paintName(16f * textScale)
        icon.setColorFilter(if (look.isDark) ColorUtils.blendARGB(accent, Color.WHITE, 0.12f) else accent)
        meta.textSize = 12f * textScale
        meta.setTextColor(quietInk)
        meta.text = details(folder)

        // The tab grows with the name, and the details sit beside it.
        val free = View.MeasureSpec.UNSPECIFIED
        val width = (card.width.takeIf { it > 0 } ?: (context.resources.displayMetrics.widthPixels - px(2 * (14f - SIDE)))) - px(2 * SIDE)
        nameRow.measure(free, free)
        val wanted = (px(28f) + nameRow.measuredWidth + px(2f)).coerceAtLeast(px(96f))
        fun room(): Int {
            meta.measure(free, free)
            return width - meta.measuredWidth - px(12f + 14f + 40f)
        }
        // A long name is worth more than the folder size.
        if (wanted > room()) meta.text = countText(folder)
        val tabWidth = wanted.coerceAtMost(room().coerceAtLeast(px(96f)))
        tab.layoutParams = tab.layoutParams.apply { this.width = tabWidth }
        meta.layoutParams = meta.layoutParams.apply { this.width = meta.measuredWidth.coerceAtMost(width - tabWidth - px(66f)) }
        card.background = FolderShellDrawable(d, look.isDark, prefs.aggressiveGlassBlur, edge(), accent, tabRight = 14f + tabWidth / d, tabDrop = 33.3f, notch = false)

        caption.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.TRANSPARENT, Color.argb(190, 0, 0, 0))).apply {
            val r = 16.5f * d
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        }
        play.background = accentDisc()
        play.setOnClickListener { current?.let { video -> play(folder, video) } }
        showDeck(videos)
    }
}

/** "Mini": a small glass folder with three videos sticking out, and plain text beside it. */
class MiniFolderVH(parent: ViewGroup, prefs: PreferencesManager, actions: FolderCardActions) : TrioFolderVH(parent, prefs, actions) {

    private val back = View(context)
    private val pictures = List(3) { ClearLensKit.thumb(context, 10f) }
    private val front = FolderFrontView(context)
    private val play = playIcon(15.5f).apply { contentDescription = "Play folder" }
    private val folderBox = FrameLayout(context).apply {
        clipChildren = false
        addView(back)
        // Left and right first, the main picture on top of them.
        listOf(1, 2, 0).forEach { addView(pictures[it]) }
        addView(front)
        addView(play)
    }
    private val meta = ClearLensKit.label(context, 13f)
    private val chevron = ClearLensKit.label(context, 24f).apply {
        text = "›"
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    init {
        card.clipChildren = false
        card.addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            setPadding(px(SIDE + 6f), 0, px(SIDE + 6f), 0)
            addView(folderBox, LinearLayout.LayoutParams(px(128f), px(112f)).apply { marginEnd = px(20f) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(nameRow, LinearLayout.LayoutParams(WRAP, WRAP))
                addView(meta, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = px(6f) })
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(chevron, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(px(10f), 0, px(4f), px(3f)) })
        }, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun place(view: View, k: Float, x: Float, y: Float, w: Float, h: Float) {
        view.layoutParams = FrameLayout.LayoutParams(px(w * k), px(h * k)).apply {
            leftMargin = px(x * k)
            topMargin = px(y * k)
        }
    }

    override fun show(folder: VideoFolder, videos: List<VideoItem>, collapsed: Boolean, textScale: Float) {
        val k = heightScale().coerceIn(0.7f, 1.35f)
        card.layoutParams = card.layoutParams.apply { height = px(112f * k + 14f) }
        folderBox.layoutParams = folderBox.layoutParams.apply { width = px(128f * k); height = px(112f * k) }
        place(back, k, 0f, 14f, 128f, 98f)
        place(pictures[0], k, 22f, 1f, 84f, 62f)
        place(pictures[1], k, 7f, 10f, 68f, 60f)
        place(pictures[2], k, 53f, 10f, 68f, 60f)
        place(front, k, 0f, 20f, 128f, 92f)
        pictures[1].rotation = -9f
        pictures[2].rotation = 9f
        back.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ColorUtils.blendARGB(accent, Color.WHITE, 0.10f), ColorUtils.blendARGB(accent, Color.BLACK, 0.22f))
        ).apply { cornerRadius = 18 * d * k }
        back.elevation = 4 * d

        paintName(19f * textScale)
        meta.textSize = 13f * textScale
        meta.setTextColor(quietInk)
        meta.text = details(folder)
        chevron.setTextColor(ColorUtils.setAlphaComponent(ink, 105))

        pictures.forEachIndexed { i, view ->
            view.setImageDrawable(null)
            view.visibility = if (i < videos.size) View.VISIBLE else View.GONE
            view.foreground = ClearLensKit.rounded(10 * d, Color.TRANSPARENT).apply { setStroke(px(1.6f), Color.argb(245, 255, 255, 255)) }
            view.elevation = (if (i == 0) 6 else 5) * d
        }
        front.elevation = 7 * d
        front.show(null, accent, look.isDark, edge())
        videos.getOrNull(0)?.let { video ->
            loadArt(video) { art ->
                pictures[0].setImageBitmap(art.image)
                front.show(art, accent, look.isDark, edge())
            }
        }
        videos.drop(1).take(2).forEachIndexed { i, video -> loadThumb(video, pictures[i + 1]) }

        // The circle is small, but the whole corner of the folder reacts to a tap.
        play.layoutParams = FrameLayout.LayoutParams(px(48f), px(48f), Gravity.BOTTOM or Gravity.END)
        play.elevation = 8 * d
        play.outlineProvider = null
        play.background = InsetDrawable(ClearLensKit.oval(Color.argb(72, 255, 255, 255)).apply { setStroke(px(1f), Color.argb(205, 255, 255, 255)) }, px(10.5f))
        play.visibility = if (videos.isEmpty()) View.GONE else View.VISIBLE
        play.setOnClickListener { play(folder) }
    }
}

/** A picture in a glass frame. The picture is its own child, so glass on top of it can use it as the scene behind. */
@SuppressLint("ViewConstructor")
class FramedPicture(context: Context, frameDp: Float, private val radiusDp: Float) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    val picture = ClearLensKit.thumb(context, radiusDp - frameDp)

    init {
        val inset = (frameDp * d).toInt()
        addView(picture, LayoutParams(MATCH, MATCH).apply { setMargins(inset, inset, inset, inset) })
    }

    fun paint(fill: Int, line: Int) {
        background = ClearLensKit.rounded(radiusDp * d, fill).apply { setStroke(d.toInt().coerceAtLeast(1), line) }
    }
}

/** Lays out one large picture with a tilted one on each side, and turns swipes into steps. */
@SuppressLint("ViewConstructor")
class TrioDeck(
    context: Context,
    private val left: View,
    private val hero: View,
    private val right: View,
    private val onStep: (Int) -> Unit,
    private val onTap: () -> Unit,
    private val onHold: () -> Unit
) : ViewGroup(context) {
    private val d = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var heroWidth = 0.64f
    private var sideWidth = 0.28f
    private var sideInset = 0.04f
    private var sideHeight = 0.75f
    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    var canSwipe = false

    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean { onTap(); return true }
        override fun onLongPress(e: MotionEvent) { if (!swiping) onHold() }
    })

    init {
        clipChildren = false
        clipToPadding = false
        addView(left)
        addView(right)
        addView(hero)
        left.elevation = 3 * d
        right.elevation = 3 * d
        hero.elevation = 7 * d
    }

    fun sizes(heroWidth: Float, sideWidth: Float, sideInset: Float, sideHeight: Float, angle: Float, distanceDp: Float) {
        this.heroWidth = heroWidth
        this.sideWidth = sideWidth
        this.sideInset = sideInset
        this.sideHeight = sideHeight
        // View.setCameraDistance counts in inches of 72 units, so this gives the same depth on every screen.
        val camera = distanceDp * d * resources.displayMetrics.densityDpi / 72f
        left.cameraDistance = camera
        right.cameraDistance = camera
        left.rotationY = angle
        right.rotationY = -angle
    }

    fun reset() {
        hero.animate().cancel()
        hero.translationX = 0f
        hero.alpha = 1f
        swiping = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        fun exactly(v: Float) = MeasureSpec.makeMeasureSpec(v.toInt(), MeasureSpec.EXACTLY)
        hero.measure(exactly(w * heroWidth), exactly(h.toFloat()))
        left.measure(exactly(w * sideWidth), exactly(h * sideHeight))
        right.measure(exactly(w * sideWidth), exactly(h * sideHeight))
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val inset = (width * sideInset).toInt()
        val sideTop = (height - left.measuredHeight) / 2
        left.layout(inset, sideTop, inset + left.measuredWidth, sideTop + left.measuredHeight)
        right.layout(width - inset - right.measuredWidth, sideTop, width - inset, sideTop + right.measuredHeight)
        val heroLeft = (width - hero.measuredWidth) / 2
        hero.layout(heroLeft, 0, heroLeft + hero.measuredWidth, hero.measuredHeight)
    }

    private fun startsSwipe(event: MotionEvent): Boolean {
        val dx = abs(event.x - downX)
        if (!canSwipe || dx <= slop || dx <= abs(event.y - downY)) return false
        swiping = true
        parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> return startsSwipe(event)
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility") // Taps go to the card, which has the click action and description.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        taps.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (swiping || startsSwipe(event)) {
                val drag = (event.x - downX) * 0.45f
                hero.translationX = drag
                hero.alpha = (1f - abs(drag) / (180f * d)).coerceIn(0.65f, 1f)
            }
            MotionEvent.ACTION_UP -> if (swiping) {
                val dx = event.x - downX
                if (abs(dx) > 32 * d) {
                    val by = if (dx < 0) 1 else -1
                    onStep(by)
                    hero.translationX = by * 24 * d
                    hero.alpha = 0.7f
                }
                settle()
            }
            MotionEvent.ACTION_CANCEL -> if (swiping) settle()
        }
        return true
    }

    private fun settle() {
        swiping = false
        hero.animate().translationX(0f).alpha(1f).setDuration(170L).setInterpolator(DecelerateInterpolator()).start()
    }
}

/**
 * The glass folder behind a card: soft shadow, a second sheet peeking out behind it, and a tab at the top left.
 * [tabRight] and [tabDrop] give the end and height of the tab in dp.
 */
internal class FolderShellDrawable(
    private val d: Float,
    private val dark: Boolean,
    private val airy: Boolean,
    private val edge: Float,
    private val accent: Int,
    private val tabRight: Float,
    private val tabDrop: Float,
    private val notch: Boolean
) : Drawable() {
    private val body = Path()
    private val sheet = Path()
    private val mark = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheetFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.argb(26, 255, 255, 255) else Color.argb(150, 223, 227, 236)
    }
    private val markFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * d
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        setShadowLayer(7f * d, 0f, 4f * d, if (dark) Color.argb(120, 0, 0, 0) else Color.argb(44, 43, 53, 85))
    }

    override fun onBoundsChange(bounds: Rect) {
        val x = bounds.left + SIDE * d
        val y = bounds.top + TOP * d
        val w = bounds.width() - 2 * SIDE * d
        val h = bounds.height() - (TOP + BOTTOM) * d
        val r = 24f * d
        val top = y + tabDrop * d
        body.reset()
        if (notch) {
            // A low tab that rises out of the rounded corner.
            body.moveTo(x, y + 32 * d)
            body.cubicTo(x, y + 22 * d, x + 5 * d, y + 14 * d, x + 14 * d, y + 9.6f * d)
            body.cubicTo(x + 19 * d, y + 7 * d, x + 17 * d, y, x + 25 * d, y)
        } else {
            body.moveTo(x, y + r)
            body.arcTo(x, y, x + 2 * r, y + 2 * r, 180f, 90f, false)
        }
        val end = x + tabRight * d
        val run = if (notch) 18 * d else 40 * d
        body.lineTo(end, y)
        body.cubicTo(end + run * 0.5f, y, end + run * 0.45f, top, end + run, top)
        body.lineTo(x + w - r, top)
        body.arcTo(x + w - 2 * r, top, x + w, top + 2 * r, 270f, 90f, false)
        body.arcTo(x + w - 2 * r, y + h - 2 * r, x + w, y + h, 0f, 90f, false)
        body.arcTo(x, y + h - 2 * r, x + 2 * r, y + h, 90f, 90f, false)
        body.close()

        sheet.reset()
        mark.reset()
        if (notch) {
            val s = 11 * d
            sheet.addRoundRect(x + 40 * d, y, x + w - 15 * d, y + 40 * d, s, s, Path.Direction.CW)
            val m = 6 * d
            mark.addRoundRect(x + 32 * d, y, x + 68 * d, y + m, floatArrayOf(0f, 0f, 0f, 0f, m, m, m, m), Path.Direction.CW)
            markFill.shader = LinearGradient(
                0f, y, 0f, y + m, ColorUtils.blendARGB(accent, Color.WHITE, 0.16f), ColorUtils.blendARGB(accent, Color.BLACK, 0.10f), Shader.TileMode.CLAMP
            )
        }
        fun white(alpha: Int) = Color.argb(alpha.coerceIn(0, 255), 255, 255, 255)
        fill.shader = LinearGradient(
            x, y, x + w * 0.6f, y + h,
            if (dark) white(if (airy) 48 else 40) else white(if (airy) 205 else 236),
            if (dark) white(if (airy) 16 else 20) else white(if (airy) 110 else 160),
            Shader.TileMode.CLAMP
        )
        rim.shader = LinearGradient(
            0f, y, 0f, y + h,
            white(((if (dark) 128 else 255) * edge).toInt()), white(((if (dark) 46 else 225) * edge).toInt()), Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        // The glass is see-through, so its shadow and the sheet behind it are only drawn around it.
        val save = canvas.save()
        canvas.clipOutPath(body)
        canvas.drawPath(body, shadow)
        if (notch) {
            canvas.drawPath(sheet, sheetFill)
            canvas.drawPath(sheet, rim)
        }
        canvas.restoreToCount(save)
        canvas.drawPath(body, fill)
        canvas.drawPath(body, rim)
        if (notch) canvas.drawPath(mark, markFill)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Frosted front of the small folder, coloured by the video behind it. */
class FolderFrontView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val shape = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val frost = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.3f * d
    }
    private var soft: Bitmap? = null
    private var dark = false
    private var edge = 1f

    init {
        outlineProvider = null
    }

    fun show(art: ClearLensArt?, accent: Int, dark: Boolean, edge: Float) {
        soft = art?.soft
        this.dark = dark
        this.edge = edge
        paint.color = ColorUtils.blendARGB(accent, Color.parseColor("#7C8296"), 0.55f)
        prepare()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = prepare()

    private fun prepare() {
        if (width == 0 || height == 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val u = w / 128f
        val o = rim.strokeWidth / 2f
        val r = 18 * u
        shape.reset()
        shape.moveTo(o, 26 * u)
        shape.cubicTo(o, 14 * u, 7 * u, 9 * u, 16 * u, 9 * u)
        shape.lineTo(46 * u, 9 * u)
        shape.cubicTo(53 * u, 9 * u, 56 * u, 12 * u, 59 * u, 16 * u)
        shape.cubicTo(62 * u, 20 * u, 65 * u, 21 * u, 71 * u, 21 * u)
        shape.lineTo(112 * u, 21 * u)
        shape.cubicTo(122 * u, 21 * u, w - o, 27 * u, w - o, 37 * u)
        shape.arcTo(w - o - 2 * r, h - o - 2 * r, w - o, h - o, 0f, 90f, false)
        shape.arcTo(o, h - o - 2 * r, o + 2 * r, h - o, 90f, 90f, false)
        shape.close()
        paint.shader = soft?.let { bitmap ->
            BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(w / bitmap.width, h / bitmap.height) })
            }
        }
        val top = if (dark) 62 else 124
        frost.shader = LinearGradient(0f, 0f, 0f, h, Color.argb(top, 255, 255, 255), Color.argb(top / 2, 255, 255, 255), Shader.TileMode.CLAMP)
        rim.shader = LinearGradient(
            0f, 0f, 0f, h,
            Color.argb((235 * edge).toInt().coerceIn(0, 255), 255, 255, 255), Color.argb((130 * edge).toInt().coerceIn(0, 255), 255, 255, 255), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(shape, paint)
        canvas.drawPath(shape, frost)
        canvas.drawPath(shape, rim)
    }
}
