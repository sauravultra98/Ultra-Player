package com.sauravultra.ultramx.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.StreamEntry
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.databinding.ItemFolderBinding
import com.sauravultra.ultramx.databinding.ItemFolderGridBinding
import com.sauravultra.ultramx.databinding.ItemStreamBinding
import com.sauravultra.ultramx.databinding.ItemVideoBinding
import com.sauravultra.ultramx.databinding.ItemVideoCinematicBinding
import com.sauravultra.ultramx.databinding.ItemVideoGridBinding
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class FolderAdapter(
    private val prefs: PreferencesManager,
    private var palette: ThemePalette,
    private val onFolderClick: (VideoFolder) -> Unit,
    private val onFolderLongClick: (VideoFolder, View) -> Unit = { _, _ -> },
    private val onFolderPlay: (VideoFolder) -> Unit = onFolderClick
) : ListAdapter<VideoFolder, RecyclerView.ViewHolder>(FOLDER_DIFF) {

    private var lastStyleKey: String = ""

    fun submit(list: List<VideoFolder>, newPalette: ThemePalette) {
        val styleKey = "${newPalette.hashCode()}|${prefs.designStyle}|${prefs.folderShape}|${prefs.folderSurfaceStyle}|${prefs.folderBorderEnabled}|${prefs.homeGridColumns}|${prefs.appFontStyle}|${prefs.iconPackStyle}|${prefs.folderCarouselStyle}|${prefs.acrylicFolderCardsEnabled}|${prefs.folderCardBorderAlpha}|${prefs.folderPillSizePct}|${prefs.folderPillRadiusDp}|${prefs.folderFooterRadiusDp}|${prefs.folderResumePillRadiusDp}|${prefs.folderResumePillHeightDp}|${prefs.folderFrostBlurPct}|${prefs.folderFrostHeightDp}|${prefs.folderCardHeightDp}|${prefs.folderVideoCardHeightDp}|${prefs.folderChipSizePct}|${prefs.folderCarouselCardCount}|${prefs.folderCarouselBorderAlpha}|${prefs.folderBottomThumbRadiusDp}|${prefs.folderPillBgStyle}|${prefs.folderResumePillSizePct}|${prefs.clearFolderStyle}|${prefs.liquidGlassTabsEnabled}|${prefs.clearLensEnabled}|${prefs.playerLiquidGlassIntensityPct}|${prefs.playerLiquidGlassBorderPct}"
        val styleChanged = styleKey != lastStyleKey
        lastStyleKey = styleKey
        palette = newPalette
        submitList(list) {
            if (styleChanged) notifyDataSetChanged()
        }
    }

    override fun getItemViewType(position: Int): Int {
        return if (prefs.homeGridColumns > 1) 1 else if (prefs.clearFolderCardsActive) 2 + prefs.clearFolderStyle else 0
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType >= 2) {
            val actions = FolderCardActions(onFolderClick, onFolderPlay, onFolderLongClick) { notifyDataSetChanged() }
            return if (viewType == 2) CinemaFolderVH(parent, prefs, actions) else StackFolderVH(parent, prefs, actions)
        }
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 1) {
            FolderVH(ItemFolderGridBinding.inflate(inflater, parent, false).root)
        } else {
            FolderVH(ItemFolderBinding.inflate(inflater, parent, false).root)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is ClearFolderVH -> holder.bind(getItem(position), palette)
            is FolderVH -> holder.bind(getItem(position), position)
        }
    }

    inner class FolderVH(root: View) : RecyclerView.ViewHolder(root) {
        private val cardRoot: View = root.findViewById<View>(R.id.cardRoot).also { ClearLensKit.keepDrawn(it) }
        private val iconBadge: View = root.findViewById(R.id.iconBadge)
        private val ivFolder: ImageView = root.findViewById(R.id.ivFolder)
        private val tvFolderName: TextView = root.findViewById(R.id.tvFolderName)
        private val tvFolderMeta: TextView = root.findViewById(R.id.tvFolderMeta)
        private val tvNewBadge: TextView = root.findViewById(R.id.tvNewBadge)

        fun bind(folder: VideoFolder, position: Int) {
            val isColorful = prefs.designStyle == DesignStyle.COLORFUL
            val folderAccent = if (isColorful) {
                COLORFUL_PALETTE[position % COLORFUL_PALETTE.size]
            } else {
                palette.primary
            }
            val iconRes = if (isColorful) {
                COLORFUL_ICONS[position % COLORFUL_ICONS.size]
            } else {
                R.drawable.ic_folder
            }

            if (prefs.acrylicFolderCardsEnabled && prefs.homeGridColumns == 1 && prefs.folderCarouselStyle >= 1) {
                val isPillsMode = prefs.folderCarouselStyle == 2
                val d = cardRoot.resources.displayMetrics.density
                val accent = palette.primary
                val accentLight = androidx.core.graphics.ColorUtils.blendARGB(accent, Color.WHITE, 0.20f)
                val accentDark = androidx.core.graphics.ColorUtils.blendARGB(accent, Color.BLACK, 0.16f)
                val nonTrashed = folder.videos.filter { !it.title.startsWith(".trashed-") }
                val validVideos = nonTrashed.filter { it.durationMs > 0L }.ifEmpty { nonTrashed }
                val vg = cardRoot as? android.widget.LinearLayout ?: return

                // Hide any recycled 3-card views
                vg.findViewWithTag<View>("acrylic_top_notch")?.visibility = View.GONE
                vg.findViewWithTag<View>("acrylic_header_row")?.visibility = View.GONE
                vg.findViewWithTag<View>("coverflow_deck")?.visibility = View.GONE
                vg.findViewWithTag<View>("coverflow_pager")?.visibility = View.GONE
                // Hide raw xml children if still directly attached
                for (i in 0 until vg.childCount) {
                    val ch = vg.getChildAt(i)
                    if (ch.tag != "five_card_container") ch.visibility = View.GONE
                }

                // Exact dark burgundy/accent-to-charcoal diagonal card surface
                val cornerPx = 24f * d
                val cardTopLeft = androidx.core.graphics.ColorUtils.blendARGB(Color.parseColor("#181014"), accent, 0.26f)
                val cardMid = Color.parseColor("#151114")
                val cardBotRight = Color.parseColor("#0C0C0F")
                cardRoot.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(cardTopLeft, cardMid, cardBotRight)
                ).apply {
                    cornerRadius = cornerPx
                    setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 44))
                }
                cardRoot.elevation = 6f * d
                cardRoot.clipToOutline = true
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    cardRoot.outlineSpotShadowColor = Color.parseColor("#66000000")
                    cardRoot.outlineAmbientShadowColor = Color.parseColor("#44000000")
                }
                vg.orientation = android.widget.LinearLayout.VERTICAL
                vg.setPadding((4 * d).toInt(), (11 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                (vg.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = (10 * d).toInt()
                    marginEnd = (10 * d).toInt()
                    bottomMargin = (14 * d).toInt()
                }
                cardRoot.setOnClickListener { onFolderClick(folder) }
                cardRoot.isClickable = true
                cardRoot.setOnLongClickListener { onFolderLongClick(folder, it); true }

                var container = vg.findViewWithTag<android.widget.LinearLayout>("five_card_container")
                if (container == null) {
                    container = android.widget.LinearLayout(vg.context).apply {
                        tag = "five_card_container"
                        orientation = android.widget.LinearLayout.VERTICAL
                        clipChildren = false
                        clipToPadding = false
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    vg.addView(container)
                }
                container.visibility = View.VISIBLE
                container.removeAllViews()

                // --- TOP HEADER ROW (+5% larger pills, cleanly inset inside 4dp card padding) ---
                val topRow = android.widget.LinearLayout(vg.context).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding((9 * d).toInt(), 0, (9 * d).toInt(), 0)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                val folderPill = TextView(vg.context).apply {
                    text = folder.name.uppercase()
                    textSize = 11.6f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    maxWidth = (124 * d).toInt()
                    val hChipScale = (prefs.folderChipSizePct.coerceIn(70, 130) / 100f) *
                        (prefs.folderPillSizePct.coerceIn(70, 130) / 100f)
                    val hRadPx = prefs.folderPillRadiusDp.coerceIn(0, 32) * d
                    val hBorderA = prefs.folderCardBorderAlpha.coerceIn(0, 220)
                    val dr = androidx.appcompat.content.res.AppCompatResources.getDrawable(vg.context, iconRes)?.mutate()
                    val isz = (14 * d * hChipScale).toInt().coerceAtLeast((9 * d).toInt())
                    dr?.setBounds(0, 0, isz, isz)
                    dr?.setTint(Color.WHITE)
                    setCompoundDrawablesRelative(dr, null, null, null)
                    compoundDrawablePadding = (6 * d * hChipScale).toInt()
                    setPadding(
                        (11 * d * hChipScale).toInt(),
                        (6.5f * d * hChipScale).toInt(),
                        (12 * d * hChipScale).toInt(),
                        (6.5f * d * hChipScale).toInt()
                    )
                    textSize = (11.5f * hChipScale).coerceIn(8.5f, 16f)
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(accentLight, accent, accentDark)
                    ).apply {
                        cornerRadius = hRadPx
                        setStroke(if (hBorderA > 0) 1 else 0, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, (hBorderA * 0.45f).toInt()))
                    }
                }
                topRow.addView(folderPill)

                val hMetaScale = (prefs.folderChipSizePct.coerceIn(70, 130) / 100f) *
                    (prefs.folderPillSizePct.coerceIn(70, 130) / 100f)
                val hMetaRadPx = prefs.folderPillRadiusDp.coerceIn(0, 32) * d
                val hBorderA = prefs.folderCardBorderAlpha.coerceIn(0, 220)

                fun addHeaderMetaPill(txt: String) {
                    topRow.addView(TextView(vg.context).apply {
                        text = txt
                        textSize = (10.1f * hMetaScale).coerceIn(7.5f, 14f)
                        setTextColor(Color.parseColor("#E8EDF4"))
                        maxLines = 1
                        setPadding(
                            (8 * d * hMetaScale).toInt(),
                            (4.5f * d * hMetaScale).toInt(),
                            (8 * d * hMetaScale).toInt(),
                            (4.5f * d * hMetaScale).toInt()
                        )
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = (5 * d).toInt() }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = hMetaRadPx
                            setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 22))
                            setStroke(if (hBorderA > 0) 1 else 0, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, (hBorderA * 0.55f).toInt()))
                        }
                    })
                }
                addHeaderMetaPill("${folder.videos.size} Videos")
                addHeaderMetaPill(MediaScanner.formatSize(folder.totalSizeBytes))
                val qualityBadge = when {
                    validVideos.any { it.resolutionBadge.contains("4K", true) || it.resolutionBadge.contains("2160") } -> "4K • HD"
                    validVideos.any { it.resolutionBadge.contains("1080") } -> "1080p"
                    validVideos.any { it.resolutionBadge.contains("720") } -> "720p"
                    else -> "HD"
                }
                addHeaderMetaPill(qualityBadge)

                val hasUnwatched = validVideos.any { !prefs.isWatched(it.uriString) }
                if (hasUnwatched) {
                    topRow.addView(TextView(vg.context).apply {
                        text = "NEW"
                        textSize = (9.1f * hMetaScale).coerceIn(7f, 13f)
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding(
                            (8 * d * hMetaScale).toInt(),
                            (3.5f * d * hMetaScale).toInt(),
                            (8 * d * hMetaScale).toInt(),
                            (3.5f * d * hMetaScale).toInt()
                        )
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = (5 * d).toInt() }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = hMetaRadPx
                            setColor(accent)
                        }
                    })
                }

                // Spacer
                topRow.addView(View(vg.context).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, 1, 1f)
                })

                val moreBtnSz = (32 * d * hMetaScale).toInt().coerceIn((24 * d).toInt(), (42 * d).toInt())
                val moreBtn = ImageView(vg.context).apply {
                    setImageResource(R.drawable.ic_more)
                    setColorFilter(Color.WHITE)
                    val mp = (7.5f * d * hMetaScale).toInt()
                    setPadding(mp, mp, mp, mp)
                    layoutParams = android.widget.LinearLayout.LayoutParams(moreBtnSz, moreBtnSz)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 28))
                        setStroke(if (hBorderA > 0) 1 else 0, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, (hBorderA * 0.55f).toInt()))
                    }
                    var dotTapCount = 0
                    var lastDotTapMs = 0L
                    val singleTapHandler = android.os.Handler(android.os.Looper.getMainLooper())
                    var pendingSingleTap: Runnable? = null
                    setOnClickListener { btn ->
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastDotTapMs < 450L) {
                            dotTapCount += 1
                        } else {
                            dotTapCount = 1
                        }
                        lastDotTapMs = now
                        pendingSingleTap?.let { singleTapHandler.removeCallbacks(it) }
                        if (dotTapCount >= 3) {
                            dotTapCount = 0
                            btn.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            val collapsed = prefs.isFolderCollapsed(folder.bucketId)
                            prefs.setFolderCollapsed(folder.bucketId, !collapsed)
                            notifyDataSetChanged()
                        } else {
                            val r = Runnable {
                                if (dotTapCount == 1) {
                                    onFolderLongClick(folder, btn)
                                }
                                dotTapCount = 0
                            }
                            pendingSingleTap = r
                            singleTapHandler.postDelayed(r, 340L)
                        }
                    }
                }
                topRow.addView(moreBtn)
                container.addView(topRow)

                // --- 5-CARD UPRIGHT STEPPED PYRAMID CAROUSEL (Always 5 visible + smooth horizontal swipe) ---
                val isFolderCollapsed = prefs.isFolderCollapsed(folder.bucketId)
                if (isFolderCollapsed) {
                    vg.setPadding((4 * d).toInt(), (11 * d).toInt(), (4 * d).toInt(), (11 * d).toInt())
                }
                if (validVideos.isNotEmpty() && !isFolderCollapsed) {
                    val heroH = prefs.folderCardHeightDp.coerceIn(50, 200)
                    var swipeStartX = 0f
                    var swipeStartY = 0f
                    var swipeActive = false
                    var onSwipeMove: ((Float) -> Unit)? = null
                    var onSwipeEnd: ((Float) -> Unit)? = null
                    val deck = object : android.widget.FrameLayout(vg.context) {
                        override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
                            when (ev.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN -> {
                                    swipeStartX = ev.rawX
                                    swipeStartY = ev.rawY
                                    swipeActive = false
                                }
                                android.view.MotionEvent.ACTION_MOVE -> {
                                    val dx = ev.rawX - swipeStartX
                                    val dy = ev.rawY - swipeStartY
                                    if (kotlin.math.abs(dx) > 12 * d && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.1f) {
                                        swipeActive = true
                                        parent?.requestDisallowInterceptTouchEvent(true)
                                        return true
                                    }
                                }
                            }
                            return super.onInterceptTouchEvent(ev)
                        }

                        override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
                            when (ev.actionMasked) {
                                android.view.MotionEvent.ACTION_MOVE -> {
                                    if (swipeActive) {
                                        onSwipeMove?.invoke(ev.rawX - swipeStartX)
                                        return true
                                    }
                                }
                                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                                    if (swipeActive) {
                                        swipeActive = false
                                        parent?.requestDisallowInterceptTouchEvent(false)
                                        onSwipeEnd?.invoke(ev.rawX - swipeStartX)
                                        return true
                                    }
                                }
                            }
                            return super.onTouchEvent(ev)
                        }
                    }.apply {
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (heroH * d).toInt()
                        ).apply {
                            topMargin = (9 * d).toInt()
                            marginStart = (4 * d).toInt()
                            marginEnd = (4 * d).toInt()
                        }
                        clipChildren = false
                        clipToPadding = false
                    }

                    fun make5Card(wDp: Int, hDp: Int, sideMarginDp: Int, gravity: Int, elevDp: Float, alphaVal: Float, cornerDp: Float, strokeAlpha: Int, strokeW: Int): ImageView {
                        return ImageView(vg.context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                if (wDp > 0) (wDp * d).toInt() else ViewGroup.LayoutParams.MATCH_PARENT,
                                (hDp * d).toInt(),
                                gravity
                            ).apply {
                                if (wDp == 0) {
                                    marginStart = (sideMarginDp * d).toInt()
                                    marginEnd = (sideMarginDp * d).toInt()
                                } else if (gravity and android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK == android.view.Gravity.START) {
                                    marginStart = (sideMarginDp * d).toInt()
                                } else {
                                    marginEnd = (sideMarginDp * d).toInt()
                                }
                            }
                            val cRad = cornerDp * d
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = cRad
                                setColor(Color.parseColor("#1D1D22"))
                            }
                            foreground = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = cRad
                                setColor(Color.TRANSPARENT)
                                setStroke(strokeW, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, strokeAlpha))
                            }
                            clipToOutline = true
                            outlineProvider = object : android.view.ViewOutlineProvider() {
                                override fun getOutline(v: View, outline: android.graphics.Outline) {
                                    outline.setRoundRect(0, 0, v.width, v.height, cRad)
                                }
                            }
                            alpha = alphaVal
                            elevation = elevDp * d
                            translationZ = elevDp * d
                        }
                    }

                    val outerH = (heroH * 0.72f).toInt()
                    val innerH = (heroH * 0.86f).toInt()

                    // Strictly symmetrical 5 visible tiers (2 Left + Hero + 2 Right) with delicate hairline rims:
                    // OuterL: 2dp..30dp (28dp exposed) | InnerL: 30dp..62dp (32dp exposed) | HERO: 62dp..W-62dp | InnerR | OuterR
                    val fBorder = prefs.folderCarouselBorderAlpha.coerceIn(0, 220)
                    val fStrokeW = if (fBorder > 0) (1f * d).toInt().coerceAtLeast(1) else 0
                    val ivOuterL = make5Card(80, outerH, 2, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL, 2f, 0.58f, 10f, (fBorder * 0.47f).toInt(), fStrokeW)
                    val ivOuterR = make5Card(80, outerH, 2, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, 2f, 0.58f, 10f, (fBorder * 0.47f).toInt(), fStrokeW)
                    val ivInnerL = make5Card(92, innerH, 30, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL, 6f, 0.86f, 12f, (fBorder * 0.71f).toInt(), fStrokeW)
                    val ivInnerR = make5Card(92, innerH, 30, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, 6f, 0.86f, 12f, (fBorder * 0.71f).toInt(), fStrokeW)
                    val ivHero = make5Card(0, heroH, 62, android.view.Gravity.CENTER, 12f, 1f, 14f, fBorder, fStrokeW)

                    val cCount = prefs.folderCarouselCardCount.coerceIn(3, 5)
                    ivOuterL.visibility = if (cCount >= 5) View.VISIBLE else View.GONE
                    ivOuterR.visibility = if (cCount >= 4) View.VISIBLE else View.GONE

                    deck.addView(ivOuterL)
                    deck.addView(ivOuterR)
                    deck.addView(ivInnerL)
                    deck.addView(ivInnerR)
                    deck.addView(ivHero)

                    // Centered frosted circular glass play button
                    val psScale = prefs.folderPillSizePct.coerceIn(70, 130) / 100f
                    val playBtn = android.widget.FrameLayout(vg.context).apply {
                        val ps = (40 * d * psScale).toInt().coerceAtLeast((26 * d).toInt())
                        layoutParams = android.widget.FrameLayout.LayoutParams(ps, ps, android.view.Gravity.CENTER).apply {
                            bottomMargin = (8 * d).toInt()
                        }
                        elevation = 14f * d
                        translationZ = 14f * d
                        background = android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            intArrayOf(
                                androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 104),
                                androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 48)
                            )
                        ).apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setStroke(fStrokeW, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, fBorder.coerceAtLeast(0)))
                        }
                        addView(ImageView(vg.context).apply {
                            setImageResource(R.drawable.ic_play)
                            setColorFilter(Color.WHITE)
                            setPadding(
                                (12 * d * psScale).toInt(),
                                (10 * d * psScale).toInt(),
                                (9 * d * psScale).toInt(),
                                (10 * d * psScale).toInt()
                            )
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        })
                        setOnClickListener { onFolderClick(folder) }
                    }
                    ivHero.setOnClickListener { onFolderClick(folder) }
                    deck.addView(playBtn)
                    container.addView(deck)

                    // --- OVERLAPPING LIGHT FROSTED GLASS BOTTOM FOOTER (4dp edge-to-edge) ---
                    val frostVPad = (prefs.folderFrostHeightDp.coerceIn(2, 32) * d).toInt()
                    val fBlurFactor = (prefs.folderFrostBlurPct.coerceIn(0, 100) / 65f).coerceIn(0f, 1.55f)
                    val footer = android.widget.LinearLayout(vg.context).apply {
                        orientation = android.widget.LinearLayout.VERTICAL
                        elevation = 16f * d
                        translationZ = 16f * d
                        clipToOutline = true
                        setPadding((10 * d).toInt(), frostVPad, (10 * d).toInt(), (frostVPad - (1 * d).toInt()).coerceAtLeast((2 * d).toInt()))
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            topMargin = (-26 * d).toInt()
                        }
                    }
                    val fLiquid = prefs.liquidGlassTabsEnabled
                    val fGlassAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
                    val fGlassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
                    val fEffBorder = if (fLiquid) (fGlassBorder * 210f).toInt().coerceIn(0, 235) else fBorder.coerceIn(0, 220)
                    val fTopAlpha = if (fLiquid) {
                        ((if (palette.isDark) 34 else 58) + (28 * fGlassAmt)).toInt().coerceIn(0, 195)
                    } else {
                        ((if (palette.isDark) 52 else 74) * fBlurFactor).toInt().coerceIn(0, 180)
                    }
                    val fBotAlpha = if (fLiquid) {
                        ((if (palette.isDark) 62 else 54) + (22 * fGlassAmt)).toInt().coerceIn(0, 200)
                    } else {
                        ((if (palette.isDark) 82 else 68) * fBlurFactor).toInt().coerceIn(0, 195)
                    }
                    val footerBlur = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
                        targetView = footer,
                        backdropSourceProvider = { deck },
                        cornerRadiusPx = prefs.folderFooterRadiusDp.coerceIn(0, 32) * d,
                        tintTop = ColorUtils.setAlphaComponent(Color.WHITE, fTopAlpha),
                        tintBottom = ColorUtils.setAlphaComponent(
                            Color.parseColor(if (palette.isDark) "#181C24" else "#202630"),
                            fBotAlpha
                        ),
                        strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, fEffBorder),
                        strokeWidthPx = if (fEffBorder > 0) (if (fLiquid) 1.25f * d else 1f) else 0f,
                        fallbackBgColor = ColorUtils.setAlphaComponent(Color.parseColor("#2A2F3A"), (120 * fBlurFactor).toInt().coerceIn(0, 180)),
                        aggressive = fLiquid,
                        liquidGlass = fLiquid,
                        glassIntensity = fGlassAmt,
                        glassBorder = fGlassBorder,
                        clearStill = true
                    )
                    footer.background = footerBlur

                    val tvFooterTitle = TextView(vg.context).apply {
                        textSize = if (isPillsMode) 12f else 11.5f
                        maxLines = if (isPillsMode) 2 else 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                    val tvFooterMeta = TextView(vg.context).apply {
                        textSize = 9.8f
                        setTextColor(Color.parseColor("#E2E8F0"))
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        visibility = if (isPillsMode) View.VISIBLE else View.GONE
                    }
                    val tvResumePill = TextView(vg.context).apply {
                        textSize = 10.5f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        gravity = android.view.Gravity.CENTER
                        setPadding((13 * d).toInt(), (7 * d).toInt(), (13 * d).toInt(), (7 * d).toInt())
                        background = android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            intArrayOf(accentLight, accent, accentDark)
                        ).apply {
                            cornerRadius = 999f * d
                            setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 64))
                        }
                        setOnClickListener { onFolderClick(folder) }
                    }
                    val progressBar = android.widget.ProgressBar(vg.context, null, android.R.attr.progressBarStyleHorizontal).apply {
                        max = 100
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (3.5f * d).toInt().coerceAtLeast(3)
                        ).apply { topMargin = (7 * d).toInt() }
                        progressDrawable = ThemeEngine.createProgressDrawable(
                            d, 3, accent, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 66)
                        )
                        visibility = if (isPillsMode) View.VISIBLE else View.GONE
                    }

                    if (isPillsMode) {
                        val pillsTopRow = android.widget.LinearLayout(vg.context).apply {
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        }
                        val leftCol = android.widget.LinearLayout(vg.context).apply {
                            orientation = android.widget.LinearLayout.VERTICAL
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                            ).apply { marginEnd = (10 * d).toInt() }
                        }
                        leftCol.addView(tvFooterTitle)
                        leftCol.addView(tvFooterMeta)
                        pillsTopRow.addView(leftCol)

                        val haloWrap = android.widget.FrameLayout(vg.context).apply {
                            val hp = (4 * d).toInt()
                            setPadding(hp, hp, hp, hp)
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 52))
                                setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 145))
                            }
                            addView(tvResumePill)
                        }
                        pillsTopRow.addView(haloWrap)
                        footer.addView(pillsTopRow)
                        footer.addView(progressBar)
                    } else {
                        footer.addView(tvFooterTitle)
                    }

                    var currentOffset = 0
                    fun bindCarouselAt(offset: Int, animate: Boolean) {
                        val n = validVideos.size
                        val idx = ((offset % n) + n) % n
                        val heroVid = validVideos[idx]
                        val vInnerL = validVideos[(idx - 1 + n) % n]
                        val vInnerR = validVideos[(idx + 1) % n]
                        val vOuterL = validVideos[(idx - 2 + n) % n]
                        val vOuterR = validVideos[(idx + 2) % n]

                        if (isPillsMode) {
                            tvFooterTitle.setTypeface(null, android.graphics.Typeface.BOLD)
                            tvFooterTitle.setTextColor(Color.WHITE)
                            tvFooterTitle.text = heroVid.title
                            tvFooterMeta.text = "${heroVid.resolutionBadge} • ${MediaScanner.formatSize(heroVid.sizeBytes)} • ${folder.name}"
                            val savedMs = prefs.getSavedPosition(heroVid.uriString)
                            val rScale = prefs.folderResumePillSizePct.coerceIn(70, 130) / 100f
                            val rHeight = (prefs.folderResumePillHeightDp.coerceIn(20, 48) * d).toInt()
                            val rRadius = prefs.folderResumePillRadiusDp.coerceIn(0, 32) * d
                            tvResumePill.layoutParams = (tvResumePill.layoutParams as? ViewGroup.LayoutParams)?.apply {
                                height = rHeight
                            } ?: tvResumePill.layoutParams
                            tvResumePill.gravity = android.view.Gravity.CENTER
                            tvResumePill.textSize = (10.5f * rScale).coerceIn(8f, 15f)
                            tvResumePill.setPadding(
                                (12 * d * rScale).toInt(),
                                0,
                                (12 * d * rScale).toInt(),
                                0
                            )
                            (tvResumePill.background as? android.graphics.drawable.GradientDrawable)?.cornerRadius = rRadius
                            if (savedMs > 1500L && heroVid.durationMs > 0L) {
                                tvResumePill.text = "▶  Resume • ${MediaScanner.formatDuration(savedMs)}"
                                progressBar.progress = ((savedMs * 100L) / heroVid.durationMs).toInt().coerceIn(2, 100)
                            } else {
                                tvResumePill.text = "▶  Play • ${MediaScanner.formatDuration(heroVid.durationMs)}"
                                progressBar.progress = 38
                            }
                        } else {
                            val titleStr = heroVid.title
                            val metaSuffix = "  •  ${heroVid.resolutionBadge} • ${MediaScanner.formatSize(heroVid.sizeBytes)} • ${folder.name}"
                            tvFooterTitle.text = android.text.SpannableString(titleStr + metaSuffix).apply {
                                setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, titleStr.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                setSpan(android.text.style.ForegroundColorSpan(Color.WHITE), 0, titleStr.length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                setSpan(android.text.style.ForegroundColorSpan(Color.parseColor("#E2E8F0")), titleStr.length, length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                                setSpan(android.text.style.RelativeSizeSpan(0.80f), titleStr.length, length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                            }
                        }

                        if (animate) {
                            ivHero.alpha = 0.72f
                            ivHero.animate().alpha(1f).setDuration(180L).start()
                            if (prefs.clearLensEnabled) footer.postDelayed({ footerBlur.forceRefresh() }, 220L)
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, vOuterL)?.let {
                                ivOuterL.setImageBitmap(it)
                                if (prefs.clearLensEnabled) footerBlur.forceRefresh()
                            }
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, vOuterR)?.let {
                                ivOuterR.setImageBitmap(it)
                                if (prefs.clearLensEnabled) footerBlur.forceRefresh()
                            }
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, vInnerL)?.let {
                                ivInnerL.setImageBitmap(it)
                                if (prefs.clearLensEnabled) footerBlur.forceRefresh()
                            }
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, vInnerR)?.let {
                                ivInnerR.setImageBitmap(it)
                                if (prefs.clearLensEnabled) footerBlur.forceRefresh()
                            }
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, heroVid)?.let {
                                ivHero.setImageBitmap(it)
                                footerBlur.forceRefresh()
                            }
                        }
                    }
                    bindCarouselAt(0, animate = false)

                    // Smooth horizontal swipe scrolling wired to deck's onInterceptTouchEvent
                    onSwipeMove = { dx ->
                        val shift = (dx * 0.25f).coerceIn(-32f * d, 32f * d)
                        ivHero.translationX = shift
                        ivInnerL.translationX = shift * 0.55f
                        ivInnerR.translationX = shift * 0.55f
                        ivOuterL.translationX = shift * 0.25f
                        ivOuterR.translationX = shift * 0.25f
                        if (prefs.clearLensEnabled) footerBlur.forceRefresh()
                    }
                    onSwipeEnd = { dx ->
                        if (prefs.clearLensEnabled) footer.postDelayed({ footerBlur.forceRefresh() }, 220L)
                        ivHero.animate().translationX(0f).setDuration(180L).start()
                        ivInnerL.animate().translationX(0f).setDuration(180L).start()
                        ivInnerR.animate().translationX(0f).setDuration(180L).start()
                        ivOuterL.animate().translationX(0f).setDuration(180L).start()
                        ivOuterR.animate().translationX(0f).setDuration(180L).start()
                        if (dx < -32 * d) {
                            currentOffset += 1
                            bindCarouselAt(currentOffset, animate = true)
                        } else if (dx > 32 * d) {
                            currentOffset -= 1
                            bindCarouselAt(currentOffset, animate = true)
                        }
                    }

                    // Mini thumbnail strip:
                    // - 5 Cards mode: 4 thumbnails inside the frosted glass footer
                    // - 5 Cards Pills mode: 3 compact thumbnails with centered play triangles BELOW the frosted glass footer
                    val miniCount = if (isPillsMode) 3 else 4
                    val miniList = validVideos.drop(1).take(miniCount).ifEmpty { listOf(validVideos[0]) }
                    val miniRow = android.widget.LinearLayout(vg.context).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        if (isPillsMode) {
                            setPadding((8 * d).toInt(), (8 * d).toInt(), (8 * d).toInt(), (6 * d).toInt())
                        }
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { if (!isPillsMode) topMargin = (6 * d).toInt() }
                    }
                    val miniH = (prefs.folderVideoCardHeightDp.coerceIn(28, 96) * d).toInt()
                    val miniW = (miniH * 1.81f).toInt()
                    val miniRad = prefs.folderBottomThumbRadiusDp.coerceIn(0, 24) * d
                    miniList.forEach { mv ->
                        val miniCard = android.widget.FrameLayout(vg.context).apply {
                            layoutParams = if (isPillsMode) {
                                android.widget.LinearLayout.LayoutParams(
                                    miniW,
                                    miniH
                                ).apply { marginEnd = (7 * d).toInt() }
                            } else {
                                android.widget.LinearLayout.LayoutParams(
                                    0,
                                    miniH,
                                    1f
                                ).apply { marginEnd = (5 * d).toInt() }
                            }
                            clipToOutline = true
                            val mcRad = miniRad
                            outlineProvider = object : android.view.ViewOutlineProvider() {
                                override fun getOutline(v: View, outline: android.graphics.Outline) {
                                    outline.setRoundRect(0, 0, v.width, v.height, mcRad)
                                }
                            }
                            foreground = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = mcRad
                                setColor(Color.TRANSPARENT)
                                setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 82))
                            }
                            setOnClickListener { onFolderClick(folder) }
                        }
                        val miniIv = ImageView(vg.context).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(Color.parseColor("#24242A"))
                        }
                        miniCard.addView(miniIv)
                        miniCard.addView(View(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (22 * d).toInt(),
                                android.view.Gravity.BOTTOM
                            )
                            background = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                intArrayOf(Color.TRANSPARENT, Color.parseColor("#C2000000"))
                            )
                        })
                        if (isPillsMode) {
                            miniCard.addView(ImageView(vg.context).apply {
                                setImageResource(R.drawable.ic_play)
                                setColorFilter(Color.WHITE)
                                layoutParams = android.widget.FrameLayout.LayoutParams(
                                    (14 * d).toInt(),
                                    (14 * d).toInt(),
                                    android.view.Gravity.CENTER
                                ).apply { bottomMargin = (3 * d).toInt() }
                            })
                        }
                        miniCard.addView(TextView(vg.context).apply {
                            text = mv.title.substringBefore('.').ifBlank { mv.title }
                            textSize = 7.8f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(Color.WHITE)
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            setPadding((5 * d).toInt(), 0, (4 * d).toInt(), (3 * d).toInt())
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                android.view.Gravity.BOTTOM
                            )
                        })
                        miniRow.addView(miniCard)
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, mv)?.let { miniIv.setImageBitmap(it) }
                        }
                    }

                    val extraCount = (validVideos.size - (1 + miniCount)).coerceAtLeast(0)
                    if (extraCount > 0) {
                        miniRow.addView(TextView(vg.context).apply {
                            text = if (isPillsMode) "+$extraCount more videos" else "+$extraCount more"
                            textSize = 9.5f
                            setTextColor(Color.parseColor("#E2E8F0"))
                            setPadding((4 * d).toInt(), 0, (2 * d).toInt(), 0)
                            gravity = android.view.Gravity.CENTER_VERTICAL
                        })
                    }

                    if (isPillsMode) {
                        container.addView(footer)
                        container.addView(miniRow)
                    } else {
                        footer.addView(miniRow)
                        container.addView(footer)
                    }
                }
                ThemeEngine.applyFontRecursively(cardRoot, prefs.appFontStyle)
                return
            }

            if (prefs.acrylicFolderCardsEnabled && prefs.homeGridColumns == 1) {
                (cardRoot as? android.widget.LinearLayout)?.findViewWithTag<View>("five_card_container")?.visibility = View.GONE
                val d = cardRoot.resources.displayMetrics.density
                val accent = palette.primary
                val accentLight = androidx.core.graphics.ColorUtils.blendARGB(accent, Color.WHITE, 0.22f)
                val aggr = prefs.aggressiveGlassBlur
                val baseBg = if (palette.isDark) {
                    Color.parseColor(if (aggr) "#4A1E202B" else "#E4141418")
                } else {
                    Color.parseColor(if (aggr) "#5CFFFFFF" else "#F2FFFFFF")
                }
                val topLeftAccentBg = androidx.core.graphics.ColorUtils.blendARGB(
                    baseBg,
                    accent,
                    if (palette.isDark) (if (aggr) 0.14f else 0.07f) else (if (aggr) 0.10f else 0.05f)
                )
                val acrylicColors = intArrayOf(topLeftAccentBg, baseBg, baseBg)
                val acrylicStroke = if (palette.isDark) {
                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 58 else 74)
                } else {
                    if (aggr) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 145) else Color.parseColor("#CFD8E4")
                }
                val cardShape = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    acrylicColors
                ).apply {
                    cornerRadius = 22f * d
                    setStroke(1, acrylicStroke)
                }
                val cardFrostSheen = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    if (palette.isDark) intArrayOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 44 else 26),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 12 else 6),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(accent, if (aggr) 28 else 14)
                    ) else intArrayOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 135 else 140),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 36 else 40),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(accent, if (aggr) 24 else 16)
                    )
                ).apply { cornerRadius = 22f * d }
                val topHeaderFrost = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    if (palette.isDark) intArrayOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(
                            androidx.core.graphics.ColorUtils.blendARGB(Color.WHITE, accent, 0.28f),
                            if (aggr) 58 else 46
                        ),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(
                            androidx.core.graphics.ColorUtils.blendARGB(Color.WHITE, accent, 0.14f),
                            if (aggr) 24 else 18
                        ),
                        Color.TRANSPARENT
                    ) else intArrayOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(
                            androidx.core.graphics.ColorUtils.blendARGB(Color.parseColor("#E2E8F4"), accent, 0.14f),
                            if (aggr) 148 else 128
                        ),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(
                            androidx.core.graphics.ColorUtils.blendARGB(Color.parseColor("#EEF2F8"), accent, 0.06f),
                            if (aggr) 78 else 64
                        ),
                        Color.TRANSPARENT
                    )
                ).apply {
                    cornerRadii = floatArrayOf(22f * d, 22f * d, 22f * d, 22f * d, 0f, 0f, 0f, 0f)
                }
                val topLip = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    if (palette.isDark) intArrayOf(
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 68 else 54),
                        androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (aggr) 24 else 20)
                    ) else intArrayOf(
                        if (aggr) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 165) else Color.parseColor("#EEF2F8"),
                        if (aggr) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.parseColor("#DCE4F0"), 130) else Color.parseColor("#DCE4F0")
                    )
                ).apply {
                    cornerRadius = 20f * d
                    setStroke(
                        1,
                        if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 48)
                        else if (aggr) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 125)
                        else Color.parseColor("#C5CFDD")
                    )
                }
                val outerShadowSoft = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 24f * d
                    setColor(Color.parseColor(if (palette.isDark) "#26000000" else "#120F172A"))
                }
                val outerShadowCore = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 23f * d
                    setColor(Color.parseColor(if (palette.isDark) "#38000000" else "#1C0F172A"))
                }
                cardRoot.background = android.graphics.drawable.LayerDrawable(
                    arrayOf(outerShadowSoft, outerShadowCore, topLip, cardShape, cardFrostSheen, topHeaderFrost)
                ).apply {
                    val sOut = (1 * d).toInt()
                    val sSide = (2 * d).toInt()
                    val sBot = (3 * d).toInt()
                    setLayerInset(0, 0, (4 * d).toInt(), 0, 0)
                    setLayerInset(1, sOut, (4 * d).toInt(), sOut, sOut)
                    setLayerInset(2, (14 * d).toInt(), 0, (14 * d).toInt(), (4 * d).toInt() + sBot)
                    setLayerInset(3, sSide, (4 * d).toInt(), sSide, sBot)
                    setLayerInset(4, sSide, (4 * d).toInt(), sSide, sBot)
                    setLayerInset(5, sSide, (4 * d).toInt(), sSide, (112 * d).toInt() + sBot)
                }
                cardRoot.elevation = 0f
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    cardRoot.outlineSpotShadowColor = if (palette.isDark) {
                        androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 72)
                    } else {
                        Color.parseColor("#2A0F172A")
                    }
                    cardRoot.outlineAmbientShadowColor = if (palette.isDark) {
                        androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 42)
                    } else {
                        Color.parseColor("#180F172A")
                    }
                }

                val vg = cardRoot as? android.widget.LinearLayout
                val nonTrashed = folder.videos.filter { !it.title.startsWith(".trashed-") }
                val validVideos = nonTrashed.filter { it.durationMs > 0L }.ifEmpty { nonTrashed }
                if (vg != null) {
                    vg.orientation = android.widget.LinearLayout.VERTICAL
                    vg.setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
                    (vg.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                        marginStart = (14 * d).toInt()
                        marginEnd = (14 * d).toInt()
                        bottomMargin = (10 * d).toInt()
                    }
                    iconBadge.layoutParams = iconBadge.layoutParams.apply {
                        width = (38 * d).toInt()
                        height = (38 * d).toInt()
                    }
                    ivFolder.layoutParams = ivFolder.layoutParams.apply {
                        width = (20 * d).toInt()
                        height = (20 * d).toInt()
                    }
                    tvFolderName.textSize = 15f
                    tvFolderMeta.visibility = View.GONE
                    tvNewBadge.layoutParams = tvNewBadge.layoutParams.apply {
                        height = (22 * d).toInt()
                    }
                    tvNewBadge.gravity = android.view.Gravity.CENTER

                    var headerRow = vg.findViewWithTag<android.widget.LinearLayout>("acrylic_header_row")
                    if (headerRow == null) {
                        headerRow = android.widget.LinearLayout(vg.context).apply {
                            tag = "acrylic_header_row"
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                        }
                        val existing = (0 until vg.childCount).map { vg.getChildAt(it) }
                        vg.removeAllViews()
                        existing.forEach { headerRow.addView(it) }
                        vg.addView(headerRow)
                    }

                    val badgeOuterHalo = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        if (palette.isDark) intArrayOf(
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 42),
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.BLACK, 48)
                        ) else intArrayOf(
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.parseColor("#64748B"), 42),
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.parseColor("#475569"), 62)
                        )
                    ).apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setStroke(
                            1,
                            if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 78)
                            else androidx.core.graphics.ColorUtils.setAlphaComponent(Color.parseColor("#334155"), 88)
                        )
                    }
                    val accentDark = androidx.core.graphics.ColorUtils.blendARGB(accent, Color.BLACK, 0.14f)
                    val badgeInnerCore = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(accentLight, accent, accentDark)
                    ).apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 65))
                    }
                    iconBadge.background = android.graphics.drawable.LayerDrawable(arrayOf(badgeOuterHalo, badgeInnerCore)).apply {
                        val gPad = (4 * d).toInt()
                        setLayerInset(1, gPad, gPad, gPad, gPad)
                    }
                    iconBadge.elevation = 0f
                    ivFolder.layoutParams = ivFolder.layoutParams.apply {
                        width = (16 * d).toInt()
                        height = (16 * d).toInt()
                    }
                    ivFolder.setColorFilter(Color.WHITE)
                    tvNewBadge.background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(accentLight, accent)
                    ).apply { cornerRadius = 999f * d }
                    tvNewBadge.elevation = 6f * d
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        tvNewBadge.outlineSpotShadowColor = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 140)
                        tvNewBadge.outlineAmbientShadowColor = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 140)
                    }

                    // Right-aligned compact metadata pills (Videos + Size) followed by NEW
                    var metaPillsRow = headerRow.findViewWithTag<android.widget.LinearLayout>("acrylic_meta_pills")
                    if (metaPillsRow == null) {
                        metaPillsRow = android.widget.LinearLayout(vg.context).apply {
                            tag = "acrylic_meta_pills"
                            orientation = android.widget.LinearLayout.HORIZONTAL
                            gravity = android.view.Gravity.CENTER_VERTICAL
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { marginEnd = (5 * d).toInt() }
                        }
                        (tvNewBadge.parent as? ViewGroup)?.removeView(tvNewBadge)
                        headerRow.addView(metaPillsRow)
                        headerRow.addView(tvNewBadge)
                    }
                    metaPillsRow.visibility = View.VISIBLE
                    metaPillsRow.removeAllViews()
                    val pillColors = if (palette.isDark) {
                        intArrayOf(
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 46),
                            androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 18)
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#FAFFFFFF"),
                            Color.parseColor("#E8EEF5FB")
                        )
                    }
                    val pillStrokeColor = if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 96) else Color.parseColor("#CBD5E1")
                    val pillTextColor = if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A")
                    val pillIconTint = if (palette.isDark) Color.parseColor("#E2E8F0") else Color.parseColor("#334155")
                    val chipScale = (prefs.folderChipSizePct.coerceIn(70, 130) / 100f) *
                        (prefs.folderPillSizePct.coerceIn(70, 130) / 100f)
                    val chipRadPx = prefs.folderPillRadiusDp.coerceIn(0, 32) * d
                    val chipBorderA = prefs.folderCardBorderAlpha.coerceIn(0, 220)
                    val iconSz = (11 * d * chipScale).toInt().coerceAtLeast((8 * d).toInt())
                    listOf(
                        Pair("${folder.videos.size} Videos", R.drawable.ic_video),
                        Pair(MediaScanner.formatSize(folder.totalSizeBytes), R.drawable.ic_storage_chip)
                    ).forEach { (label, iconRes) ->
                        metaPillsRow.addView(TextView(vg.context).apply {
                            text = label
                            textSize = (9.5f * chipScale).coerceIn(7.5f, 14f)
                            typeface = android.graphics.Typeface.DEFAULT_BOLD
                            setTextColor(pillTextColor)
                            gravity = android.view.Gravity.CENTER
                            val dr = androidx.appcompat.content.res.AppCompatResources.getDrawable(vg.context, iconRes)?.mutate()
                            if (dr != null) {
                                dr.setBounds(0, 0, iconSz, iconSz)
                                androidx.core.graphics.drawable.DrawableCompat.setTint(dr, pillIconTint)
                                setCompoundDrawablesRelative(dr, null, null, null)
                                compoundDrawablePadding = (4 * d * chipScale).toInt()
                            }
                            val hPad = (7 * d * chipScale).toInt().coerceAtLeast((5 * d).toInt())
                            setPadding(hPad, 0, hPad, 0)
                            val chipH = (22 * d * chipScale).toInt().coerceIn((16 * d).toInt(), (32 * d).toInt())
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                chipH
                            ).apply { marginEnd = (4 * d).toInt() }
                            val basePill = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                pillColors
                            ).apply {
                                cornerRadius = chipRadPx
                                setStroke(
                                    if (chipBorderA > 0) 1 else 0,
                                    if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, (chipBorderA * 0.6f).toInt())
                                    else androidx.core.graphics.ColorUtils.setAlphaComponent(Color.parseColor("#94A3B8"), (chipBorderA * 0.7f).toInt().coerceIn(0, 220))
                                )
                            }
                            val glossBand = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                intArrayOf(
                                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 48 else 185),
                                    Color.TRANSPARENT
                                )
                            ).apply { cornerRadius = chipRadPx }
                            background = android.graphics.drawable.LayerDrawable(arrayOf(basePill, glossBand)).apply {
                                val pad = (1 * d).toInt().coerceAtLeast(1)
                                setLayerInset(1, pad, pad, pad, (chipH * 0.5f).toInt())
                            }
                            elevation = 3.5f * d
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                outlineSpotShadowColor = if (palette.isDark) Color.BLACK else Color.parseColor("#260F172A")
                                outlineAmbientShadowColor = if (palette.isDark) Color.BLACK else Color.parseColor("#140F172A")
                            }
                        })
                    }

                    vg.clipChildren = false
                    vg.clipToPadding = false
                    cardRoot.setOnClickListener(null)
                    cardRoot.isClickable = false
                    var notch = vg.findViewWithTag<View>("acrylic_top_notch")
                    if (notch == null) {
                        notch = View(vg.context).apply {
                            tag = "acrylic_top_notch"
                            layoutParams = android.widget.LinearLayout.LayoutParams((40 * d).toInt(), (8 * d).toInt()).apply {
                                marginStart = (12 * d).toInt()
                                bottomMargin = (-8 * d).toInt()
                            }
                            translationY = -12f * d
                        }
                        vg.addView(notch, 0)
                    } else {
                        notch.translationY = -12f * d
                    }
                    val groove = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(if (palette.isDark) Color.parseColor("#CC0A0A0D") else Color.parseColor("#FFD2D6DF"), Color.TRANSPARENT)
                    ).apply { cornerRadius = 999f * d }
                    val accentNotch = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                        intArrayOf(accentLight, accent)
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke((0.5f * d).toInt().coerceAtLeast(1), androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 140))
                    }
                    notch.background = android.graphics.drawable.LayerDrawable(arrayOf(groove, accentNotch)).apply {
                        setLayerInset(1, (5 * d).toInt(), (2 * d).toInt(), (5 * d).toInt(), (2 * d).toInt())
                    }
                    notch.elevation = 6f * d
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        notch.outlineSpotShadowColor = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 220)
                        notch.outlineAmbientShadowColor = androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 170)
                    }
                    notch.visibility = View.VISIBLE
                    headerRow.elevation = 0f
                    headerRow.translationZ = 0f
                    headerRow.setPadding(0, 0, 0, 0)
                    headerRow.background = null
                    vg.findViewWithTag<View>("coverflow_pager")?.visibility = View.GONE
                    val largeCarousel = prefs.acrylicFolderRows == 3
                    val deckH = if (largeCarousel) 120 else 84
                    val heroH = if (largeCarousel) 112 else 78
                    val flankW = if (largeCarousel) 122 else 108
                    val flankH = if (largeCarousel) 94 else 66
                    val playSz = if (largeCarousel) 42 else 36
                    val scrimH = if (largeCarousel) 42 else 34
                    var deck = vg.findViewWithTag<android.widget.FrameLayout>("coverflow_deck")
                    if (deck == null) {
                        deck = android.widget.FrameLayout(vg.context).apply {
                            tag = "coverflow_deck"
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (deckH * d).toInt()
                            ).apply {
                                topMargin = (5 * d).toInt()
                            }
                            setPadding((4 * d).toInt(), 0, (4 * d).toInt(), 0)
                            clipChildren = false
                            clipToPadding = false
                        }
                        vg.addView(deck)
                    } else {
                        (deck.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                            height = (deckH * d).toInt()
                            topMargin = (5 * d).toInt()
                        }
                        deck.clipChildren = false
                        deck.clipToPadding = false
                    }
                    if (validVideos.isEmpty()) {
                        deck.visibility = View.GONE
                    } else {
                        deck.visibility = View.VISIBLE
                        deck.removeAllViews()

                        fun makeThumbCard(wDp: Int, hDp: Int, gravity: Int, rotY: Float, elevDp: Float, alphaVal: Float): ImageView {
                            return ImageView(vg.context).apply {
                                scaleType = ImageView.ScaleType.CENTER_CROP
                                layoutParams = android.widget.FrameLayout.LayoutParams(
                                    if (wDp > 0) (wDp * d).toInt() else ViewGroup.LayoutParams.MATCH_PARENT,
                                    (hDp * d).toInt(),
                                    gravity
                                ).apply {
                                    if (wDp == 0) {
                                        marginStart = (48 * d).toInt()
                                        marginEnd = (48 * d).toInt()
                                    } else if (gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK == android.view.Gravity.START) {
                                        marginStart = (6 * d).toInt()
                                    } else {
                                        marginEnd = (6 * d).toInt()
                                    }
                                }
                                val cRad = if (wDp == 0) 12f * d else 10f * d
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    cornerRadius = cRad
                                    setColor(Color.parseColor("#22000000"))
                                }
                                foreground = android.graphics.drawable.GradientDrawable().apply {
                                    cornerRadius = cRad
                                    setColor(Color.TRANSPARENT)
                                    setStroke((2.5f * d).toInt().coerceAtLeast(2), if (palette.isDark) Color.parseColor("#B8FFFFFF") else Color.WHITE)
                                }
                                clipToOutline = true
                                outlineProvider = object : android.view.ViewOutlineProvider() {
                                    override fun getOutline(v: View, outline: android.graphics.Outline) {
                                        outline.setRoundRect(0, 0, v.width, v.height, cRad)
                                    }
                                }
                                rotationY = rotY
                                alpha = alphaVal
                                elevation = elevDp * d
                            }
                        }

                        val heroVid = validVideos[0]
                        val ivHero: ImageView
                        if (prefs.folderCarousel5Card) {
                            fun make5Card(wDp: Int, hDp: Int, sideMarginDp: Int, gravity: Int, elevDp: Float, alphaVal: Float, cornerDp: Float, strokeAlpha: Int): ImageView {
                                return ImageView(vg.context).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        if (wDp > 0) (wDp * d).toInt() else ViewGroup.LayoutParams.MATCH_PARENT,
                                        (hDp * d).toInt(),
                                        gravity
                                    ).apply {
                                        if (wDp == 0) {
                                            marginStart = (sideMarginDp * d).toInt()
                                            marginEnd = (sideMarginDp * d).toInt()
                                        } else if (gravity and android.view.Gravity.HORIZONTAL_GRAVITY_MASK == android.view.Gravity.START) {
                                            marginStart = (sideMarginDp * d).toInt()
                                        } else {
                                            marginEnd = (sideMarginDp * d).toInt()
                                        }
                                    }
                                    val cRad = cornerDp * d
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        cornerRadius = cRad
                                        setColor(Color.parseColor("#22000000"))
                                    }
                                    foreground = android.graphics.drawable.GradientDrawable().apply {
                                        cornerRadius = cRad
                                        setColor(Color.TRANSPARENT)
                                        setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, strokeAlpha))
                                    }
                                    clipToOutline = true
                                    outlineProvider = object : android.view.ViewOutlineProvider() {
                                        override fun getOutline(v: View, outline: android.graphics.Outline) {
                                            outline.setRoundRect(0, 0, v.width, v.height, cRad)
                                        }
                                    }
                                    alpha = alphaVal
                                    elevation = elevDp * d
                                }
                            }

                            val outerH = (heroH * 0.72f).toInt()
                            val innerH = (heroH * 0.86f).toInt()
                            val vInnerL = validVideos[1 % validVideos.size]
                            val vInnerR = validVideos[2 % validVideos.size]
                            val vOuterL = validVideos[3 % validVideos.size]
                            val vOuterR = validVideos[4 % validVideos.size]

                            val ivOuterL = make5Card(78, outerH, 2, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL, 2f, 0.62f, 10f, 105)
                            val ivOuterR = make5Card(78, outerH, 2, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, 2f, 0.62f, 10f, 105)
                            deck.addView(ivOuterL)
                            deck.addView(ivOuterR)

                            val ivInnerL = make5Card(98, innerH, 24, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL, 5f, 0.86f, 12f, 138)
                            val ivInnerR = make5Card(98, innerH, 24, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, 5f, 0.86f, 12f, 138)
                            deck.addView(ivInnerL)
                            deck.addView(ivInnerR)

                            ivHero = make5Card(0, heroH, 52, android.view.Gravity.CENTER, 10f, 1f, 14f, 172)
                            deck.addView(ivHero)

                            CoroutineScope(Dispatchers.Main).launch {
                                MediaScanner.loadThumbnail(vg.context, vOuterL)?.let { ivOuterL.setImageBitmap(it) }
                            }
                            CoroutineScope(Dispatchers.Main).launch {
                                MediaScanner.loadThumbnail(vg.context, vOuterR)?.let { ivOuterR.setImageBitmap(it) }
                            }
                            CoroutineScope(Dispatchers.Main).launch {
                                MediaScanner.loadThumbnail(vg.context, vInnerL)?.let { ivInnerL.setImageBitmap(it) }
                            }
                            CoroutineScope(Dispatchers.Main).launch {
                                MediaScanner.loadThumbnail(vg.context, vInnerR)?.let { ivInnerR.setImageBitmap(it) }
                            }
                        } else {
                            val leftVid = validVideos.getOrNull(1)
                            val rightVid = validVideos.getOrNull(2) ?: leftVid

                            if (leftVid != null) {
                                val ivLeft = makeThumbCard(flankW, flankH, android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL, 14f, 4f, 0.94f)
                                deck.addView(ivLeft)
                                CoroutineScope(Dispatchers.Main).launch {
                                    MediaScanner.loadThumbnail(vg.context, leftVid)?.let { ivLeft.setImageBitmap(it) }
                                }
                            }
                            if (rightVid != null) {
                                val ivRight = makeThumbCard(flankW, flankH, android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, -14f, 4f, 0.94f)
                                deck.addView(ivRight)
                                CoroutineScope(Dispatchers.Main).launch {
                                    MediaScanner.loadThumbnail(vg.context, rightVid)?.let { ivRight.setImageBitmap(it) }
                                }
                            }

                            ivHero = makeThumbCard(0, heroH, android.view.Gravity.CENTER, 0f, 10f, 1f)
                            deck.addView(ivHero)
                        }
                        CoroutineScope(Dispatchers.Main).launch {
                            MediaScanner.loadThumbnail(vg.context, heroVid)?.let { ivHero.setImageBitmap(it) }
                        }

                        val glossOverlay = View(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (heroH * d).toInt(),
                                android.view.Gravity.CENTER
                            ).apply {
                                marginStart = (48 * d).toInt()
                                marginEnd = (48 * d).toInt()
                            }
                            background = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                                intArrayOf(Color.parseColor("#38FFFFFF"), Color.TRANSPARENT, Color.TRANSPARENT)
                            ).apply { cornerRadius = 12f * d }
                            elevation = 10.5f * d
                        }
                        deck.addView(glossOverlay)

                        val scrimView = View(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (scrimH * d).toInt(),
                                android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                            ).apply {
                                marginStart = (48 * d).toInt()
                                marginEnd = (48 * d).toInt()
                                bottomMargin = (3 * d).toInt()
                            }
                            background = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                intArrayOf(Color.TRANSPARENT, Color.parseColor("#99000000"))
                            ).apply {
                                cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, 12f * d, 12f * d, 12f * d, 12f * d)
                            }
                            elevation = 11f * d
                        }
                        deck.addView(scrimView)

                        val ovalOutline = object : android.view.ViewOutlineProvider() {
                            override fun getOutline(v: View, outline: android.graphics.Outline) {
                                outline.setOval(0, 0, v.width, v.height)
                            }
                        }
                        val playCircleContainer = android.widget.FrameLayout(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams((playSz * d).toInt(), (playSz * d).toInt(), android.view.Gravity.CENTER)
                            elevation = 13f * d
                            clipToOutline = true
                            outlineProvider = ovalOutline
                        }
                        val playBlurDisc = View(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            clipToOutline = true
                            outlineProvider = ovalOutline
                            background = android.graphics.drawable.GradientDrawable(
                                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                intArrayOf(Color.parseColor("#78FFFFFF"), Color.parseColor("#30FFFFFF"))
                            ).apply {
                                shape = android.graphics.drawable.GradientDrawable.OVAL
                                setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 90))
                            }
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                setRenderEffect(
                                    android.graphics.RenderEffect.createBlurEffect(
                                        8f * d,
                                        8f * d,
                                        android.graphics.Shader.TileMode.CLAMP
                                    )
                                )
                            }
                        }
                        val playRimRing = View(vg.context).apply {
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            background = android.graphics.drawable.GradientDrawable().apply {
                                shape = android.graphics.drawable.GradientDrawable.OVAL
                                setColor(Color.TRANSPARENT)
                                setStroke(1, androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 110))
                            }
                        }
                        val playIcon = ImageView(vg.context).apply {
                            setImageResource(R.drawable.ic_play)
                            setColorFilter(Color.WHITE)
                            setPadding((9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt())
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        playCircleContainer.addView(playBlurDisc)
                        playCircleContainer.addView(playRimRing)
                        playCircleContainer.addView(playIcon)
                        deck.addView(playCircleContainer)

                        val heroTitleTv = TextView(vg.context).apply {
                            text = heroVid.title
                            textSize = 9.5f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(Color.parseColor("#EEFFFFFF"))
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                            setShadowLayer(3f, 0f, 1f, Color.argb(140, 0, 0, 0))
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                android.view.Gravity.BOTTOM or android.view.Gravity.START
                            ).apply {
                                marginStart = (55 * d).toInt()
                                marginEnd = (96 * d).toInt()
                                bottomMargin = (9 * d).toInt()
                            }
                            elevation = 12f * d
                        }
                        deck.addView(heroTitleTv)

                        val durBadge = TextView(vg.context).apply {
                            text = MediaScanner.formatDuration(heroVid.durationMs)
                            textSize = 9f
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            setTextColor(Color.WHITE)
                            setPadding((5 * d).toInt(), (1.5f * d).toInt(), (5 * d).toInt(), (1.5f * d).toInt())
                            layoutParams = android.widget.FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                android.view.Gravity.BOTTOM or android.view.Gravity.END
                            ).apply {
                                marginEnd = (55 * d).toInt()
                                bottomMargin = (9 * d).toInt()
                            }
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(Color.parseColor("#B3000000"))
                                setStroke((0.8f * d).toInt().coerceAtLeast(1), Color.parseColor("#4DFFFFFF"))
                            }
                            elevation = 12f * d
                        }
                        deck.addView(durBadge)

                        var currentIdx = 0
                        var downX = 0f
                        fun updateDeck(idx: Int, dir: Int = 0) {
                            currentIdx = ((idx % validVideos.size) + validVideos.size) % validVideos.size
                            val hero = validVideos[currentIdx]
                            val left = if (validVideos.size > 1) validVideos[(currentIdx - 1 + validVideos.size) % validVideos.size] else null
                            val right = if (validVideos.size > 1) validVideos[(currentIdx + 1) % validVideos.size] else null
                            heroTitleTv.text = hero.title
                            durBadge.text = MediaScanner.formatDuration(hero.durationMs)
                            if (dir != 0) {
                                ivHero.translationX = dir * 24f * d
                                ivHero.alpha = 0.7f
                                ivHero.animate().translationX(0f).alpha(1f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                            }
                            CoroutineScope(Dispatchers.Main).launch {
                                MediaScanner.loadThumbnail(vg.context, hero)?.let { ivHero.setImageBitmap(it) }
                            }
                            if (left != null) {
                                deck.getChildAt(0)?.let { v ->
                                    if (v is ImageView && v != ivHero) {
                                        CoroutineScope(Dispatchers.Main).launch {
                                            MediaScanner.loadThumbnail(vg.context, left)?.let { v.setImageBitmap(it) }
                                        }
                                    }
                                }
                            }
                            if (right != null) {
                                deck.getChildAt(1)?.let { v ->
                                    if (v is ImageView && v != ivHero) {
                                        CoroutineScope(Dispatchers.Main).launch {
                                            MediaScanner.loadThumbnail(vg.context, right)?.let { v.setImageBitmap(it) }
                                        }
                                    }
                                }
                            }
                        }

                        var downY = 0f
                        var isHorizontalSwipe = false
                        deck.setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                android.view.MotionEvent.ACTION_DOWN -> {
                                    downX = event.x
                                    downY = event.y
                                    isHorizontalSwipe = false
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                    true
                                }
                                android.view.MotionEvent.ACTION_MOVE -> {
                                    val dx = event.x - downX
                                    val dy = event.y - downY
                                    if (!isHorizontalSwipe && kotlin.math.abs(dx) > 10 * d && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                        isHorizontalSwipe = true
                                        v.parent?.requestDisallowInterceptTouchEvent(true)
                                    } else if (!isHorizontalSwipe && kotlin.math.abs(dy) > 16 * d) {
                                        v.parent?.requestDisallowInterceptTouchEvent(false)
                                        return@setOnTouchListener false
                                    }
                                    if (isHorizontalSwipe && validVideos.size > 1) {
                                        val drag = dx * 0.45f
                                        ivHero.translationX = drag
                                        ivHero.alpha = (1f - (kotlin.math.abs(drag) / (180f * d))).coerceIn(0.65f, 1f)
                                    }
                                    true
                                }
                                android.view.MotionEvent.ACTION_UP -> {
                                    val dx = event.x - downX
                                    val dy = event.y - downY
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                    if (kotlin.math.abs(dx) > 32 * d && validVideos.size > 1) {
                                        updateDeck(if (dx < 0) currentIdx + 1 else currentIdx - 1, if (dx < 0) 1 else -1)
                                    } else {
                                        ivHero.animate().translationX(0f).alpha(1f).setDuration(140L).start()
                                        if (kotlin.math.abs(dx) < 14 * d && kotlin.math.abs(dy) < 14 * d) {
                                            onFolderClick(folder)
                                        }
                                    }
                                    true
                                }
                                android.view.MotionEvent.ACTION_CANCEL -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                    ivHero.animate().translationX(0f).alpha(1f).setDuration(140L).start()
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                }
            } else {
                (cardRoot as? ViewGroup)?.findViewWithTag<View>("acrylic_top_notch")?.visibility = View.GONE
                (cardRoot as? ViewGroup)?.findViewWithTag<View>("coverflow_deck")?.visibility = View.GONE
                ThemeEngine.applyFolderCardAppearance(
                    cardRoot,
                    palette,
                    prefs.folderShape,
                    prefs.folderSurfaceStyle,
                    prefs.folderBorderEnabled,
                    customTint = if (isColorful) folderAccent else null
                )
            }
            ThemeEngine.attachSpringTouch(cardRoot, palette.isFluid || isColorful)
            ivFolder.setImageResource(iconRes)
            if (prefs.acrylicFolderCardsEnabled) {
                ivFolder.setColorFilter(Color.WHITE)
                ThemeEngine.applyIconPackToBarIcon(ivFolder, prefs.iconPackStyle)
            } else {
                ivFolder.setColorFilter(folderAccent)
                ThemeEngine.applyIconBadgeShape(
                    iconBadge,
                    ivFolder,
                    prefs.folderShape,
                    prefs.iconPackStyle,
                    folderAccent,
                    prefs.folderBorderEnabled
                )
            }
            tvFolderName.text = folder.name
            tvFolderName.setTextColor(palette.textPrimary)
            val countText = if (folder.videos.size == 1) "1 video" else "${folder.videos.size} videos"
            val hiddenSuffix = if (prefs.isFolderHidden(folder.bucketId)) " • Hidden" else ""
            tvFolderMeta.text = "$countText • ${MediaScanner.formatSize(folder.totalSizeBytes)}$hiddenSuffix"
            tvFolderMeta.setTextColor(palette.textSecondary)

            val hasUnwatched = folder.videos.any { !prefs.isWatched(it.uriString) }
            tvNewBadge.visibility = if (hasUnwatched) View.VISIBLE else View.GONE
            if (hasUnwatched) {
                ThemeEngine.applyPillSurface(tvNewBadge, folderAccent, folderAccent, 999f)
            }
            ThemeEngine.applyFontRecursively(cardRoot, prefs.appFontStyle)
            cardRoot.setOnClickListener { onFolderClick(folder) }
            cardRoot.setOnLongClickListener {
                onFolderLongClick(folder, it)
                true
            }
        }
    }

    companion object {
        private val COLORFUL_PALETTE = intArrayOf(
            Color.parseColor("#FF5A5F"),
            Color.parseColor("#00A699"),
            Color.parseColor("#FC642D"),
            Color.parseColor("#7C4DFF"),
            Color.parseColor("#00B0FF"),
            Color.parseColor("#EC4899"),
            Color.parseColor("#10B981"),
            Color.parseColor("#F59E0B")
        )
        private val COLORFUL_ICONS = intArrayOf(
            R.drawable.ic_folder,
            R.drawable.ic_video,
            R.drawable.ic_avatar_cinema,
            R.drawable.ic_avatar_star,
            R.drawable.ic_headphones,
            R.drawable.ic_stream
        )
        private val FOLDER_DIFF = object : DiffUtil.ItemCallback<VideoFolder>() {
            override fun areItemsTheSame(oldItem: VideoFolder, newItem: VideoFolder) =
                oldItem.bucketId == newItem.bucketId

            override fun areContentsTheSame(oldItem: VideoFolder, newItem: VideoFolder) =
                oldItem == newItem
        }
    }
}

