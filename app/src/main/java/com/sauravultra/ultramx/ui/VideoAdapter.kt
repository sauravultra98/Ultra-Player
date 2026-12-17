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
    private val onFolderLongClick: (VideoFolder, View) -> Unit = { _, _ -> }
) : ListAdapter<VideoFolder, FolderAdapter.FolderVH>(FOLDER_DIFF) {

    private var lastStyleKey: String = ""

    fun submit(list: List<VideoFolder>, newPalette: ThemePalette) {
        val styleKey = "${newPalette.hashCode()}|${prefs.designStyle}|${prefs.folderShape}|${prefs.folderSurfaceStyle}|${prefs.folderBorderEnabled}|${prefs.homeGridColumns}|${prefs.appFontStyle}|${prefs.iconPackStyle}"
        val styleChanged = styleKey != lastStyleKey
        lastStyleKey = styleKey
        palette = newPalette
        submitList(list) {
            if (styleChanged) notifyDataSetChanged()
        }
    }

    override fun getItemViewType(position: Int): Int {
        return if (prefs.homeGridColumns > 1) 1 else 0
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FolderVH {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 1) {
            FolderVH(ItemFolderGridBinding.inflate(inflater, parent, false).root)
        } else {
            FolderVH(ItemFolderBinding.inflate(inflater, parent, false).root)
        }
    }

    override fun onBindViewHolder(holder: FolderVH, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class FolderVH(root: View) : RecyclerView.ViewHolder(root) {
        private val cardRoot: View = root.findViewById(R.id.cardRoot)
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

            if (prefs.acrylicFolderCardsEnabled) {
                val d = cardRoot.resources.displayMetrics.density
                val acrylicColors = if (palette.isDark) {
                    intArrayOf(Color.parseColor("#FF141418"), Color.parseColor("#FF141418"))
                } else {
                    intArrayOf(Color.parseColor("#F5FFFFFF"), Color.parseColor("#F5FFFFFF"))
                }
                val acrylicStroke = if (palette.isDark) {
                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 36)
                } else {
                    androidx.core.graphics.ColorUtils.setAlphaComponent(Color.BLACK, 16)
                }
                cardRoot.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    acrylicColors
                ).apply {
                    cornerRadius = 24f * d
                    setStroke((1f * d).toInt().coerceAtLeast(1), acrylicStroke)
                }
                cardRoot.elevation = 4f * d

                val vg = cardRoot as? android.widget.LinearLayout
                val validVideos = folder.videos.filter { !it.title.startsWith(".trashed-") }
                if (vg != null) {
                    vg.orientation = android.widget.LinearLayout.VERTICAL
                    vg.setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
                    (vg.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin = (8 * d).toInt()
                    iconBadge.layoutParams = iconBadge.layoutParams.apply {
                        width = (36 * d).toInt()
                        height = (36 * d).toInt()
                    }
                    tvFolderName.textSize = 14.5f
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

                    // Right-aligned compact metadata pills (Videos + Size)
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
                        val newIdx = headerRow.indexOfChild(tvNewBadge).coerceAtLeast(headerRow.childCount)
                        headerRow.addView(metaPillsRow, newIdx)
                    }
                    metaPillsRow.visibility = View.VISIBLE
                    metaPillsRow.removeAllViews()
                    val pillBgColor = if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 26) else Color.parseColor("#F1F3F5")
                    val pillStrokeColor = if (palette.isDark) androidx.core.graphics.ColorUtils.setAlphaComponent(Color.WHITE, 36) else androidx.core.graphics.ColorUtils.setAlphaComponent(Color.BLACK, 16)
                    val pillTextColor = if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A")
                    listOf("${folder.videos.size} Videos", MediaScanner.formatSize(folder.totalSizeBytes)).forEach { label ->
                        metaPillsRow.addView(TextView(vg.context).apply {
                            text = label
                            textSize = 9.5f
                            setTextColor(pillTextColor)
                            gravity = android.view.Gravity.CENTER
                            setPadding((7 * d).toInt(), 0, (7 * d).toInt(), 0)
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                (22 * d).toInt()
                            ).apply { marginEnd = (4 * d).toInt() }
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(pillBgColor)
                                setStroke((1f * d).toInt().coerceAtLeast(1), pillStrokeColor)
                            }
                        })
                    }

                    var notch = vg.findViewWithTag<View>("acrylic_top_notch")
                    if (notch == null) {
                        notch = View(vg.context).apply {
                            tag = "acrylic_top_notch"
                            layoutParams = android.widget.LinearLayout.LayoutParams((28 * d).toInt(), (4 * d).toInt()).apply {
                                marginStart = (4 * d).toInt()
                                bottomMargin = (4 * d).toInt()
                            }
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = 999f * d
                                setColor(Color.parseColor("#E11D48"))
                            }
                        }
                        vg.addView(notch, 0)
                    }
                    notch.visibility = View.VISIBLE
                    var pager = vg.findViewWithTag<androidx.viewpager2.widget.ViewPager2>("coverflow_pager")
                    if (pager == null) {
                        pager = androidx.viewpager2.widget.ViewPager2(vg.context).apply {
                            tag = "coverflow_pager"
                            orientation = androidx.viewpager2.widget.ViewPager2.ORIENTATION_HORIZONTAL
                            offscreenPageLimit = 2
                            layoutParams = android.widget.LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                (98 * d).toInt()
                            ).apply {
                                topMargin = (6 * d).toInt()
                            }
                            clipToPadding = false
                            clipChildren = false
                            val rv = getChildAt(0) as? RecyclerView
                            rv?.clipToPadding = false
                            rv?.clipChildren = false
                            rv?.setPadding((64 * d).toInt(), 0, (64 * d).toInt(), 0)
                            setPageTransformer { page, position ->
                                val absPos = kotlin.math.abs(position).coerceIn(0f, 1f)
                                page.rotationY = (-position * 22f).coerceIn(-24f, 24f)
                                page.cameraDistance = 12f * d * page.resources.displayMetrics.density
                                val scale = 1f - 0.20f * absPos
                                page.scaleX = scale
                                page.scaleY = scale
                                page.alpha = 1f - 0.14f * absPos
                                page.translationZ = (1f - absPos) * 10f * d
                                page.translationX = -position * (16 * d)
                                val overlayAlpha = (1f - absPos * 2.5f).coerceIn(0f, 1f)
                                page.findViewWithTag<View>("hero_overlay")?.alpha = overlayAlpha
                            }
                        }
                        vg.addView(pager)
                    }
                    if (validVideos.isEmpty()) {
                        pager.visibility = View.GONE
                    } else {
                        pager.visibility = View.VISIBLE
                        val previewVideos = validVideos.take(10)
                        pager.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                            override fun getItemCount() = previewVideos.size
                            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                                val box = android.widget.FrameLayout(parent.context).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        (92 * d).toInt()
                                    )
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        cornerRadius = 14f * d
                                        setColor(Color.parseColor("#22000000"))
                                        setStroke((1.5f * d).toInt().coerceAtLeast(1), if (palette.isDark) Color.parseColor("#47FFFFFF") else Color.WHITE)
                                    }
                                    clipToOutline = true
                                    outlineProvider = object : android.view.ViewOutlineProvider() {
                                        override fun getOutline(v: View, outline: android.graphics.Outline) {
                                            outline.setRoundRect(0, 0, v.width, v.height, 14f * d)
                                        }
                                    }
                                }
                                val iv = ImageView(parent.context).apply {
                                    tag = "thumb_iv"
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                box.addView(iv)

                                val overlay = android.widget.FrameLayout(parent.context).apply {
                                    tag = "hero_overlay"
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                }
                                val scrim = View(parent.context).apply {
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        (38 * d).toInt(),
                                        android.view.Gravity.BOTTOM
                                    )
                                    background = android.graphics.drawable.GradientDrawable(
                                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                                        intArrayOf(Color.TRANSPARENT, Color.parseColor("#85000000"))
                                    )
                                }
                                overlay.addView(scrim)

                                val playCircle = ImageView(parent.context).apply {
                                    setImageResource(R.drawable.ic_play)
                                    setColorFilter(Color.WHITE)
                                    setPadding((9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt())
                                    layoutParams = android.widget.FrameLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt(), android.view.Gravity.CENTER)
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        shape = android.graphics.drawable.GradientDrawable.OVAL
                                        setColor(Color.parseColor("#42FFFFFF"))
                                        setStroke((1f * d).toInt().coerceAtLeast(1), Color.WHITE)
                                    }
                                }
                                overlay.addView(playCircle)

                                val titleTv = TextView(parent.context).apply {
                                    tag = "hero_title"
                                    textSize = 10.5f
                                    setTextColor(Color.parseColor("#DCFFFFFF"))
                                    maxLines = 1
                                    ellipsize = android.text.TextUtils.TruncateAt.END
                                    setShadowLayer(3f, 0f, 1f, Color.argb(115, 0, 0, 0))
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        android.view.Gravity.BOTTOM or android.view.Gravity.START
                                    ).apply {
                                        marginStart = (8 * d).toInt()
                                        marginEnd = (52 * d).toInt()
                                        bottomMargin = (8 * d).toInt()
                                    }
                                }
                                overlay.addView(titleTv)

                                val durTv = TextView(parent.context).apply {
                                    tag = "hero_dur"
                                    textSize = 9.5f
                                    setTypeface(null, android.graphics.Typeface.BOLD)
                                    setTextColor(Color.WHITE)
                                    setPadding((6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt(), (2 * d).toInt())
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        ViewGroup.LayoutParams.WRAP_CONTENT,
                                        android.view.Gravity.BOTTOM or android.view.Gravity.END
                                    ).apply {
                                        marginEnd = (8 * d).toInt()
                                        bottomMargin = (8 * d).toInt()
                                    }
                                    background = android.graphics.drawable.GradientDrawable().apply {
                                        cornerRadius = 999f * d
                                        setColor(Color.parseColor("#A6000000"))
                                    }
                                }
                                overlay.addView(durTv)
                                box.addView(overlay)
                                return object : RecyclerView.ViewHolder(box) {}
                            }

                            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, pos: Int) {
                                val vid = previewVideos[pos]
                                val box = holder.itemView as android.widget.FrameLayout
                                val iv = box.findViewWithTag<ImageView>("thumb_iv")
                                box.findViewWithTag<TextView>("hero_title")?.text = vid.title
                                box.findViewWithTag<TextView>("hero_dur")?.text = MediaScanner.formatDuration(vid.durationMs)
                                iv?.setImageDrawable(null)
                                CoroutineScope(Dispatchers.Main).launch {
                                    MediaScanner.loadThumbnail(box.context, vid)?.let { iv?.setImageBitmap(it) }
                                }
                                box.setOnClickListener {
                                    if (pager.currentItem == pos) {
                                        onClick(folder)
                                    } else {
                                        pager.setCurrentItem(pos, true)
                                    }
                                }
                            }
                        }
                        if (previewVideos.size > 1) {
                            pager.setCurrentItem(1, false)
                        }
                    }

                    val scrimView = View(vg.context).apply {
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            (38 * d).toInt(),
                            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                        ).apply {
                            marginStart = (44 * d).toInt()
                            marginEnd = (44 * d).toInt()
                            bottomMargin = (4 * d).toInt()
                        }
                        background = android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            intArrayOf(Color.TRANSPARENT, Color.parseColor("#85000000"))
                        ).apply {
                            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, 14f * d, 14f * d, 14f * d, 14f * d)
                        }
                        elevation = 9f * d
                    }
                    deck.addView(scrimView)

                    val playCircle = ImageView(vg.context).apply {
                        setImageResource(R.drawable.ic_play)
                        setColorFilter(Color.WHITE)
                        setPadding((9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt(), (9 * d).toInt())
                        layoutParams = android.widget.FrameLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt(), android.view.Gravity.CENTER)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(Color.parseColor("#42FFFFFF"))
                            setStroke((1f * d).toInt().coerceAtLeast(1), Color.WHITE)
                        }
                        elevation = 10f * d
                    }
                    deck.addView(playCircle)

                    val heroTitleTv = TextView(vg.context).apply {
                        text = heroVid.title
                        textSize = 10.5f
                        setTextColor(Color.parseColor("#DCFFFFFF"))
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setShadowLayer(3f, 0f, 1f, Color.argb(115, 0, 0, 0))
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.BOTTOM or android.view.Gravity.START
                        ).apply {
                            marginStart = (52 * d).toInt()
                            marginEnd = (96 * d).toInt()
                            bottomMargin = (12 * d).toInt()
                        }
                        elevation = 10f * d
                    }
                    deck.addView(heroTitleTv)

                    val durBadge = TextView(vg.context).apply {
                        text = MediaScanner.formatDuration(heroVid.durationMs)
                        textSize = 9.5f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        setPadding((6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt(), (2 * d).toInt())
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.BOTTOM or android.view.Gravity.END
                        ).apply {
                            marginEnd = (52 * d).toInt()
                            bottomMargin = (12 * d).toInt()
                        }
                        background = android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(Color.parseColor("#A6000000"))
                        }
                        elevation = 10f * d
                    }
                    deck.addView(durBadge)

                    val dotsRow = android.widget.LinearLayout(vg.context).apply {
                        orientation = android.widget.LinearLayout.HORIZONTAL
                        gravity = android.view.Gravity.CENTER
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                        ).apply {
                            bottomMargin = (6 * d).toInt()
                        }
                        elevation = 10f * d
                        for (i in 0..2) {
                            val sz = if (i == 0) (4.5f * d).toInt() else (3.5f * d).toInt()
                            addView(View(vg.context).apply {
                                layoutParams = android.widget.LinearLayout.LayoutParams(sz, sz).apply {
                                    marginStart = (2 * d).toInt()
                                    marginEnd = (2 * d).toInt()
                                }
                                background = android.graphics.drawable.GradientDrawable().apply {
                                    shape = android.graphics.drawable.GradientDrawable.OVAL
                                    setColor(if (i == 0) Color.parseColor("#E6FFFFFF") else Color.parseColor("#6BFFFFFF"))
                                }
                            })
                        }
                    }
                    deck.addView(dotsRow)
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
            ivFolder.setColorFilter(if (prefs.acrylicFolderCardsEnabled) Color.parseColor("#BE123C") else folderAccent)
            ThemeEngine.applyIconBadgeShape(
                iconBadge,
                ivFolder,
                prefs.folderShape,
                prefs.iconPackStyle,
                folderAccent,
                prefs.folderBorderEnabled
            )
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
        val styleKey = "${newPalette.hashCode()}|$gridMode|${prefs.videoGridColumns}|${prefs.progressThicknessDp}|${prefs.showVideoProMeta}|${prefs.appFontStyle}"
        val layoutChanged = styleKey != lastStyleKey
        lastStyleKey = styleKey
        palette = newPalette
        isGrid = gridMode
        submitList(list) {
            if (layoutChanged) notifyDataSetChanged()
        }
    }

    override fun getItemViewType(position: Int): Int = if (cinematicMode) 2 else if (isGrid) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            2 -> CinematicVH(ItemVideoCinematicBinding.inflate(inflater, parent, false))
            1 -> GridVH(ItemVideoGridBinding.inflate(inflater, parent, false))
            else -> ListVH(ItemVideoBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is CinematicVH -> holder.bind(item, position)
            is ListVH -> holder.bind(item, position)
            is GridVH -> holder.bind(item, position)
        }
    }

    inner class CinematicVH(private val b: ItemVideoCinematicBinding) : RecyclerView.ViewHolder(b.root) {
        private var thumbJob: Job? = null
        private var fpsJob: Job? = null

        fun bind(video: VideoItem, pos: Int) {
            val d = b.root.resources.displayMetrics.density
            val cols = prefs.videoGridColumns.coerceIn(1, 3)
            val targetW = (b.root.resources.displayMetrics.widthPixels - (20 * d).toInt()) / cols
            val targetH = (targetW / 2.37f).toInt().coerceAtLeast((110 * d).toInt())
            b.cardRoot.foreground = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 14f * d
                setColor(Color.TRANSPARENT)
                setStroke((1f * d).toInt().coerceAtLeast(1), if (palette.isDark) Color.parseColor("#26FFFFFF") else Color.parseColor("#1F000000"))
            }
            b.ivThumb.layoutParams = b.ivThumb.layoutParams.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = targetH
            }
            val rimColor = if (palette.isDark) {
                ColorUtils.setAlphaComponent(Color.WHITE, 51)
            } else {
                ColorUtils.setAlphaComponent(Color.BLACK, 36)
            }
            b.cardRoot.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(Color.parseColor("#141416"))
                setStroke((1f * d).toInt().coerceAtLeast(1), rimColor)
            }
            b.cardRoot.clipToOutline = true
            b.cardRoot.elevation = if (palette.isDark) 12f * d else 6f * d
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                val glow = Color.parseColor("#E11D48")
                b.cardRoot.outlineSpotShadowColor = glow
                b.cardRoot.outlineAmbientShadowColor = glow
            }
            b.scrimOverlay.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#26000000"), Color.TRANSPARENT, Color.parseColor("#E0000000"))
            )

            b.tvVideoTitle.text = video.title
            val sizeText = MediaScanner.formatSize(video.sizeBytes)
            b.tvVideoMeta.text = "${video.resolutionBadge} • $sizeText • ${video.folderName}"
            fpsJob?.cancel()
            fpsJob = scope.launch(Dispatchers.Main) {
                val fps = MediaScanner.loadVideoFps(b.root.context, video)
                if (fps > 0 && b.ivThumb.tag == video.id) {
                    b.tvVideoMeta.text = "${video.resolutionBadge} • ${fps}fps • $sizeText • ${video.folderName}"
                }
            }

            val savedMs = prefs.getSavedPosition(video.uriString)
            val isHeroResume = savedMs > 1500L && video.durationMs > 0L
            if (isHeroResume) {
                b.tvTopBadge.text = "▶ CONTINUE WATCHING"
                b.tvTopBadge.textSize = 11f
                b.tvTopBadge.setPadding((11 * d).toInt(), (5 * d).toInt(), (11 * d).toInt(), (5 * d).toInt())
                b.tvTopBadge.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 8f * d
                    setColor(Color.parseColor("#AA000000"))
                    setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 77))
                }
                b.tvActionPill.visibility = View.VISIBLE
                b.tvActionPill.text = "▶ Resume • ${MediaScanner.formatDuration(savedMs)}"
                b.tvActionPill.textSize = 13f
                b.tvActionPill.minHeight = (36 * d).toInt()
                b.tvActionPill.setPadding((16 * d).toInt(), (6 * d).toInt(), (16 * d).toInt(), (6 * d).toInt())
                b.tvActionPill.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(Color.parseColor("#E11D48"))
                }
                b.tvDuration.visibility = View.GONE
            } else {
                b.tvTopBadge.text = video.resolutionBadge
                b.tvTopBadge.textSize = 10f
                b.tvTopBadge.setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
                b.tvTopBadge.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 6f * d
                    setColor(Color.parseColor("#88000000"))
                }
                b.tvDuration.visibility = View.VISIBLE
                b.tvDuration.text = MediaScanner.formatDuration(video.durationMs)
                b.tvDuration.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 6f * d
                    setColor(Color.parseColor("#99000000"))
                }
                if (savedMs <= 1500L) {
                    b.tvActionPill.visibility = View.VISIBLE
                    b.tvActionPill.text = "NEW"
                    b.tvActionPill.textSize = 11f
                    b.tvActionPill.minHeight = 0
                    b.tvActionPill.setPadding((10 * d).toInt(), (3 * d).toInt(), (10 * d).toInt(), (3 * d).toInt())
                    b.tvActionPill.background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 6f * d
                        setColor(Color.parseColor("#E11D48"))
                    }
                } else {
                    b.tvActionPill.visibility = View.GONE
                }
            }

            if (savedMs > 1500L && video.durationMs > 0L) {
                b.progressWatched.visibility = View.VISIBLE
                b.progressWatched.progressDrawable = ThemeEngine.createProgressDrawable(
                    d,
                    3,
                    Color.parseColor("#E11D48"),
                    ColorUtils.setAlphaComponent(Color.WHITE, 64)
                )
                b.progressWatched.progress = ((savedMs * 100) / video.durationMs).toInt().coerceIn(1, 100)
            } else {
                b.progressWatched.visibility = View.GONE
            }

            b.btnMore.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.parseColor("#66000000"))
            }
            b.btnMore.setColorFilter(Color.WHITE)

            b.ivThumb.setImageDrawable(null)
            thumbJob?.cancel()
            thumbJob = scope.launch(Dispatchers.Main) {
                val bmp = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    MediaScanner.loadThumbnail(b.root.context, video)
                }
                if (bmp != null) b.ivThumb.setImageBitmap(bmp)
            }
            b.cardRoot.setOnClickListener {
                if (isSelectionMode) toggleSelection(video.uriString) else onVideoClick(video, pos)
            }
            b.cardRoot.setOnLongClickListener {
                toggleSelection(video.uriString)
                true
            }
            b.btnMore.setOnClickListener { onMoreClick(video, it) }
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