class VideoAdapter(
    private val prefs: PreferencesManager,
    private var palette: ThemePalette,
    private var isGrid: Boolean,
    private val scope: CoroutineScope,
    private val onVideoClick: (VideoItem, Int) -> Unit,
    private val onMoreClick: (VideoItem, View) -> Unit,
    private val onSelectionChanged: ((Int) -> Unit)? = null
) : ListAdapter<VideoItem, RecyclerView.ViewHolder>(VIDEO_DIFF) {

    private var lastStyleKey: String = ""
    var cinematicMode: Boolean = false
    var seriesPlaylistCounts: Map<String, Int> = emptyMap()

    /** Video shown as the "Continue watching" cover. It must be the first item. Clear Lens list only. */
    var continueUri: String? = null
    val selectedUris = LinkedHashSet<String>()
    var isSelectionMode: Boolean = false
        private set

    fun toggleSelection(uriString: String) {
        if (!selectedUris.add(uriString)) {
            selectedUris.remove(uriString)
        }
        isSelectionMode = selectedUris.isNotEmpty()
        notifyDataSetChanged()
        onSelectionChanged?.invoke(selectedUris.size)
    }

    fun clearSelection() {
        if (selectedUris.isEmpty() && !isSelectionMode) return
        selectedUris.clear()
        isSelectionMode = false
        notifyDataSetChanged()
        onSelectionChanged?.invoke(0)
    }

    fun selectAll() {
        selectedUris.clear()
        currentList.forEach { selectedUris.add(it.uriString) }
        isSelectionMode = selectedUris.isNotEmpty()
        notifyDataSetChanged()
        onSelectionChanged?.invoke(selectedUris.size)
    }

    fun getSelectedVideos(): List<VideoItem> =
        currentList.filter { it.uriString in selectedUris }

    fun submit(list: List<VideoItem>, newPalette: ThemePalette, gridMode: Boolean) {
        val styleKey = "${newPalette.hashCode()}|$gridMode|${prefs.videoGridColumns}|${prefs.progressThicknessDp}|${prefs.showVideoProMeta}|${prefs.appFontStyle}|${prefs.videoCardBorderAlpha}|${prefs.videoPillSizePct}|${prefs.videoPillRadiusDp}|${prefs.videoFooterRadiusDp}|${prefs.videoResumePillRadiusDp}|${prefs.videoFrostBlurPct}|${prefs.videoFrostHeightDp}|${prefs.videoCardHeightPct}|${prefs.videoPillBgStyle}|${prefs.videoResumePillSizePct}|${prefs.videoSizePillEnabled}|${prefs.clearVideoList}|$continueUri|${prefs.liquidGlassTabsEnabled}|${prefs.clearLensEnabled}|${prefs.playerLiquidGlassIntensityPct}|${prefs.playerLiquidGlassBorderPct}"
        val layoutChanged = styleKey != lastStyleKey
        lastStyleKey = styleKey
        palette = newPalette
        isGrid = gridMode
        submitList(list) {
            if (layoutChanged) notifyDataSetChanged()
        }
    }

    override fun getItemViewType(position: Int): Int = if (prefs.clearVideoListActive) {
        if (position == 0 && getItem(position).uriString == continueUri) 4 else 3
    } else if (cinematicMode) 2 else if (isGrid) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        if (viewType >= 3) {
            val actions = VideoCardActions(
                open = { video -> onVideoClick(video, currentList.indexOfFirst { it.uriString == video.uriString }) },
                select = { toggleSelection(it.uriString) },
                menu = onMoreClick,
                collapseChanged = { notifyDataSetChanged() }
            )
            return if (viewType == 4) ClearVideoHeroVH(parent, prefs, scope, actions) else ClearVideoRowVH(parent, prefs, scope, actions)
        }
        return when (viewType) {
            2 -> CinematicVH(ItemVideoCinematicBinding.inflate(inflater, parent, false))
            1 -> GridVH(ItemVideoGridBinding.inflate(inflater, parent, false))
            else -> ListVH(ItemVideoBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        val selection = CardSelection(isSelectionMode, item.uriString in selectedUris)
        when (holder) {
            is ClearVideoHeroVH -> holder.bind(item, palette, selection)
            is ClearVideoRowVH -> holder.bind(item, palette, seriesPlaylistCounts[item.uriString] ?: 0, selection)
            is CinematicVH -> holder.bind(item, position)
            is ListVH -> holder.bind(item, position)
            is GridVH -> holder.bind(item, position)
        }
    }

    inner class CinematicVH(private val b: ItemVideoCinematicBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null
        private var fpsJob: Job? = null

        init {
            ClearLensKit.keepDrawn(b.cardRoot)
        }

        fun bind(video: VideoItem, pos: Int) {
            val d = b.root.resources.displayMetrics.density
            val cols = prefs.videoGridColumns.coerceIn(1, 3)
            val isCompact = cols >= 2
            val sideMargin = if (isCompact) (5 * d).toInt() else (12 * d).toInt()
            val botMargin = if (isCompact) (10 * d).toInt() else (12 * d).toInt()
            (b.cardRoot.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                marginStart = sideMargin
                marginEnd = sideMargin
                bottomMargin = botMargin
            }
            val totalGap = if (isCompact) (20 * d).toInt() else (24 * d).toInt()
            val targetW = (b.root.resources.displayMetrics.widthPixels - totalGap) / cols
            val isVideoCollapsedPreview = prefs.isVideoCollapsed(video.uriString)
            val targetH = if (isVideoCollapsedPreview) {
                (70 * d).toInt()
            } else {
                val baseH = if (isCompact) {
                    (targetW * 0.88f).toInt().coerceIn((152 * d).toInt(), (182 * d).toInt())
                } else {
                    (targetW * 9f / 16f).toInt().coerceAtLeast((196 * d).toInt())
                }
                val styledH = if (prefs.folderCarouselStyle >= 1) (baseH * 0.77f).toInt().coerceAtLeast((140 * d).toInt()) else baseH
                (styledH * (prefs.videoCardHeightPct.coerceIn(60, 140) / 100f)).toInt().coerceAtLeast((110 * d).toInt())
            }
            val vBorder = prefs.videoCardBorderAlpha.coerceIn(0, 220)
            b.cardRoot.foreground = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = (if (isCompact) 16f else 18f) * d
                setColor(Color.TRANSPARENT)
                setStroke(
                    if (vBorder > 0) 1 else 0,
                    if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, vBorder)
                    else ColorUtils.setAlphaComponent(Color.BLACK, (vBorder * 0.55f).toInt())
                )
            }
            b.ivThumb.layoutParams = b.ivThumb.layoutParams.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = targetH
            }
            b.cardRoot.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = (if (isCompact) 16f else 18f) * d
                setColor(Color.parseColor("#141416"))
            }
            b.cardRoot.clipToOutline = true
            b.cardRoot.elevation = if (palette.isDark) 0f else 2f * d
            b.scrimOverlay.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#1A000000"), Color.TRANSPARENT, Color.parseColor("#33000000"))
            )

            // Inset Elevated Glass Footer with live 30% frosted blur over the thumbnail
            val accent = palette.primary
            val footerCorner = if (isCompact) 13f * d else 16f * d
            (b.glassFooter.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                val fm = if (isCompact) (5 * d).toInt() else (8 * d).toInt()
                marginStart = fm
                marginEnd = fm
                bottomMargin = fm
            }
            val vFrostPad = (prefs.videoFrostHeightDp.coerceIn(2, 28) * d).toInt()
            val vBlurFactor = (prefs.videoFrostBlurPct.coerceIn(0, 100) / 65f).coerceIn(0f, 1.55f)
            (b.glassFooter.getChildAt(0) as? ViewGroup)?.setPadding(
                if (isCompact) (8 * d).toInt() else (12 * d).toInt(),
                vFrostPad,
                if (isCompact) (6 * d).toInt() else (10 * d).toInt(),
                (vFrostPad - (1 * d).toInt()).coerceAtLeast((2 * d).toInt())
            )
            val vLiquid = prefs.liquidGlassTabsEnabled
            val vGlassAmt = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f
            val vGlassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f
            val vEffBorder = if (vLiquid) (vGlassBorder * 210f).toInt().coerceIn(0, 235) else vBorder.coerceIn(0, 220)
            val vTopAlpha = if (vLiquid) {
                ((if (palette.isDark) 34 else 58) + (28 * vGlassAmt)).toInt().coerceIn(0, 195)
            } else {
                ((if (palette.isDark) 52 else 74) * vBlurFactor).toInt().coerceIn(0, 180)
            }
            val vBotAlpha = if (vLiquid) {
                ((if (palette.isDark) 62 else 54) + (22 * vGlassAmt)).toInt().coerceIn(0, 200)
            } else {
                ((if (palette.isDark) 82 else 68) * vBlurFactor).toInt().coerceIn(0, 195)
            }
            val footerDrawable = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
                targetView = b.glassFooter,
                backdropSourceProvider = { b.ivThumb },
                cornerRadiusPx = prefs.videoFooterRadiusDp.coerceIn(0, 32) * d,
                tintTop = ColorUtils.setAlphaComponent(Color.WHITE, vTopAlpha),
                tintBottom = ColorUtils.setAlphaComponent(
                    Color.parseColor(if (palette.isDark) "#181C24" else "#202630"),
                    vBotAlpha
                ),
                strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, vEffBorder),
                strokeWidthPx = if (vEffBorder > 0) (if (vLiquid) 1.25f * d else 1f) else 0f,
                fallbackBgColor = ColorUtils.setAlphaComponent(Color.parseColor("#2A2F3A"), (120 * vBlurFactor).toInt().coerceIn(0, 180)),
                aggressive = vLiquid,
                liquidGlass = vLiquid,
                glassIntensity = vGlassAmt,
                glassBorder = vGlassBorder,
                clearStill = true
            )
            b.glassFooter.background = footerDrawable
            b.glassFooter.elevation = 6f * d
            b.glassFooter.translationZ = 6f * d
            b.glassFooter.clipToOutline = true

            // Frosted glass halo backing ring behind Play / Resume buttons
            val isHeroResume = prefs.getSavedPosition(video.uriString) > 1500L && video.durationMs > 0L
            val savedMs = prefs.getSavedPosition(video.uriString)
            val isUnwatched = !prefs.isWatched(video.uriString) && !isHeroResume
            val vPillScale = prefs.videoPillSizePct.coerceIn(70, 130) / 100f
            val haloPad = ((if (isCompact) 3f else 5f) * d * vPillScale).toInt().coerceAtLeast((2 * d).toInt())
            b.actionHalo.scaleX = 1f
            b.actionHalo.scaleY = 1f
            b.actionHalo.setPadding(haloPad, haloPad, haloPad, haloPad)
            b.actionHalo.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, 56),
                    ColorUtils.setAlphaComponent(Color.WHITE, 26)
                )
            ).apply {
                shape = if (isHeroResume) android.graphics.drawable.GradientDrawable.RECTANGLE else android.graphics.drawable.GradientDrawable.OVAL
                if (isHeroResume) {
                    cornerRadius = prefs.videoResumePillRadiusDp.coerceIn(0, 32) * d
                }
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 140))
            }

            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.textSize = if (isCompact) 10.5f else 13f
            b.tvVideoTitle.maxLines = 2
            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            val showSizePill = prefs.videoSizePillEnabled
            val existingSizePill = b.leftBadgesGroup.findViewWithTag<TextView>("video_size_pill")
            if (showSizePill) {
                val szPill = existingSizePill ?: TextView(b.root.context).apply {
                    tag = "video_size_pill"
                    maxLines = 1
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    b.leftBadgesGroup.addView(this)
                }
                szPill.visibility = View.VISIBLE
                (szPill.layoutParams as? android.widget.LinearLayout.LayoutParams)?.apply {
                    marginStart = if (isUnwatched) (6 * d).toInt() else 0
                }
                szPill.text = sizeText
                szPill.textSize = ((if (isCompact) 9.5f else 11f) * 1.12f * vPillScale).coerceIn(9f, 18f)
                val spH = ((if (isCompact) 7f else 9f) * 1.12f * d * vPillScale).toInt()
                val spV = ((if (isCompact) 2.5f else 3.5f) * 1.12f * d * vPillScale).toInt()
                szPill.setPadding(spH, spV, spH, spV)
                szPill.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, ((if (palette.isDark) 78 else 96) * vBlurFactor).toInt().coerceIn(48, 165)),
                        ColorUtils.setAlphaComponent(Color.parseColor("#CBD5E1"), ((if (palette.isDark) 42 else 58) * vBlurFactor).toInt().coerceIn(26, 120))
                    )
                ).apply {
                    cornerRadius = prefs.videoPillRadiusDp.coerceIn(0, 32) * d
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, vBorder.coerceIn(64, 190)))
                }
            } else {
                existingSizePill?.visibility = View.GONE
            }
            b.tvVideoMeta.textSize = if (isCompact) 8.5f else 10.5f
            b.tvVideoMeta.text = if (isCompact) {
                if (showSizePill) video.resolutionBadge else "${video.resolutionBadge} • $sizeText"
            } else {
                if (showSizePill) "${video.resolutionBadge} • ${video.folderName}" else "${video.resolutionBadge} • $sizeText • ${video.folderName}"
            }
            fpsJob?.cancel()
            fpsJob = scope.launch(Dispatchers.Main) {
                val fps = MediaScanner.loadVideoFps(b.root.context, video)
                if (fps > 0 && b.ivThumb.tag == video.id) {
                    b.tvVideoMeta.text = if (isCompact) {
                        "${video.resolutionBadge} • ${fps}fps"
                    } else {
                        if (showSizePill) "${video.resolutionBadge} • ${fps}fps • ${video.folderName}"
                        else "${video.resolutionBadge} • ${fps}fps • $sizeText • ${video.folderName}"
                    }
                }
            }

            val topMargin = if (isCompact) (6 * d).toInt() else (10 * d).toInt()
            (b.tvTopBadge.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(topMargin, topMargin, topMargin, topMargin)
            (b.btnMore.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                val moreSz = if (isCompact) (26 * d).toInt() else (30 * d).toInt()
                width = moreSz
                height = moreSz
                setMargins(topMargin, topMargin, topMargin, topMargin)
            }
            b.btnMore.setPadding(if (isCompact) (5 * d).toInt() else (6 * d).toInt(), if (isCompact) (5 * d).toInt() else (6 * d).toInt(), if (isCompact) (5 * d).toInt() else (6 * d).toInt(), if (isCompact) (5 * d).toInt() else (6 * d).toInt())
            b.midBadgesRow.setPadding(
                if (isCompact) (6 * d).toInt() else (10 * d).toInt(),
                0,
                if (isCompact) (6 * d).toInt() else (10 * d).toInt(),
                if (isCompact) (4 * d).toInt() else (6 * d).toInt()
            )
            (b.progressWatched.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                val pm = if (isCompact) (7 * d).toInt() else (12 * d).toInt()
                marginStart = pm
                marginEnd = pm
                bottomMargin = if (isCompact) (6 * d).toInt() else (9 * d).toInt()
            }

            if (isHeroResume) {
                b.tvTopBadge.text = if (isCompact) "▶ RESUME" else "▶  CONTINUE WATCHING"
                b.tvTopBadge.textSize = if (isCompact) 8f else 10f
                b.tvTopBadge.setPadding(
                    if (isCompact) (7 * d).toInt() else (10 * d).toInt(),
                    if (isCompact) (3 * d).toInt() else (4 * d).toInt(),
                    if (isCompact) (7 * d).toInt() else (10 * d).toInt(),
                    if (isCompact) (3 * d).toInt() else (4 * d).toInt()
                )
                b.tvTopBadge.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(Color.parseColor("#88000000"))
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 78))
                }
                b.midBadgesRow.visibility = View.VISIBLE
                val collapsedPlaylistCount = seriesPlaylistCounts[video.uriString]
                if (collapsedPlaylistCount != null && collapsedPlaylistCount > 1) {
                    b.tvNewBadge.text = "Playlist"
                    b.tvNewBadge.visibility = View.VISIBLE
                    b.tvNewBadge.textSize = if (isCompact) 9.5f else 11.2f
                    b.tvNewBadge.setTextColor(Color.WHITE)
                    b.tvNewBadge.layoutParams = (b.tvNewBadge.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                        marginEnd = (5 * d).toInt()
                    } ?: b.tvNewBadge.layoutParams
                    b.tvNewBadge.background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 999f * d
                        setColor(Color.parseColor("#88000000"))
                        setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 78))
                    }
                    b.tvNewBadge.elevation = 0f
                    val countPill = (b.leftBadgesGroup.findViewWithTag<TextView>("playlist_count_pill")) ?: TextView(b.leftBadgesGroup.context).apply {
                        tag = "playlist_count_pill"
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = (5 * d).toInt() }
                        b.leftBadgesGroup.addView(this)
                    }
                    countPill.text = "$collapsedPlaylistCount Videos"
                    countPill.textSize = if (isCompact) 9.5f else 11.2f
                    countPill.background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(Color.WHITE, 46),
                            ColorUtils.setAlphaComponent(Color.WHITE, 22)
                        )
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 90))
                    }
                    countPill.visibility = View.VISIBLE
                } else {
                    b.tvNewBadge.visibility = View.GONE
                    b.leftBadgesGroup.findViewWithTag<TextView>("playlist_count_pill")?.visibility = View.GONE
                }
                b.tvDuration.visibility = View.VISIBLE
                b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
                b.tvDuration.textSize = if (isCompact) 10.2f else 12.6f
                b.tvDuration.setPadding(
                    if (isCompact) (8.5f * d).toInt() else (11f * d).toInt(),
                    if (isCompact) (3f * d).toInt() else (4f * d).toInt(),
                    if (isCompact) (8.5f * d).toInt() else (11f * d).toInt(),
                    if (isCompact) (3f * d).toInt() else (4f * d).toInt()
                )
                b.tvDuration.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 8f * d
                    setColor(Color.parseColor("#88000000"))
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 52))
                }
                b.ivPlayCircle.visibility = View.GONE
                b.tvActionPill.visibility = View.VISIBLE
                b.tvActionPill.text = if (isCompact) {
                    "▶ ${MediaScanner.formatDuration(savedMs)}"
                } else {
                    "▶  Resume • ${MediaScanner.formatDuration(savedMs)}"
                }
                val rScale = prefs.videoResumePillSizePct.coerceIn(70, 130) / 100f
                b.tvActionPill.textSize = ((if (isCompact) 9f else 11.5f) * rScale).coerceIn(7.5f, 14f)
                val rPadH = ((if (isCompact) 8f else 14f) * d * rScale).toInt().coerceAtMost((18 * d).toInt())
                b.tvActionPill.setPadding(rPadH, 0, rPadH, 0)
                b.tvActionPill.maxWidth = (targetW * if (isCompact) 0.56f else 0.44f).toInt()
                b.tvActionPill.ellipsize = android.text.TextUtils.TruncateAt.END
                b.tvActionPill.layoutParams = b.tvActionPill.layoutParams.apply {
                    height = ((if (isCompact) 26f else 34f) * d * rScale).toInt().coerceIn((20 * d).toInt(), (44 * d).toInt())
                }
                b.tvActionPill.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(accent)
                }
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progressDrawable = ThemeEngine.createProgressDrawable(
                    d,
                    3,
                    accent,
                    ColorUtils.setAlphaComponent(Color.WHITE, 56)
                )
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.tvTopBadge.text = video.resolutionBadge
                b.tvTopBadge.textSize = ((if (isCompact) 9.5f else 11f) * 1.12f * vPillScale).coerceIn(9f, 18f)
                val qH = ((if (isCompact) 7f else 9f) * 1.12f * d * vPillScale).toInt()
                val qV = ((if (isCompact) 2.5f else 3.5f) * 1.12f * d * vPillScale).toInt()
                b.tvTopBadge.setPadding(qH, qV, qH, qV)
                b.tvTopBadge.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, ((if (palette.isDark) 78 else 96) * vBlurFactor).toInt().coerceIn(48, 165)),
                        ColorUtils.setAlphaComponent(Color.parseColor("#CBD5E1"), ((if (palette.isDark) 42 else 58) * vBlurFactor).toInt().coerceIn(26, 120))
                    )
                ).apply {
                    cornerRadius = prefs.videoPillRadiusDp.coerceIn(0, 32) * d
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, vBorder.coerceIn(64, 190)))
                }
                b.midBadgesRow.visibility = View.VISIBLE
                val playlistCount = seriesPlaylistCounts[video.uriString]
                if (playlistCount != null && playlistCount > 1) {
                    b.tvNewBadge.text = "Playlist"
                    b.tvNewBadge.visibility = View.VISIBLE
                    b.tvNewBadge.textSize = if (isCompact) 9.5f else 11.2f
                    b.tvNewBadge.setTextColor(Color.WHITE)
                    b.tvNewBadge.layoutParams = (b.tvNewBadge.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                        marginEnd = (5 * d).toInt()
                    } ?: b.tvNewBadge.layoutParams
                    b.tvNewBadge.background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 999f * d
                        setColor(Color.parseColor("#88000000"))
                        setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 78))
                    }
                    b.tvNewBadge.elevation = 0f
                    val countPill = (b.leftBadgesGroup.findViewWithTag<TextView>("playlist_count_pill")) ?: TextView(b.leftBadgesGroup.context).apply {
                        tag = "playlist_count_pill"
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding((8 * d).toInt(), (3 * d).toInt(), (8 * d).toInt(), (3 * d).toInt())
                        layoutParams = android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = (5 * d).toInt() }
                        b.leftBadgesGroup.addView(this)
                    }
                    countPill.text = "$playlistCount Videos"
                    countPill.textSize = if (isCompact) 9.5f else 11.2f
                    countPill.background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(
                            ColorUtils.setAlphaComponent(Color.WHITE, 46),
                            ColorUtils.setAlphaComponent(Color.WHITE, 22)
                        )
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 90))
                    }
                    countPill.visibility = View.VISIBLE
                } else {
                    b.leftBadgesGroup.findViewWithTag<TextView>("playlist_count_pill")?.visibility = View.GONE
                    b.tvNewBadge.text = "NEW"
                    b.tvNewBadge.visibility = if (isUnwatched) View.VISIBLE else View.GONE
                    b.tvNewBadge.textSize = if (isCompact) 8.5f else 10f
                    b.tvNewBadge.background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 999f * d
                        setColor(accent)
                    }
                    b.tvNewBadge.elevation = 6f * d
                }
                b.tvDuration.visibility = View.VISIBLE
                b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
                b.tvDuration.textSize = if (isCompact) 10.2f else 12.6f
                b.tvDuration.setPadding(
                    (if (isCompact) 8.5f else 11f * d).toInt().let { if (isCompact) (8.5f * d).toInt() else (11f * d).toInt() },
                    if (isCompact) (3f * d).toInt() else (4f * d).toInt(),
                    if (isCompact) (8.5f * d).toInt() else (11f * d).toInt(),
                    if (isCompact) (3f * d).toInt() else (4f * d).toInt()
                )
                b.tvDuration.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 8f * d
                    setColor(Color.parseColor("#88000000"))
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 52))
                }
                b.tvActionPill.visibility = View.GONE
                b.ivPlayCircle.visibility = View.VISIBLE
                val playSz = if (isCompact) (28 * d).toInt() else (38 * d).toInt()
                val playPad = if (isCompact) (7 * d).toInt() else (10 * d).toInt()
                b.ivPlayCircle.layoutParams = b.ivPlayCircle.layoutParams.apply {
                    width = playSz
                    height = playSz
                }
                b.ivPlayCircle.setPadding(playPad, playPad, playPad, playPad)
                b.ivPlayCircle.background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(accent)
                }
                b.ivPlayCircle.setColorFilter(Color.WHITE)
                b.progressWatched.visibility = View.GONE
            }

            b.btnMore.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#66000000"))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 64))
            }
            b.btnMore.setColorFilter(Color.WHITE)

            if (isVideoCollapsedPreview) {
                b.ivThumb.visibility = View.VISIBLE
                b.scrimOverlay.visibility = View.VISIBLE
                b.tvTopBadge.visibility = View.GONE
                b.midBadgesRow.visibility = View.GONE
                b.btnMore.visibility = View.VISIBLE
                b.btnMore.elevation = 8f * d
                (b.glassFooter.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    marginStart = (5 * d).toInt()
                    marginEnd = (42 * d).toInt()
                    this.topMargin = (5 * d).toInt()
                    bottomMargin = (5 * d).toInt()
                }
                b.cardRoot.setPadding(0, 0, 0, 0)
            } else {
                b.ivThumb.visibility = View.VISIBLE
                b.scrimOverlay.visibility = View.VISIBLE
                b.tvTopBadge.visibility = View.VISIBLE
                (b.glassFooter.layoutParams as? ViewGroup.MarginLayoutParams)?.apply {
                    val fm = if (isCompact) (5 * d).toInt() else (8 * d).toInt()
                    marginStart = fm
                    marginEnd = fm
                    this.topMargin = 0
                    bottomMargin = fm
                }
            }
            // Short cards cannot fit the top badge, the menu button and the badge row, so Clear Lens drops the
            // badge (its text is already in the title bar) and moves the duration beside the menu button.
            val tightCard = prefs.clearLensEnabled && !isVideoCollapsedPreview && targetH < (150 * d).toInt()
            if (tightCard && video.uriString !in selectedUris) b.tvTopBadge.visibility = View.GONE
            (b.tvDuration.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                val end = if (tightCard) b.btnMore.layoutParams.width + (6 * d).toInt() else 0
                if (lp.marginEnd != end) {
                    lp.marginEnd = end
                    b.tvDuration.layoutParams = lp
                }
            }
            b.ivThumb.setImageDrawable(null)
            thumbJob?.cancel()
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    MediaScanner.loadThumbnail(b.root.context, video)
                }
                if (bmp != null) {
                    b.ivThumb.setImageBitmap(bmp)
                    b.ivThumb.post {
                        footerDrawable.forceRefresh()
                        b.glassFooter.invalidate()
                    }
                }
            }
            val isSelected = video.uriString in selectedUris
            b.cardRoot.alpha = if (isSelectionMode && !isSelected) 0.58f else 1.0f
            if (isSelected) {
                b.cardRoot.foreground = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = (if (isCompact) 16f else 18f) * d
                    setColor(ColorUtils.setAlphaComponent(accent, 42))
                    setStroke((3f * d).toInt().coerceAtLeast(3), accent)
                }
                b.tvTopBadge.text = "✓  SELECTED"
                b.tvTopBadge.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(accent)
                }
            }

            b.cardRoot.setOnClickListener {
                if (isSelectionMode) toggleSelection(video.uriString) else onVideoClick(video, pos)
            }
            b.cardRoot.setOnLongClickListener {
                toggleSelection(video.uriString)
                true
            }
            var vDotTapCount = 0
            var vLastDotTapMs = 0L
            val vTapHandler = android.os.Handler(android.os.Looper.getMainLooper())
            var vPendingTap: Runnable? = null
            b.btnMore.setOnClickListener { btn ->
                val now = android.os.SystemClock.uptimeMillis()
                vDotTapCount = if (now - vLastDotTapMs < 450L) vDotTapCount + 1 else 1
                vLastDotTapMs = now
                vPendingTap?.let { vTapHandler.removeCallbacks(it) }
                if (vDotTapCount >= 3) {
                    vDotTapCount = 0
                    btn.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    prefs.setVideoCollapsed(video.uriString, !isVideoCollapsedPreview)
                    notifyDataSetChanged()
                } else {
                    val r = Runnable {
                        if (vDotTapCount == 1) onMoreClick(video, btn)
                        vDotTapCount = 0
                    }
                    vPendingTap = r
                    vTapHandler.postDelayed(r, 340L)
                }
            }
        }
    }

    inner class ListVH(private val b: ItemVideoBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null
        private var fpsJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette, showBorder = true)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(palette.textPrimary)

            val showPro = prefs.showVideoProMeta
            b.tvResolution.visibility = if (showPro) View.VISIBLE else View.GONE
            b.tvResolution.text = video.resolutionBadge
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)

            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.text = if (showPro) {
                "${video.resolutionBadge} • $sizeText • ${video.folderName}"
            } else {
                video.folderName
            }
            b.tvVideoMeta.setTextColor(palette.textSecondary)

            val watched = prefs.isWatched(video.uriString)
            b.tvNewTag.visibility = if (!watched) View.VISIBLE else View.GONE
            if (!watched) {
                ThemeEngine.applyPillSurface(b.tvNewTag, palette.primary, palette.primary, 999f)
            }

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                val d = b.root.resources.displayMetrics.density
                val thicknessDp = prefs.progressThicknessDp
                b.progressWatched.layoutParams = b.progressWatched.layoutParams.apply {
                    height = (thicknessDp * d).toInt().coerceAtLeast(2)
                }
                b.progressWatched.progressDrawable = ThemeEngine.createProgressDrawable(
                    d,
                    thicknessDp,
                    palette.primary,
                    ColorUtils.setAlphaComponent(palette.textSecondary, 48)
                )
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.progressWatched.visibility = View.GONE
            }
            ThemeEngine.applyFontRecursively(b.cardRoot, prefs.appFontStyle)

            val isSelected = video.uriString in selectedUris
            b.cardRoot.alpha = if (isSelectionMode && !isSelected) 0.72f else 1.0f
            if (isSelected) {
                ThemeEngine.applyPillSurface(
                    b.cardRoot,
                    androidx.core.graphics.ColorUtils.setAlphaComponent(palette.primary, 48),
                    palette.primary,
                    palette.cornerRadiusDp,
                    palette.primary
                )
            }
            b.btnFavorite.visibility = View.GONE
            b.btnMore.setColorFilter(palette.textSecondary)
            ThemeEngine.applyIconPackToBarIcon(b.btnMore, prefs.iconPackStyle)
            b.btnMore.setOnClickListener { onMoreClick(video, it) }
            b.cardRoot.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(video.uriString)
                } else {
                    onVideoClick(video, pos)
                }
            }
            b.cardRoot.setOnLongClickListener {
                toggleSelection(video.uriString)
                true
            }

            thumbJob?.cancel()
            b.ivThumb.setImageResource(R.drawable.ic_video)
            b.ivThumb.tag = video.id
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = MediaScanner.loadThumbnail(b.root.context, video)
                if (bmp != null && b.ivThumb.tag == video.id) {
                    b.ivThumb.setImageBitmap(bmp)
                }
            }

            fpsJob?.cancel()
            if (showPro) {
                fpsJob = scope.launch(Dispatchers.Main) {
                    val fps = MediaScanner.loadVideoFps(b.root.context, video)
                    if (fps > 0 && b.ivThumb.tag == video.id) {
                        b.tvVideoMeta.text = "${video.resolutionBadge} • ${fps}fps • $sizeText • ${video.folderName}"
                    }
                }
            }
        }

        private fun updateFavIcon(fav: Boolean) {
            b.btnFavorite.setImageResource(if (fav) R.drawable.ic_favorite else R.drawable.ic_favorite_border)
            b.btnFavorite.setColorFilter(if (fav) palette.primary else palette.textSecondary)
        }
    }

    inner class GridVH(private val b: ItemVideoGridBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null
        private var fpsJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette, cornerDp = if (cinematicMode) 18f else palette.cornerRadiusDp, showBorder = true)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            val d = b.root.resources.displayMetrics.density
            if (cinematicMode) {
                b.cardRoot.setPadding(0, 0, 0, 0)
                b.cardRoot.clipToOutline = true
                val targetW = b.root.resources.displayMetrics.widthPixels - (32 * d).toInt()
                b.ivThumb.layoutParams = b.ivThumb.layoutParams.apply {
                    width = ViewGroup.LayoutParams.MATCH_PARENT
                    height = (targetW * 9f / 16f).toInt().coerceAtLeast((180 * d).toInt())
                }
                b.cardRoot.elevation = if (palette.isDark) 0f else 4f * d
                val textParent = b.tvVideoTitle.parent as? ViewGroup
                textParent?.setBackgroundColor(Color.parseColor("#99000000"))
                textParent?.setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            }
            b.tvVideoTitle.text = video.title
            b.tvVideoTitle.setTextColor(if (cinematicMode) Color.WHITE else palette.textPrimary)

            val showPro = prefs.showVideoProMeta
            b.tvResolution.visibility = if (showPro) View.VISIBLE else View.GONE
            b.tvResolution.text = video.resolutionBadge
            b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.text = if (showPro) "${video.resolutionBadge} • $sizeText" else video.folderName
            b.tvVideoMeta.setTextColor(if (cinematicMode) Color.parseColor("#D4D4D8") else palette.textSecondary)

            val savedMs = prefs.getSavedPosition(video.uriString)
            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                val thicknessDp = if (cinematicMode) 3 else prefs.progressThicknessDp
                val barColor = if (cinematicMode) Color.parseColor("#E11D48") else palette.primary
                b.progressWatched.layoutParams = (b.progressWatched.layoutParams as ViewGroup.MarginLayoutParams).apply {
                    width = ViewGroup.LayoutParams.MATCH_PARENT
                    height = (thicknessDp * d).toInt().coerceAtLeast(2)
                    if (cinematicMode) setMargins(0, 0, 0, 0)
                }
                b.progressWatched.progressDrawable = ThemeEngine.createProgressDrawable(
                    d,
                    thicknessDp,
                    barColor,
                    ColorUtils.setAlphaComponent(palette.textSecondary, 48)
                )
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.progressWatched.visibility = View.GONE
            }
            ThemeEngine.applyFontRecursively(b.cardRoot, prefs.appFontStyle)

            val isSelected = video.uriString in selectedUris
            b.cardRoot.alpha = if (isSelectionMode && !isSelected) 0.72f else 1.0f
            if (isSelected) {
                ThemeEngine.applyPillSurface(
                    b.cardRoot,
                    androidx.core.graphics.ColorUtils.setAlphaComponent(palette.primary, 48),
                    palette.primary,
                    palette.cornerRadiusDp,
                    palette.primary
                )
            }
            b.btnMore.setColorFilter(palette.textSecondary)
            b.btnMore.setOnClickListener { onMoreClick(video, it) }
            b.cardRoot.setOnClickListener {
                if (isSelectionMode) {
                    toggleSelection(video.uriString)
                } else {
                    onVideoClick(video, pos)
                }
            }
            b.cardRoot.setOnLongClickListener {
                toggleSelection(video.uriString)
                true
            }

            thumbJob?.cancel()
            b.ivThumb.setImageResource(R.drawable.ic_video)
            b.ivThumb.tag = video.id
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = MediaScanner.loadThumbnail(b.root.context, video)
                if (bmp != null && b.ivThumb.tag == video.id) {
                    b.ivThumb.setImageBitmap(bmp)
                }
            }

            fpsJob?.cancel()
            if (showPro) {
                fpsJob = scope.launch(Dispatchers.Main) {
                    val fps = MediaScanner.loadVideoFps(b.root.context, video)
                    if (fps > 0 && b.ivThumb.tag == video.id) {
                        b.tvVideoMeta.text = "${fps}fps • $sizeText"
                    }
                }
            }
        }
    }

    companion object {
        private val VIDEO_DIFF = object : DiffUtil.ItemCallback<VideoItem>() {
            override fun areItemsTheSame(oldItem: VideoItem, newItem: VideoItem) =
                oldItem.id == newItem.id && oldItem.uriString == newItem.uriString

            override fun areContentsTheSame(oldItem: VideoItem, newItem: VideoItem) =
                oldItem == newItem
        }
    }
}

class StreamAdapter(
    private var palette: ThemePalette,
    private val onPlay: (StreamEntry) -> Unit,
    private val onDelete: (StreamEntry) -> Unit
) : ListAdapter<StreamEntry, StreamAdapter.StreamVH>(STREAM_DIFF) {

    fun submit(list: List<StreamEntry>, newPalette: ThemePalette) {
        val themeChanged = palette != newPalette
        palette = newPalette
        submitList(list) {
            if (themeChanged) notifyDataSetChanged()
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StreamVH {
        return StreamVH(ItemStreamBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: StreamVH, position: Int) {
        holder.bind(getItem(position))
    }

    inner class StreamVH(private val b: ItemStreamBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(entry: StreamEntry) {
            ThemeEngine.applyCardSurface(b.cardRoot, palette)
            ThemeEngine.attachSpringTouch(b.cardRoot, palette.isFluid)
            b.ivStreamIcon.setColorFilter(palette.primary)
            b.tvStreamTitle.text = entry.title
            b.tvStreamTitle.setTextColor(palette.textPrimary)
            b.tvStreamUrl.text = entry.url
            b.tvStreamUrl.setTextColor(palette.textSecondary)
            b.btnDeleteStream.setColorFilter(palette.textSecondary)
            b.cardRoot.setOnClickListener { onPlay(entry) }
            b.btnDeleteStream.setOnClickListener { onDelete(entry) }
        }
    }

    companion object {
        private val STREAM_DIFF = object : DiffUtil.ItemCallback<StreamEntry>() {
            override fun areItemsTheSame(oldItem: StreamEntry, newItem: StreamEntry) =
                oldItem.url == newItem.url

            override fun areContentsTheSame(oldItem: StreamEntry, newItem: StreamEntry) =
                oldItem == newItem
        }
    }
}
