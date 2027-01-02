package com.sauravultra.ultramx.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.materialswitch.MaterialSwitch
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.FolderCardStyle
import com.sauravultra.ultramx.data.MediaScanner
import com.sauravultra.ultramx.data.OtaReleaseInfo
import com.sauravultra.ultramx.data.SortOrder
import com.sauravultra.ultramx.data.UnfinishedVideos
import com.sauravultra.ultramx.data.VideoFolder
import com.sauravultra.ultramx.data.VideoItem
import com.sauravultra.ultramx.databinding.ActivityMainBinding
import com.sauravultra.ultramx.ota.OtaCheckResult
import com.sauravultra.ultramx.ota.OtaUpdateManager
import com.sauravultra.ultramx.player.PlayerActivity
import com.sauravultra.ultramx.player.PlayerHolder
import com.sauravultra.ultramx.theme.ColorPickerDialogHelper
import com.sauravultra.ultramx.theme.PageBackground
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private enum class Tab { FOLDERS, VIDEOS, STREAMS, THEMES, ABOUT }
    private enum class QuickFilter(val label: String) {
        ALL("All"),
        WATCHED("Watched"),
        FAVORITES("My List"),
        HD_4K("4K / HD"),
        EXPLORER("File Explorer")
    }

    private lateinit var b: ActivityMainBinding
    private val prefs get() = UltraMxApp.instance.prefs

    private var currentTab = Tab.FOLDERS
    private var activeFilter = QuickFilter.ALL
    private var activeFolder: VideoFolder? = null
    private var groupSeriesPlaylists: Boolean
        get() = prefs.groupSeriesPlaylists
        set(value) { prefs.groupSeriesPlaylists = value }
    private var activeSeriesVideos: List<VideoItem>? = null
    private var activeSeriesGroups: Map<String, List<VideoItem>> = emptyMap()
    private var allFolders: List<VideoFolder> = emptyList()
    private var allVideos: List<VideoItem> = emptyList()
    private var searchQuery: String = ""
    private var availableOtaRelease: OtaReleaseInfo? = null
    private var statusBarInsetPx: Int = 0
    private var navBarInsetPx: Int = 0
    private var libraryLoadJob: Job? = null
    private var isLibraryLoading: Boolean = false

    private lateinit var palette: ThemePalette
    private lateinit var folderAdapter: FolderAdapter
    private lateinit var videoAdapter: VideoAdapter
    private lateinit var streamAdapter: StreamAdapter

    private val avatarIcons = intArrayOf(
        R.drawable.ic_person,
        R.drawable.ic_avatar_smile,
        R.drawable.ic_avatar_star,
        R.drawable.ic_avatar_cinema,
        R.drawable.ic_headphones
    )

    override fun attachBaseContext(newBase: Context) {
        val prefs = UltraMxApp.instance.prefs
        val fontScale = prefs.appDpiScale.coerceIn(0.30f, 1.35f)
        val densityScale = prefs.appDisplayDensityScale.coerceIn(0.50f, 1.35f)
        val config = Configuration(newBase.resources.configuration)
        config.fontScale = fontScale
        if (kotlin.math.abs(densityScale - 1.0f) > 0.01f) {
            config.densityDpi = (newBase.resources.displayMetrics.densityDpi * densityScale).toInt().coerceAtLeast(120)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    private val backgroundPickerLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) lifecycleScope.launch {
            if (PageBackground.savePhoto(this@MainActivity, prefs, uri) && PageBackground.loadPhoto(this@MainActivity, prefs)) {
                prefs.pageBgStyle = PageBackground.PHOTO
                applyTheme()
                if (currentTab == Tab.THEMES) renderHomeThemesTab()
            } else {
                Toast.makeText(this@MainActivity, "Could not open this photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val avatarPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            showAvatarCropDialog(uri)
        }
    }

    private val mediaPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[mediaPermission] == true || hasMediaPermission()) {
            loadLibrary()
        } else {
            updateEmptyState(hasPermission = false)
        }
    }

    private val folderTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                getSharedPreferences("ultramx_prefs", Context.MODE_PRIVATE).edit()
                    .putString("video_tree_uri", uri.toString()).apply()
                Toast.makeText(this, "Folder added to video library", Toast.LENGTH_SHORT).show()
                loadLibrary()
            } catch (e: Exception) {
                Toast.makeText(this, "Could not access selected folder", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            launchPlayerUri(uri, uri.lastPathSegment ?: "Local Video")
        }
    }

    private val deleteRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            loadLibrary()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestSmoothestDisplayMode()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        ViewCompat.setOnApplyWindowInsetsListener(b.rootContainer) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            if (bars.top != statusBarInsetPx || bars.bottom != navBarInsetPx) {
                statusBarInsetPx = bars.top
                navBarInsetPx = bars.bottom
                applyTheme()
            }
            insets
        }

        palette = ThemeEngine.resolvePalette(this, prefs)

        folderAdapter = FolderAdapter(
            prefs = prefs,
            palette = palette,
            onFolderClick = { folder ->
                when {
                    folder.bucketId.startsWith("series:") -> {
                        activeSeriesVideos = folder.videos
                        renderCurrentView()
                    }
                    folder.bucketId.startsWith("single:") -> {
                        val v = folder.videos.firstOrNull()
                        if (v != null) {
                            val list = currentDisplayedVideos()
                            val idx = list.indexOfFirst { it.uriString == v.uriString }.coerceAtLeast(0)
                            launchPlayer(list, idx)
                        }
                    }
                    else -> {
                        activeSeriesVideos = null
                        activeFolder = folder
                        renderCurrentView()
                    }
                }
            },
            onFolderLongClick = { folder, _ ->
                showFolderMenu(folder)
            },
            onFolderPlay = { folder ->
                // Resume where the user left off in this folder, otherwise start with the first video.
                val lastUri = prefs.getLastPlayedUri()
                if (folder.videos.isNotEmpty()) {
                    launchPlayer(folder.videos, folder.videos.indexOfFirst { it.uriString == lastUri }.coerceAtLeast(0))
                }
            },
            onVideoPlay = { folder, video -> launchPlayer(folder.videos, folder.videos.indexOf(video).coerceAtLeast(0)) }
        )

        videoAdapter = VideoAdapter(
            prefs = prefs,
            palette = palette,
            isGrid = prefs.isGridView,
            scope = lifecycleScope,
            onVideoClick = { video, _ ->
                val seriesList = if (groupSeriesPlaylists && activeSeriesVideos == null) activeSeriesGroups[video.uriString] else null
                if (seriesList != null && seriesList.size > 1) {
                    activeSeriesVideos = seriesList
                    renderCurrentView()
                } else {
                    val list = currentDisplayedVideos()
                    val idx = list.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0)
                    launchPlayer(list, idx)
                }
            },
            onMoreClick = { video, anchor -> showVideoMenu(video, anchor) },
            onSelectionChanged = { count -> updateSelectionUi(count) }
        )

        streamAdapter = StreamAdapter(
            palette = palette,
            onPlay = { entry -> launchPlayerUri(Uri.parse(entry.url), entry.title) },
            onDelete = { entry ->
                prefs.removeRecentStream(entry.url)
                streamAdapter.submit(prefs.getRecentStreams(), palette)
            }
        )

        b.streamsRecyclerView.layoutManager = LinearLayoutManager(this)
        b.streamsRecyclerView.adapter = streamAdapter
        b.recyclerView.setItemViewCacheSize(24)

        setupListeners()
        setupBackNavigation()
        applyTheme()

        if (hasMediaPermission()) {
            loadCachedLibrary()
            if (allVideos.isEmpty() || prefs.autoRefreshLibrary) loadLibrary()
        } else {
            requestMediaPermissions()
        }

        if (prefs.autoCheckOta) {
            checkOtaSilently()
        }
    }

    private var clearLensShown: Boolean? = null

    /** Some phones run apps they do not know at 60 Hz. Ask for the fastest mode the screen has at this resolution. */
    private fun requestSmoothestDisplayMode() {
        @Suppress("DEPRECATION")
        val screen = windowManager.defaultDisplay ?: return
        val now = screen.mode
        val best = screen.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate > 61f) window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    /** Finished cards that survive switching between Folders and Videos. The list normally throws them away. */
    private class CardPool : androidx.recyclerview.widget.RecyclerView.RecycledViewPool() {
        init {
            for (type in 0..4) setMaxRecycledViews(type, 10)
        }

        override fun clear() = Unit
        fun empty() = super.clear()
    }

    private val folderPool = CardPool()
    private val videoPool = CardPool()
    private var poolStateKey = 0

    private fun showList(adapter: androidx.recyclerview.widget.RecyclerView.Adapter<*>, pool: CardPool, columns: Int) {
        // Cards made with other settings may be built differently, so they are not reused.
        val state = prefs.stateKey()
        val list = b.recyclerView
        list.layoutManager = if (columns > 1) GridLayoutManager(this, columns) else LinearLayoutManager(this)
        list.adapter = adapter
        list.setRecycledViewPool(pool)
        if (state != poolStateKey) {
            poolStateKey = state
            folderPool.empty()
            videoPool.empty()
        }
    }

    private var themesShownKey: Any? = null

    /** Everything the Themes page shows. It is only built again when this changes. */
    private fun themesKey(): Any = listOf(
        prefs.stateKey(), palette, System.identityHashCode(allFolders), System.identityHashCode(allVideos),
        expandedThemeCards.toSet(), expandedClearRows.toSet()
    )

    override fun onResume() {
        super.onResume()
        applyTheme()
        // The style can also be switched inside the player, so rebuild the visible tab when it changed there.
        val clearLens = prefs.clearLensEnabled
        val videosShown = b.recyclerView.adapter === videoAdapter
        if (clearLensShown != null && clearLensShown != clearLens) {
            renderCurrentView()
        } else if (videosShown && prefs.clearVideoListActive) {
            // Playback may have changed the video to continue, or just how far it got.
            if (continueWatchingUri(videoAdapter.currentList) != videoAdapter.continueUri) renderCurrentView()
            else videoAdapter.notifyDataSetChanged()
        }
        clearLensShown = clearLens
        // Do not rescan the entire device every time the app returns to the foreground.
        // Initial discovery happens in onCreate; users can explicitly refresh with pull-to-refresh.
        updateResumeFab()
        lookForDownloads()
    }

    private var couldSeeAllFiles: Boolean? = null

    /** Rescans when downloads started or finished in the meantime, or when access to all files was just given. */
    private fun lookForDownloads() {
        if (!hasMediaPermission()) return
        val seesAll = UnfinishedVideos.canSeeAll()
        val changed = couldSeeAllFiles != null && couldSeeAllFiles != seesAll
        couldSeeAllFiles = seesAll
        if (changed) {
            loadLibrary()
            return
        }
        if (!seesAll && !prefs.allFilesAsked) {
            prefs.allFilesAsked = true
            askForAllFiles()
        }
        if (!prefs.autoRefreshLibrary || libraryLoadJob?.isActive == true) return
        lifecycleScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { UnfinishedVideos.find() }.getOrNull() } ?: return@launch
            val known = allVideos.mapTo(HashSet()) { it.path }
            val paths = found.mapTo(HashSet()) { it.file.absolutePath }
            val gone = allVideos.any { it.title.startsWith(UnfinishedVideos.MARK) && it.path !in paths }
            if (gone || paths.any { it !in known }) loadLibrary()
        }
    }

    private fun askForAllFiles() {
        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = "Show Downloading Videos?",
            bodyView = TextView(this).apply {
                text = "Videos that are still downloading have temporary names, and Android hides those from players. " +
                    "To show them, switch on \"All files access\" for Ultra Player on the next screen.\n\nYou can also do this later in the filter menu."
                textSize = 14f
                setTextColor(palette.textSecondary)
            },
            positiveText = "Open Settings",
            onPositive = { openAllFilesSettings() },
            negativeText = "Not Now"
        )
    }

    private fun openAllFilesSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            loadLibrary()
            return
        }
        val own = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        runCatching { startActivity(own) }.onFailure {
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    /** The last played video, if it is in [list] and only partly watched. Null hides the "Continue watching" cover. */
    private fun continueWatchingUri(list: List<VideoItem>): String? {
        if (!prefs.clearVideoListActive || searchQuery.isNotEmpty() || activeFilter != QuickFilter.ALL) return null
        val uri = prefs.getLastPlayedUri() ?: return null
        val video = list.firstOrNull { it.uriString == uri } ?: return null
        if ((videoAdapter.seriesPlaylistCounts[uri] ?: 0) > 1) return null
        val saved = prefs.getSavedPosition(uri)
        return uri.takeIf { video.durationMs > 0L && saved > 1500L && saved < video.durationMs * 95 / 100 }
    }

    /** Sets the "Continue watching" video and moves it to the top of the list. */
    private fun withContinueWatching(list: List<VideoItem>): List<VideoItem> {
        val uri = continueWatchingUri(list)
        videoAdapter.continueUri = uri
        return if (uri == null) list else list.sortedByDescending { it.uriString == uri }
    }

    private fun setupListeners() {
        b.ivProfileAvatar.setOnClickListener {
            currentTab = Tab.ABOUT
            renderCurrentView()
            updateNavSelection()
        }
        b.ivProfileAvatar.setOnLongClickListener {
            when (currentTab) {
                Tab.FOLDERS -> {
                    if (activeFolder != null) showVideoCustomizeDialog() else showFolderCustomizeDialog()
                    true
                }
                Tab.VIDEOS -> {
                    showVideoCustomizeDialog()
                    true
                }
                Tab.ABOUT -> {
                    showAboutCustomizeDialog()
                    true
                }
                else -> false
            }
        }

        val toggleSearch = View.OnClickListener {
            val showing = b.searchBarCard.visibility == View.VISIBLE
            b.searchBarCard.visibility = if (showing) View.GONE else View.VISIBLE
            if (showing) {
                searchQuery = ""
                b.etSearch.setText("")
                renderCurrentView()
            } else {
                b.etSearch.requestFocus()
            }
        }
        b.btnSearchToggle.setOnClickListener(toggleSearch)
        b.tvQuickSearchLabel.setOnClickListener(toggleSearch)

        b.btnHeaderMenu.setOnClickListener { showViewOptionsSheet() }

        b.btnClearSearch.setOnClickListener {
            b.etSearch.setText("")
            searchQuery = ""
            b.searchBarCard.visibility = View.GONE
            val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
            imm?.hideSoftInputFromWindow(b.etSearch.windowToken, 0)
            renderCurrentView()
        }

        var logoTapCount = 0
        var lastLogoTapMs = 0L
        val logoTapHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val logoTapRunnable = Runnable {
            if (currentTab == Tab.FOLDERS || currentTab == Tab.VIDEOS) {
                if (logoTapCount == 2) {
                    filterChipsHiddenByLogo = true
                    b.tvAppTitle.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                    b.kmFilterChipsRow.visibility = View.GONE
                    updateTopScrollLayout()
                } else if (logoTapCount >= 3) {
                    filterChipsHiddenByLogo = false
                    b.tvAppTitle.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    b.kmFilterChipsRow.visibility = View.VISIBLE
                    updateTopScrollLayout()
                }
            }
            logoTapCount = 0
        }
        b.tvAppTitle.setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - lastLogoTapMs > 500L) {
                logoTapCount = 0
            }
            logoTapCount++
            lastLogoTapMs = now
            logoTapHandler.removeCallbacks(logoTapRunnable)
            logoTapHandler.postDelayed(logoTapRunnable, 320L)
        }

        b.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                renderCurrentView()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        b.btnBackToFolders.setOnClickListener {
            activeFolder = null
            renderCurrentView()
        }

        b.swipeRefresh.setOnRefreshListener {
            if (hasMediaPermission()) loadLibrary() else {
                b.swipeRefresh.isRefreshing = false
                requestMediaPermissions()
            }
        }

        var navTapCount = 0
        var navLastTapMs = 0L
        var navLastTab: Tab? = null
        var collapsedNavFab: android.widget.FrameLayout? = null
        fun toggleCollapsedNav(tab: Tab) {
            val d = resources.displayMetrics.density
            val clear = prefs.clearLensEnabled
            val iconRes = when (tab) {
                Tab.FOLDERS -> if (clear) R.drawable.ic_tab_folders else R.drawable.ic_folder
                Tab.VIDEOS -> if (clear) R.drawable.ic_tab_videos else R.drawable.ic_video
                Tab.THEMES, Tab.STREAMS -> if (clear) R.drawable.ic_tab_themes else R.drawable.ic_nav_themes
                Tab.ABOUT -> if (clear) R.drawable.ic_tab_about else R.drawable.ic_person
            }
            val fab = collapsedNavFab ?: android.widget.FrameLayout(this).apply {
                val sz = (58 * d).toInt()
                val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(sz, sz).apply {
                    bottomToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                    bottomMargin = (20 * d).toInt()
                }
                layoutParams = lp
                elevation = 14f * d
                val pad = (5 * d).toInt()
                setPadding(pad, pad, pad, pad)
                val outerHalo = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.setAlphaComponent(Color.WHITE, 64),
                        ColorUtils.setAlphaComponent(Color.BLACK, 44)
                    )
                ).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 96))
                }
                val innerCore = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f),
                        palette.primary,
                        ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.14f)
                    )
                ).apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 60))
                }
                background = android.graphics.drawable.LayerDrawable(arrayOf(outerHalo, innerCore)).apply {
                    setLayerInset(1, pad, pad, pad, pad)
                }
                addView(ImageView(this@MainActivity).apply {
                    tag = "collapsed_nav_icon"
                    setColorFilter(Color.WHITE)
                    setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                    )
                })
                setOnClickListener {
                    visibility = View.GONE
                    b.bottomNavContainer.visibility = View.VISIBLE
                }
                (b.rootContainer as? android.view.ViewGroup)?.addView(this)
                collapsedNavFab = this
            }
            fab.findViewWithTag<ImageView>("collapsed_nav_icon")?.setImageResource(iconRes)
            b.bottomNavContainer.visibility = View.GONE
            fab.visibility = View.VISIBLE
            fab.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
        fun handleNavClick(tab: Tab, clearFolder: Boolean) {
            val now = android.os.SystemClock.uptimeMillis()
            if (navLastTab == tab && (now - navLastTapMs) < 450L) {
                navTapCount += 1
            } else {
                navTapCount = 1
                navLastTab = tab
            }
            navLastTapMs = now
            currentTab = tab
            if (clearFolder) activeFolder = null
            renderCurrentView()
            updateNavSelection()
            if (navTapCount >= 3) {
                navTapCount = 0
                toggleCollapsedNav(tab)
            }
        }

        b.navFolders.setOnClickListener { handleNavClick(Tab.FOLDERS, true) }
        b.navVideos.setOnClickListener { handleNavClick(Tab.VIDEOS, true) }
        b.navStreams.setOnClickListener { handleNavClick(Tab.THEMES, false) }

        b.btnOpenPlaybackSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        b.navAbout.setOnClickListener { handleNavClick(Tab.ABOUT, false) }

        b.btnEditProfileName.setOnClickListener { showEditProfileNameDialog() }
        b.btnPickAvatarPhoto.setOnClickListener { avatarPickerLauncher.launch(arrayOf("image/*")) }
        b.btnOpenSettingsFromAbout.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        b.btnCheckOtaFromAbout.setOnClickListener {
            OtaBottomSheet(this, availableOtaRelease).show()
        }

        b.btnPlayStream.setOnClickListener {
            val url = b.etStreamUrl.text?.toString()?.trim().orEmpty()
            if (url.isBlank()) {
                Toast.makeText(this, "Enter a video or stream URL", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val title = b.etStreamTitle.text?.toString()?.trim().orEmpty().ifBlank { url }
            prefs.addRecentStream(title, url)
            streamAdapter.submit(prefs.getRecentStreams(), palette)
            launchPlayerUri(Uri.parse(url), title)
        }

        b.btnOpenFile.setOnClickListener {
            openDocumentLauncher.launch(arrayOf("video/*"))
        }

        b.btnEmptyPrimary.setOnClickListener {
            if (!hasMediaPermission()) requestMediaPermissions()
            else loadLibrary()
        }

        b.btnEmptySecondary.setOnClickListener {
            openDocumentLauncher.launch(arrayOf("video/*"))
        }

        b.fabResumePlay.setOnClickListener {
            val lastUri = prefs.getLastPlayedUri()
            val matched = allVideos.firstOrNull { it.uriString == lastUri } ?: allVideos.firstOrNull()
            if (matched != null) {
                val idx = allVideos.indexOfFirst { it.uriString == matched.uriString }.coerceAtLeast(0)
                launchPlayer(allVideos, idx)
            }
        }
    }

    private fun showViewOptionsSheet() {
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun addSectionTitle(text: String) {
            root.addView(TextView(this).apply {
                this.text = text
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textSecondary)
                setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
            })
        }

        fun makeGridRow(items: List<Triple<String, Boolean, () -> Unit>>): LinearLayout {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            items.forEach { (label, selected, onClick) ->
                val chip = TextView(this).apply {
                    text = label
                    textSize = 12f
                    setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (6 * d).toInt()
                    }
                    background = if (selected) {
                        android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            intArrayOf(
                                ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f),
                                palette.primary,
                                ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.14f)
                            )
                        ).apply {
                            cornerRadius = 999f * d
                            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 72))
                        }
                    } else {
                        android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(
                                ColorUtils.setAlphaComponent(
                                    if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A"),
                                    if (palette.isDark) 24 else 14
                                )
                            )
                            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 48 else 120))
                        }
                    }
                    setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                    elevation = 0f
                    ThemeEngine.attachSpringTouch(this, palette.isFluid)
                    setOnClickListener { onClick() }
                }
                row.addView(chip)
            }
            return row
        }

        lateinit var dialogRef: androidx.appcompat.app.AlertDialog

        // Choices that change the cards keep the sheet open, so the preview shows the result.
        fun fill() {
            root.removeAllViews()
            val videoCards = currentTab == Tab.VIDEOS || activeFolder != null
            val preview = previews.cards(forFolders = !videoCards, maxHeightPx = (240 * d).toInt())
            root.addView(preview, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))

            if (currentTab == Tab.VIDEOS || activeFolder != null) {
                root.addView(ToggleRow(this, "Group series into playlists", palette, read = { groupSeriesPlaylists }) { on ->
                    groupSeriesPlaylists = on
                    activeSeriesVideos = null
                    buildKmFilterChips()
                    renderCurrentView()
                    preview.refresh()
                })
            }

            addSectionTitle("View Mode & Layout")
            root.addView(
                makeGridRow(
                    listOf(
                        Triple("Folders", currentTab == Tab.FOLDERS) {
                            currentTab = Tab.FOLDERS
                            activeFolder = null
                            updateNavSelection()
                            renderCurrentView()
                            dialogRef.dismiss()
                        },
                        Triple("All Files", currentTab == Tab.VIDEOS) {
                            currentTab = Tab.VIDEOS
                            activeFolder = null
                            updateNavSelection()
                            renderCurrentView()
                            dialogRef.dismiss()
                        },
                    )
                )
            )

            addSectionTitle(if (videoCards) "Video Columns" else "Folder Columns")
            root.addView(
                makeGridRow(
                    listOf(1 to "1 Column", 2 to "2 Columns", 3 to "3 Columns").map { (cols, label) ->
                        Triple(label, cols == if (videoCards) prefs.videoGridColumns else prefs.homeGridColumns) {
                            if (videoCards) {
                                prefs.videoGridColumns = cols
                                prefs.isGridView = cols > 1
                            } else {
                                prefs.homeGridColumns = cols
                            }
                            renderCurrentView()
                            fill()
                        }
                    }
                )
            )

            if (prefs.clearLensEnabled && (if (videoCards) prefs.videoGridColumns else prefs.homeGridColumns) == 1) {
                addSectionTitle(if (videoCards) "Video Card Style" else "Folder Card Style")
                (if (videoCards) CLEAR_VIDEO_STYLES else CLEAR_FOLDER_STYLES).mapIndexed { i, label ->
                    Triple(label, if (videoCards) prefs.clearVideoList == (i == 0) else prefs.clearFolderStyle == i) {
                        if (videoCards) prefs.clearVideoList = i == 0 else prefs.clearFolderStyle = i
                        renderCurrentView()
                        fill()
                    }
                }.chunked(3).forEach { root.addView(makeGridRow(it)) }
            }

            addSectionTitle("Sort By")
            root.addView(
                makeGridRow(
                    listOf(
                        Triple("Newest", prefs.sortOrder == SortOrder.DATE_DESC) {
                            prefs.sortOrder = SortOrder.DATE_DESC
                            loadLibrary()
                            dialogRef.dismiss()
                        },
                        Triple("Name A–Z", prefs.sortOrder == SortOrder.NAME_ASC) {
                            prefs.sortOrder = SortOrder.NAME_ASC
                            loadLibrary()
                            dialogRef.dismiss()
                        },
                        Triple("Size", prefs.sortOrder == SortOrder.SIZE_DESC) {
                            prefs.sortOrder = SortOrder.SIZE_DESC
                            loadLibrary()
                            dialogRef.dismiss()
                        },
                        Triple("Duration", prefs.sortOrder == SortOrder.DURATION_DESC) {
                            prefs.sortOrder = SortOrder.DURATION_DESC
                            loadLibrary()
                            dialogRef.dismiss()
                        }
                    )
                )
            )

            addSectionTitle("Video Folder Discovery")
            root.addView(makeGridRow(listOf(
                Triple("Add 1DM Folder", false) {
                    dialogRef.dismiss()
                    folderTreeLauncher.launch(null)
                },
                Triple("Rescan Library", false) {
                    dialogRef.dismiss()
                    loadLibrary()
                }
            )))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                root.addView(makeGridRow(listOf(
                    Triple("Show Downloading Videos", UnfinishedVideos.canSeeAll()) {
                        dialogRef.dismiss()
                        openAllFilesSettings()
                    }
                )))
            }

            addSectionTitle("Fields & Theme")
            root.addView(MaterialSwitch(this).apply {
                ThemeEngine.styleSwitch(this, palette)
                text = "Show FPS, Quality & Size Badges"
                isChecked = prefs.showVideoProMeta
                setTextColor(palette.textPrimary)
                setOnCheckedChangeListener { _, checked ->
                    prefs.showVideoProMeta = checked
                    renderCurrentView()
                    preview.refresh()
                }
            })
            root.addView(MaterialSwitch(this).apply {
                ThemeEngine.styleSwitch(this, palette)
                text = "Show Hidden Folders"
                setTextColor(palette.textPrimary)
                isChecked = prefs.showHiddenFolders
                setOnCheckedChangeListener { _, checked ->
                    prefs.showHiddenFolders = checked
                    renderCurrentView()
                }
            })
            root.addView(MaterialSwitch(this).apply {
                ThemeEngine.styleSwitch(this, palette)
                text = "Automatic Library Refresh"
                setTextColor(palette.textPrimary)
                isChecked = prefs.autoRefreshLibrary
                setOnCheckedChangeListener { _, checked ->
                    prefs.autoRefreshLibrary = checked
                    Toast.makeText(
                        this@MainActivity,
                        if (checked) "Library will refresh automatically on launch" else "Automatic refresh disabled. Use Rescan Library when needed.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            })

            root.addView(
                makeGridRow(
                    listOf(
                        Triple("Network Streams", currentTab == Tab.STREAMS) {
                            dialogRef.dismiss()
                            currentTab = Tab.STREAMS
                            renderCurrentView()
                            updateNavSelection()
                        },
                        Triple("Colors", false) {
                            dialogRef.dismiss()
                            ColorPickerDialogHelper.showThemeColorDialog(this, prefs) {
                                applyTheme()
                                renderCurrentView()
                            }
                        },
                        Triple(if (availableOtaRelease != null) "Update!" else "Settings", false) {
                            dialogRef.dismiss()
                            startActivity(Intent(this, SettingsActivity::class.java))
                        }
                    )
                )
            )

        }
        fill()

        dialogRef = ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = "View, Sort & Options",
            bodyView = root,
            positiveText = "Done"
        )
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    b.searchBarCard.visibility == View.VISIBLE -> {
                        b.searchBarCard.visibility = View.GONE
                        searchQuery = ""
                        b.etSearch.setText("")
                        renderCurrentView()
                    }
                    activeSeriesVideos != null -> {
                        activeSeriesVideos = null
                        renderCurrentView()
                    }
                    activeFolder != null -> {
                        activeFolder = null
                        activeSeriesVideos = null
                        currentTab = Tab.FOLDERS
                        renderCurrentView()
                        updateNavSelection()
                    }
                    currentTab != Tab.FOLDERS -> {
                        currentTab = Tab.FOLDERS
                        renderCurrentView()
                        updateNavSelection()
                    }
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })
    }

    private fun hasMediaPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, mediaPermission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMediaPermissions() {
        val perms = mutableListOf(mediaPermission)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun saveCachedLibrary(videos: List<VideoItem>) {
        runCatching {
            val array = org.json.JSONArray()
            videos.forEach { video ->
                array.put(org.json.JSONObject().apply {
                    put("id", video.id); put("title", video.title); put("displayName", video.displayName)
                    put("uriString", video.uriString); put("path", video.path); put("folderName", video.folderName)
                    put("bucketId", video.bucketId); put("durationMs", video.durationMs); put("sizeBytes", video.sizeBytes)
                    put("width", video.width); put("height", video.height); put("dateAddedSec", video.dateAddedSec)
                    put("mimeType", video.mimeType)
                })
            }
            getSharedPreferences("ultramx_prefs", Context.MODE_PRIVATE).edit()
                .putString("cached_library_v1", array.toString()).apply()
        }.onFailure { android.util.Log.w("UltraMxPlayer", "Could not cache library", it) }
    }

    private fun loadCachedLibrary() {
        runCatching {
            val raw = getSharedPreferences("ultramx_prefs", Context.MODE_PRIVATE)
                .getString("cached_library_v1", null) ?: return
            val array = org.json.JSONArray(raw)
            val videos = ArrayList<VideoItem>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                videos.add(VideoItem(
                    id = item.optLong("id"), title = item.optString("title"),
                    displayName = item.optString("displayName"), uriString = item.optString("uriString"),
                    path = item.optString("path"), folderName = item.optString("folderName"),
                    bucketId = item.optString("bucketId"), durationMs = item.optLong("durationMs"),
                    sizeBytes = item.optLong("sizeBytes"), width = item.optInt("width"),
                    height = item.optInt("height"), dateAddedSec = item.optLong("dateAddedSec"),
                    mimeType = item.optString("mimeType", "video/*")
                ))
            }
            allVideos = MediaScanner.sortVideos(videos, prefs.sortOrder)
            allFolders = allVideos.groupBy { it.bucketId }.map { (bucketId, list) ->
                val first = list.first()
                VideoFolder(
                    bucketId = bucketId, name = first.folderName,
                    path = first.path.substringBeforeLast('/', first.folderName),
                    videos = list, totalSizeBytes = list.sumOf { it.sizeBytes },
                    latestDateSec = list.maxOfOrNull { it.dateAddedSec } ?: 0L
                )
            }
            renderCurrentView()
        }.onFailure { android.util.Log.w("UltraMxPlayer", "Could not restore cached library", it) }
    }

    private fun loadLibrary(showRefreshing: Boolean = false) {
        // onCreate and onResume can both request a scan. Never run two full
        // MediaStore + SAF traversals at the same time.
        if (libraryLoadJob?.isActive == true) {
            if (showRefreshing) b.swipeRefresh.isRefreshing = true
            return
        }

        // Initial discovery must never cover the whole screen with a spinner.
        // Show the normal empty-state shell immediately while scanning on Dispatchers.IO.
        val initialLoad = allFolders.isEmpty() && allVideos.isEmpty()
        if (initialLoad) {
            isLibraryLoading = true
            renderCurrentView()
        }
        if (showRefreshing) b.swipeRefresh.isRefreshing = true

        libraryLoadJob = lifecycleScope.launch {
            try {
                val (folders, videos) = MediaScanner.scanLibrary(this@MainActivity, prefs.sortOrder)
                isLibraryLoading = false
                allFolders = folders
                allVideos = videos
                saveCachedLibrary(videos)
                val previousBucketId = activeFolder?.bucketId
                if (previousBucketId != null) {
                    activeFolder = folders.firstOrNull { it.bucketId == previousBucketId }
                }
                // Replace the displayed data only after a complete scan. Existing
                // folders/videos remain visible while refresh is running.
                renderCurrentView()
                updateResumeFab()
            } catch (error: Exception) {
                isLibraryLoading = false
                android.util.Log.e("UltraMxPlayer", "Library refresh failed", error)
                // Do not clear the current library or leave the refresh indicator
                // spinning forever when a storage provider temporarily fails.
                if (allFolders.isNotEmpty() || allVideos.isNotEmpty()) {
                    renderCurrentView()
                } else {
                    updateEmptyState(hasPermission = true)
                }
                Toast.makeText(
                    this@MainActivity,
                    "Couldn't refresh videos. Your existing library is kept.",
                    Toast.LENGTH_SHORT
                ).show()
            } finally {
                b.swipeRefresh.isRefreshing = false
                libraryLoadJob = null
            }
        }
    }

    /** Styles the "ULTRA Player" pill in the header, and its copies in the settings previews. */
    /** The logo's look: a ring of glass around a pill in the accent colour. Also used by the buttons in About. */
    private fun logoGlass(view: View, source: () -> View?): android.graphics.drawable.Drawable {
        val density = resources.displayMetrics.density
        val logoOuterHalo = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = view,
            backdropSourceProvider = source,
            cornerRadiusPx = 999f * density,
            tintTop = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 42 else 160),
            tintBottom = ColorUtils.setAlphaComponent(if (palette.isDark) Color.BLACK else Color.parseColor("#E8EEF6"), if (palette.isDark) 46 else 130),
            strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 72 else 145),
            strokeWidthPx = 1f,
            fallbackBgColor = if (palette.isDark) Color.parseColor("#18181E") else Color.parseColor("#EAEEF4"),
            aggressive = prefs.aggressiveGlassBlur,
            clearShade = if (palette.isDark) 0.22f else 0.14f,
            clearSoftenDp = 2f
        )
        val logoInnerCore = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f),
                palette.primary,
                ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.14f)
            )
        ).apply {
            cornerRadius = 999f * density
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 60))
        }
        val haloPad = (5 * density).toInt()
        return android.graphics.drawable.LayerDrawable(arrayOf(logoOuterHalo, logoInnerCore)).apply {
            setLayerInset(1, haloPad, haloPad, haloPad, haloPad)
        }
    }

    private fun styleLogo(tv: TextView, source: () -> View?) {
        val titleSpan = android.text.SpannableString("ULTRA Player").apply {
            setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, 5, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.ScaleXSpan(1.06f), 0, 5, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        tv.text = titleSpan
        val dGlow = resources.displayMetrics.density
        tv.setTextColor(if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A"))
        val logoStyle = prefs.logoPillStyle
        tv.setShadowLayer(
            if (palette.isDark && logoStyle == com.sauravultra.ultramx.data.LogoPillStyle.MULTICOLOR) 8f * dGlow else 0f,
            0f,
            0f,
            if (palette.isDark && logoStyle == com.sauravultra.ultramx.data.LogoPillStyle.MULTICOLOR) Color.parseColor("#8800E5FF") else Color.TRANSPARENT
        )
        if (logoStyle == com.sauravultra.ultramx.data.LogoPillStyle.MULTICOLOR) {
            tv.background = object : android.graphics.drawable.Drawable() {
                private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                private val rimPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 1.5f * dGlow
                }
                private val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                }
                private val specularPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 1.0f * dGlow
                }

                override fun draw(canvas: android.graphics.Canvas) {
                    val w = bounds.width().toFloat()
                    val h = bounds.height().toFloat()
                    if (w <= 0f || h <= 0f) return
                    val rad = 32f * dGlow
                    val rect = android.graphics.RectF(bounds)

                    val rimColors = if (palette.isDark) {
                        intArrayOf(
                            Color.parseColor("#FF007F"),
                            Color.parseColor("#8A2BE2"),
                            Color.parseColor("#00E5FF"),
                            Color.parseColor("#FB923C")
                        )
                    } else {
                        intArrayOf(
                            Color.parseColor("#FF69B4"),
                            Color.parseColor("#40E0D0"),
                            Color.parseColor("#FFA07A")
                        )
                    }
                    val rimShader = android.graphics.LinearGradient(
                        0f, 0f, w, h * 0.4f, rimColors, null, android.graphics.Shader.TileMode.CLAMP
                    )

                    // Soft 360-degree iridescent outer bloom
                    glowPaint.shader = rimShader
                    val glowSteps = listOf(
                        Triple(2.0f * dGlow, 3.0f * dGlow, if (palette.isDark) 88 else 70),
                        Triple(4.5f * dGlow, 5.0f * dGlow, if (palette.isDark) 44 else 36),
                        Triple(7.5f * dGlow, 6.0f * dGlow, if (palette.isDark) 18 else 16)
                    )
                    glowSteps.forEach { (expand, sw, a) ->
                        glowPaint.alpha = a
                        glowPaint.strokeWidth = sw
                        val gr = android.graphics.RectF(
                            rect.left - expand, rect.top - expand,
                            rect.right + expand, rect.bottom + expand
                        )
                        canvas.drawRoundRect(gr, rad + expand, rad + expand, glowPaint)
                    }

                    // Frosted glass capsule fill
                    val fillColors = if (palette.isDark) {
                        intArrayOf(Color.parseColor("#C41A202B"), Color.parseColor("#B312141A"))
                    } else {
                        intArrayOf(Color.parseColor("#EAFFFFFF"), Color.parseColor("#C8F1F5F9"))
                    }
                    fillPaint.shader = android.graphics.LinearGradient(
                        0f, 0f, 0f, h, fillColors, null, android.graphics.Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(rect, rad, rad, fillPaint)

                    // Inner top-edge specular sheen
                    specularPaint.shader = android.graphics.LinearGradient(
                        0f, 0f, 0f, h * 0.55f,
                        Color.parseColor(if (palette.isDark) "#48FFFFFF" else "#CCFFFFFF"),
                        Color.TRANSPARENT,
                        android.graphics.Shader.TileMode.CLAMP
                    )
                    val innerRect = android.graphics.RectF(
                        rect.left + 1.5f * dGlow, rect.top + 1.5f * dGlow,
                        rect.right - 1.5f * dGlow, rect.bottom - 1.5f * dGlow
                    )
                    canvas.drawRoundRect(innerRect, rad - 1.5f * dGlow, rad - 1.5f * dGlow, specularPaint)

                    // Crisp 1.5dp iridescent gradient border rim
                    rimPaint.shader = rimShader
                    val rimRect = android.graphics.RectF(
                        rect.left + 0.75f * dGlow, rect.top + 0.75f * dGlow,
                        rect.right - 0.75f * dGlow, rect.bottom - 0.75f * dGlow
                    )
                    canvas.drawRoundRect(rimRect, rad, rad, rimPaint)
                }

                override fun setAlpha(alpha: Int) {}
                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            }
            tv.elevation = 0f
            tv.clipToOutline = false
        } else if (logoStyle == com.sauravultra.ultramx.data.LogoPillStyle.ACCENT_3D) {
            tv.setTextColor(Color.WHITE)
            val minimalBorder = ColorUtils.setAlphaComponent(Color.WHITE, 45)
            ThemeEngine.applyPillSurface(tv, palette.primary, minimalBorder, 32f, palette.primary)
        } else {
            val fill = if (palette.isDark) Color.parseColor("#E61A1D24") else Color.parseColor("#E6EEF1F6")
            val stroke = if (logoStyle == com.sauravultra.ultramx.data.LogoPillStyle.FOLDER_BORDER) {
                palette.strokeColor
            } else {
                Color.TRANSPARENT
            }
            ThemeEngine.applyPillSurface(tv, fill, stroke, 32f, palette.primary)
        }
        if (prefs.cinematicUiEnabled) {
            tv.text = "ULTRA Player"
            tv.setTypeface(null, android.graphics.Typeface.BOLD)
            val density = resources.displayMetrics.density
            tv.setTextColor(Color.WHITE)
            tv.backgroundTintList = null
            tv.background = logoGlass(tv, source)
            val iconRes = when (prefs.logoIconStyle) {
                1 -> R.drawable.ic_logo_frosted_play
                2 -> R.drawable.ic_logo_glass_prism
                else -> 0
            }
            if (iconRes != 0) {
                val dr = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, iconRes)?.mutate()
                val iconSz = (20 * density).toInt()
                dr?.setBounds(0, 0, iconSz, iconSz)
                tv.setCompoundDrawablesRelative(dr, null, null, null)
                tv.compoundDrawablePadding = (7 * density).toInt()
                tv.setPadding((18 * density).toInt(), (10 * density).toInt(), (23 * density).toInt(), (10 * density).toInt())
            } else {
                tv.setCompoundDrawablesRelative(null, null, null, null)
                tv.setPadding((23 * density).toInt(), (10 * density).toInt(), (23 * density).toInt(), (10 * density).toInt())
            }
            tv.clipToOutline = true
            tv.elevation = 0f
        }
    }

    private fun applyTheme() {
        palette = ThemeEngine.resolvePalette(this, prefs)
        ThemeEngine.applyRootBackground(b.rootContainer, palette)
        ThemeEngine.applyPlainHeader(b.headerTitleRow, palette, window, statusBarInsetPx)

        styleLogo(b.tvAppTitle) {
            when {
                b.swipeRefresh.visibility == View.VISIBLE -> b.swipeRefresh
                b.themesTabContainer.visibility == View.VISIBLE -> b.themesTabContainer
                b.streamsContainer.visibility == View.VISIBLE -> b.streamsContainer
                b.aboutProfileContainer.visibility == View.VISIBLE -> b.aboutProfileContainer
                else -> null
            }
        }
        applyProfileAvatar()

        val pillFill = if (prefs.cinematicUiEnabled) {
            if (palette.isDark) Color.parseColor("#141416") else Color.parseColor("#F4F4F5")
        } else {
            if (palette.isDark) Color.parseColor("#E61A1D24") else Color.parseColor("#F2FFFFFF")
        }
        val pillStroke = if (prefs.cinematicUiEnabled) {
            if (palette.isDark) Color.parseColor("#1F1F23") else Color.parseColor("#E4E4E7")
        } else {
            if (palette.isDark) Color.parseColor("#2D313C") else Color.parseColor("#D8E2EE")
        }
        val aggrGlass = prefs.aggressiveGlassBlur
        if (prefs.cinematicUiEnabled) {
            if (aggrGlass) {
                val baseBg = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    if (palette.isDark) {
                        intArrayOf(Color.parseColor("#08080E"), Color.parseColor("#040407"))
                    } else {
                        intArrayOf(Color.parseColor("#DCE4F2"), Color.parseColor("#E8ECF6"))
                    }
                )
                val glow1 = android.graphics.drawable.GradientDrawable().apply {
                    gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                    gradientRadius = 560f * resources.displayMetrics.density
                    setGradientCenter(0.15f, 0.18f)
                    colors = intArrayOf(
                        ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 108 else 82),
                        Color.TRANSPARENT
                    )
                }
                val glow2 = android.graphics.drawable.GradientDrawable().apply {
                    gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                    gradientRadius = 520f * resources.displayMetrics.density
                    setGradientCenter(0.86f, 0.62f)
                    colors = intArrayOf(
                        ColorUtils.setAlphaComponent(palette.secondary, if (palette.isDark) 92 else 70),
                        Color.TRANSPARENT
                    )
                }
                val glow3 = android.graphics.drawable.GradientDrawable().apply {
                    gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                    gradientRadius = 460f * resources.displayMetrics.density
                    setGradientCenter(0.28f, 0.88f)
                    colors = intArrayOf(
                        ColorUtils.setAlphaComponent(Color.parseColor("#38BDF8"), if (palette.isDark) 68 else 54),
                        Color.TRANSPARENT
                    )
                }
                b.rootContainer.background = android.graphics.drawable.LayerDrawable(arrayOf(baseBg, glow1, glow2, glow3))
            } else if (palette.isDark) {
                b.rootContainer.setBackgroundColor(Color.BLACK)
            } else {
                b.rootContainer.background = android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        ColorUtils.blendARGB(Color.parseColor("#EAEEF4"), palette.primary, 0.05f),
                        Color.parseColor("#EAEEF4")
                    )
                )
            }
            val pageTop = PageBackground.topColor(palette, prefs)
            val cherry = palette.primary
            b.tvQuickSearchLabel.visibility = View.VISIBLE
            b.bottomNavContainer.visibility = View.VISIBLE
            topCinematicNavRow?.visibility = View.GONE
            ThemeEngine.applyPillSurface(b.fabResumePlay, cherry, Color.WHITE, 999f)
            // Fade the page out under the status bar and title so scrolling cards don't clash with them.
            b.headerContainer.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(pageTop, 225),
                    ColorUtils.setAlphaComponent(pageTop, 120),
                    ColorUtils.setAlphaComponent(pageTop, 0)
                )
            )
        } else {
            b.tvQuickSearchLabel.visibility = View.VISIBLE
            b.bottomNavContainer.visibility = View.VISIBLE
            topCinematicNavRow?.visibility = View.GONE
        }
        PageBackground.create(palette, prefs)?.let { b.rootContainer.background = it }
        if (PageBackground.needsPhoto(prefs)) lifecycleScope.launch {
            if (PageBackground.loadPhoto(this@MainActivity, prefs)) applyTheme()
        }
        val dHeader = resources.displayMetrics.density
        val headerSourceProvider: () -> View? = {
            when {
                b.swipeRefresh.visibility == View.VISIBLE -> b.swipeRefresh
                b.themesTabContainer.visibility == View.VISIBLE -> b.themesTabContainer
                b.streamsContainer.visibility == View.VISIBLE -> b.streamsContainer
                b.aboutProfileContainer.visibility == View.VISIBLE -> b.aboutProfileContainer
                else -> null
            }
        }
        val headerTintTop = if (aggrGlass) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 48) else ColorUtils.setAlphaComponent(Color.WHITE, 116)
        } else {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 46) else ColorUtils.setAlphaComponent(Color.WHITE, 190)
        }
        val headerTintBot = if (aggrGlass) {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 18) else ColorUtils.setAlphaComponent(Color.parseColor("#EEF2F8"), 88)
        } else {
            if (palette.isDark) ColorUtils.setAlphaComponent(Color.BLACK, 52) else ColorUtils.setAlphaComponent(Color.parseColor("#E6ECF4"), 150)
        }
        val headerStroke = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 58 else 145)
        val headerFallback = if (palette.isDark) Color.parseColor("#0B0B10") else Color.parseColor("#EAEEF4")
        b.topSearchPill.background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = b.topSearchPill,
            backdropSourceProvider = headerSourceProvider,
            cornerRadiusPx = 999f * dHeader,
            tintTop = headerTintTop,
            tintBottom = headerTintBot,
            strokeColor = headerStroke,
            strokeWidthPx = 1f,
            fallbackBgColor = headerFallback,
            aggressive = aggrGlass,
            clearLive = false
        )
        b.headerMenuPill.background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = b.headerMenuPill,
            backdropSourceProvider = headerSourceProvider,
            cornerRadiusPx = 999f * dHeader,
            tintTop = headerTintTop,
            tintBottom = headerTintBot,
            strokeColor = headerStroke,
            strokeWidthPx = 1f,
            fallbackBgColor = headerFallback,
            aggressive = aggrGlass,
            clearLive = false
        )
        b.topSearchPill.clipToOutline = true
        b.headerMenuPill.clipToOutline = true
        b.topSearchPill.elevation = 0f
        b.headerMenuPill.elevation = 0f
        b.tvQuickSearchLabel.setTextColor(palette.textSecondary)
        if (prefs.clearLensEnabled) {
            b.tvQuickSearchLabel.visibility = View.GONE
            b.topSearchPill.setPadding((9 * dHeader).toInt(), 0, (9 * dHeader).toInt(), 0)
        } else {
            b.topSearchPill.setPadding((12 * dHeader).toInt(), 0, (14 * dHeader).toInt(), 0)
        }

        listOf(b.btnSearchToggle, b.btnHeaderMenu, b.btnBackToFolders, b.btnClearSearch)
            .forEach {
                it.setColorFilter(palette.textPrimary)
                ThemeEngine.applyIconPackToBarIcon(it, prefs.iconPackStyle)
            }

        buildKmFilterChips()

        ThemeEngine.applyPillSurface(b.otaBadgeDot, Color.parseColor("#EF4444"), Color.WHITE, 999f)

        ThemeEngine.applyCardSurface(b.searchBarCard, palette, cornerDp = 999f, elevated = true, clickableRipple = false)
        b.ivSearchIcon.setColorFilter(palette.textSecondary)
        b.etSearch.setTextColor(palette.textPrimary)
        b.etSearch.setHintTextColor(palette.textSecondary)

        b.tvFolderBreadcrumb.setTextColor(palette.textPrimary)
        b.tvFolderCount.setTextColor(palette.textSecondary)

        ThemeEngine.applyCardSurface(b.streamInputCard, palette, clickableRipple = false)
        b.tvStreamHeader.setTextColor(palette.textPrimary)
        b.tvStreamHint.setTextColor(palette.textSecondary)
        b.tvRecentStreamsLabel.setTextColor(palette.textPrimary)
        b.btnPlayStream.setBackgroundColor(palette.primary)
        listOf(b.etStreamTitle, b.etStreamUrl).forEach { et ->
            ThemeEngine.applyCardSurface(et, palette, cornerDp = 14f, elevated = true, clickableRipple = false)
            et.setTextColor(palette.textPrimary)
            et.setHintTextColor(palette.textSecondary)
        }

        val d = resources.displayMetrics.density
        val pad12 = (12 * d).toInt()
        b.profileCard.setPadding(pad12, pad12, pad12, pad12)
        b.aboutAppCard.setPadding(pad12, pad12, pad12, pad12)
        val pad8 = (8 * d).toInt()
        b.profileCard.setPadding(pad12, pad8, pad12, pad8)
        b.aboutAppCard.setPadding(pad12, pad8, pad12, pad8)
        b.aboutChangelogCard.setPadding(pad12, pad8, pad12, pad8)
        val aboutCardFill = if (palette.isDark) Color.parseColor("#08090B") else palette.surface
        val aboutCardBorder = if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.WHITE, 28)
        } else {
            ColorUtils.setAlphaComponent(Color.parseColor("#64748B"), 55)
        }
        val aboutRadPx = prefs.aboutCardRadiusDp.coerceIn(8, 32) * d
        listOf(b.profileCard, b.aboutAppCard, b.aboutChangelogCard).forEach { card ->
            card.background = if (prefs.clearLensEnabled) {
                com.sauravultra.ultramx.theme.ClearLensCardDrawable(aboutRadPx, d, palette.isDark)
            } else {
                android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = aboutRadPx
                    setColor(aboutCardFill)
                    setStroke(1, aboutCardBorder)
                }
            }
            card.elevation = 0f
        }
        // The row inside brings the padding, so the picture reaches the edges of the card.
        b.profileCard.setPadding(0, 0, 0, 0)
        b.aboutAppCard.setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        b.aboutChangelogCard.setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (14 * d).toInt())
        b.tvAboutBody.visibility = View.GONE
        b.tvAboutChangelogBody.visibility = View.VISIBLE
        b.tvAboutChangelogTitle.text = "What's New (Last 3 Versions)   ▾"
        b.aboutAppCard.setOnClickListener {
            b.tvAboutBody.visibility = if (b.tvAboutBody.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        b.aboutChangelogCard.setOnClickListener {
            val open = b.tvAboutChangelogBody.visibility != View.VISIBLE
            b.tvAboutChangelogBody.visibility = if (open) View.VISIBLE else View.GONE
            b.tvAboutChangelogTitle.text = if (open) "What's New (Last 3 Versions)   ▾" else "What's New (Last 3 Versions)   ›"
        }
        b.aboutAppCard.visibility = View.GONE
        val heroTag = "profile_hero_ref"
        var heroRow = b.profileCard.findViewWithTag<LinearLayout>(heroTag)
        if (heroRow == null) {
            val oldBtnRow = b.btnEditProfileName.parent as? android.view.ViewGroup
            (b.ivProfilePreview.parent as? android.view.ViewGroup)?.removeView(b.ivProfilePreview)
            (b.tvProfileName.parent as? android.view.ViewGroup)?.removeView(b.tvProfileName)
            (b.btnEditProfileName.parent as? android.view.ViewGroup)?.removeView(b.btnEditProfileName)
            (b.btnPickAvatarPhoto.parent as? android.view.ViewGroup)?.removeView(b.btnPickAvatarPhoto)
            (b.btnOpenSettingsFromAbout.parent as? android.view.ViewGroup)?.removeView(b.btnOpenSettingsFromAbout)
            (b.btnCheckOtaFromAbout.parent as? android.view.ViewGroup)?.removeView(b.btnCheckOtaFromAbout)
            if (oldBtnRow != null && oldBtnRow != b.profileCard) {
                oldBtnRow.visibility = View.GONE
            }
            // Remove any prior hero row
            b.profileCard.findViewWithTag<View>("profile_hero_3col")?.let { b.profileCard.removeView(it) }

            heroRow = LinearLayout(this).apply {
                tag = heroTag
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            // Left: thick frosted halo ring around circular avatar
            val ringSz = (92 * d).toInt()
            val ringPad = (3 * d).toInt()
            val avatarRing = android.widget.FrameLayout(this).apply {
                tag = "profile_avatar_ring"
                layoutParams = LinearLayout.LayoutParams(ringSz, ringSz).apply {
                    marginEnd = (16 * d).toInt()
                }
                setPadding(ringPad, ringPad, ringPad, ringPad)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 28) else Color.WHITE)
                    setStroke(1, if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 64) else Color.parseColor("#E2E8F0"))
                }
                elevation = 2f * d
            }
            b.ivProfilePreview.layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
            b.ivProfilePreview.setPadding(0, 0, 0, 0)
            b.ivProfilePreview.scaleType = ImageView.ScaleType.CENTER_CROP
            b.ivProfilePreview.clipToOutline = true
            b.ivProfilePreview.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) {
                    outline.setOval(0, 0, v.width, v.height)
                }
            }
            avatarRing.addView(b.ivProfilePreview)

            // Right: 2 stacked full-pill buttons (Name pill + Check OTA pill)
            val rightStack = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val pillH = (42 * d).toInt()
            b.tvProfileName.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pillH
            ).apply { bottomMargin = (10 * d).toInt() }
            b.tvProfileName.gravity = android.view.Gravity.CENTER
            b.tvProfileName.textSize = 15f
            b.tvProfileName.setTypeface(null, android.graphics.Typeface.BOLD)
            b.tvProfileName.maxLines = 1
            b.tvProfileName.ellipsize = android.text.TextUtils.TruncateAt.END

            b.btnCheckOtaFromAbout.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                pillH
            )
            rightStack.addView(b.tvProfileName)
            rightStack.addView(b.btnCheckOtaFromAbout)

            heroRow.addView(avatarRing)
            heroRow.addView(rightStack)
            rightStack.tag = "profile_plate"
            // The picture lies beside the row, not around it, so the glass plate can bend it without drawing itself.
            val scene = object : android.widget.ImageView(this) {
                // Takes the size of the card instead of giving it one.
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
                    setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0)
            }.apply {
                tag = "profile_scene"
                scaleType = ImageView.ScaleType.CENTER_CROP
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val match = android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            b.profileCard.addView(android.widget.FrameLayout(this).apply {
                addView(scene, android.widget.FrameLayout.LayoutParams(match, match))
                // Both fill the frame, which makes it measure them again once its height is known.
                addView(heroRow, android.widget.FrameLayout.LayoutParams(match, match))
            }, 0, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        styleProfilePlate(heroRow, aboutRadPx)
        b.btnEditProfileName.visibility = View.GONE
        b.btnOpenSettingsFromAbout.visibility = View.GONE
        b.btnPickAvatarPhoto.visibility = View.GONE
        b.btnCheckOtaFromAbout.visibility = View.VISIBLE
        b.btnCheckOtaFromAbout.text = "Check OTA"

        // Refresh ring size, button heights & colors on theme/customize change
        val liveRingSz = (prefs.aboutAvatarSizeDp.coerceIn(68, 120) * d).toInt()
        heroRow.findViewWithTag<View>("profile_avatar_ring")?.apply {
            layoutParams = (layoutParams as? LinearLayout.LayoutParams)?.apply {
                width = liveRingSz
                height = liveRingSz
            } ?: layoutParams
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 28) else Color.WHITE)
                setStroke(1, if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 64) else Color.parseColor("#E2E8F0"))
            }
        }
        val livePillH = (prefs.aboutBtnHeightDp.coerceIn(32, 56) * d).toInt()
        val livePillW = if (prefs.aboutBtnWidthDp > 0) (prefs.aboutBtnWidthDp.coerceIn(90, 260) * d).toInt() else LinearLayout.LayoutParams.MATCH_PARENT
        val liveBtnFont = prefs.aboutBtnFontSp.coerceIn(10, 20).toFloat()
        b.tvProfileName.layoutParams = (b.tvProfileName.layoutParams as? LinearLayout.LayoutParams)?.apply {
            height = livePillH
            width = livePillW
        } ?: b.tvProfileName.layoutParams
        b.tvProfileName.textSize = liveBtnFont
        b.btnCheckOtaFromAbout.layoutParams = (b.btnCheckOtaFromAbout.layoutParams as? LinearLayout.LayoutParams)?.apply {
            height = livePillH
            width = livePillW
        } ?: b.btnCheckOtaFromAbout.layoutParams
        b.btnCheckOtaFromAbout.textSize = liveBtnFont
        ThemeEngine.applyPillSurface(
            b.tvProfileName,
            palette.primary,
            ColorUtils.setAlphaComponent(Color.WHITE, 45),
            999f,
            palette.primary
        )
        b.tvProfileName.setTextColor(Color.WHITE)

        val openProfileEditPopup = View.OnClickListener {
            val menuBody = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
            }
            fun addMenuBtn(label: String, onClick: () -> Unit) {
                val tv = TextView(this).apply {
                    text = label
                    textSize = 13.5f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = android.view.Gravity.CENTER
                    setTextColor(palette.textPrimary)
                    setPadding((16 * d).toInt(), (12 * d).toInt(), (16 * d).toInt(), (12 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = (8 * d).toInt() }
                    ThemeEngine.applyPillSurface(
                        this,
                        if (palette.isDark) Color.parseColor("#20232A") else Color.parseColor("#F1F5F9"),
                        if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 42) else Color.parseColor("#CBD5E1"),
                        999f,
                        palette.textPrimary
                    )
                    setOnClickListener { onClick() }
                }
                menuBody.addView(tv)
            }
            addMenuBtn("✎  Edit Name") { showEditProfileNameDialog() }
            addMenuBtn("🖼  Gallery Photo") { avatarPickerLauncher.launch(arrayOf("image/*")) }
            ThemeEngine.showStyledDialog(
                context = this,
                palette = palette,
                title = "Edit Profile",
                bodyView = menuBody,
                positiveText = "Close",
                onPositive = {}
            )
        }
        b.ivProfilePreview.setOnClickListener(openProfileEditPopup)
        b.tvProfileName.setOnClickListener(openProfileEditPopup)

        b.btnCheckOtaFromAbout.apply {
            backgroundTintList = null
            strokeWidth = 0
            insetTop = 0
            insetBottom = 0
            cornerRadius = (999 * d).toInt()
            ThemeEngine.applyPillSurface(
                this,
                palette.primary,
                ColorUtils.setAlphaComponent(Color.WHITE, 45),
                999f,
                palette.primary
            )
            textSize = 13.5f
            minHeight = 0
            minimumHeight = 0
            maxLines = 1
            setPadding((14 * d).toInt(), (6 * d).toInt(), (14 * d).toInt(), (6 * d).toInt())
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.WHITE)
            invalidate()
        }
        if (prefs.cinematicUiEnabled) {
            listOf(b.tvProfileName, b.btnCheckOtaFromAbout).forEach { button ->
                // The card behind is plain, so the ring needs no picture of it.
                button.background = logoGlass(button) { null }
                button.stateListAnimator = null
                button.elevation = 0f
                button.foreground = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(ColorUtils.setAlphaComponent(Color.WHITE, 50)),
                    null,
                    android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 999f * d
                        setColor(Color.WHITE)
                    }
                )
            }
        } else {
            listOf(b.tvProfileName, b.btnCheckOtaFromAbout).forEach { it.foreground = null }
        }
        updateAboutStorageCard()
        b.tvProfileName.text = prefs.userProfileName
        b.tvProfileName.setTextColor(Color.WHITE)
        val avatarSz = (45 * d).toInt() // 20% smaller than 56dp
        val avatarPad = (3 * d).toInt()
        b.ivProfileAvatar.layoutParams = b.ivProfileAvatar.layoutParams.apply {
            width = avatarSz
            height = avatarSz
        }
        b.ivProfileAvatar.scaleType = ImageView.ScaleType.CENTER_CROP
        b.ivProfileAvatar.setPadding(avatarPad, avatarPad, avatarPad, avatarPad)
        b.ivProfileAvatar.background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = b.ivProfileAvatar,
            backdropSourceProvider = headerSourceProvider,
            cornerRadiusPx = 999f * d,
            tintTop = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 42 else 155),
            tintBottom = ColorUtils.setAlphaComponent(if (palette.isDark) Color.BLACK else Color.parseColor("#E8EEF6"), if (palette.isDark) 40 else 120),
            strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 72 else 145),
            strokeWidthPx = 1f,
            fallbackBgColor = if (palette.isDark) Color.parseColor("#18181E") else Color.parseColor("#EAEEF4"),
            aggressive = aggrGlass,
            clearLive = false
        )
        b.ivProfileAvatar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        b.ivProfileAvatar.clipToOutline = true
        b.ivProfileAvatar.elevation = 0f
        (b.tvProfileName.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.topMargin = (6 * d).toInt()
        b.tvChooseAvatarLabel.visibility = View.GONE
        b.avatarPickerRow.visibility = View.GONE
        b.tvAboutTitle.setTextColor(palette.textPrimary)
        b.tvAboutBody.setTextColor(palette.textSecondary)
        b.tvAboutChangelogTitle.setTextColor(palette.textPrimary)
        b.tvAboutChangelogBody.setTextColor(palette.textSecondary)
        b.tvAboutChangelogBody.text = com.sauravultra.ultramx.BuildConfig.WHATS_NEW

        ThemeEngine.applyCardSurface(b.emptyStateCard, palette, clickableRipple = false)
        b.ivEmptyIcon.setColorFilter(palette.primary)
        b.tvEmptyTitle.setTextColor(palette.textPrimary)
        b.tvEmptyBody.setTextColor(palette.textSecondary)
        b.btnEmptyPrimary.setBackgroundColor(palette.primary)

        val fabSourceProvider: () -> View? = {
            when {
                b.swipeRefresh.visibility == View.VISIBLE -> b.swipeRefresh
                b.streamsContainer.visibility == View.VISIBLE -> b.streamsContainer
                b.aboutProfileContainer.visibility == View.VISIBLE -> b.aboutProfileContainer
                else -> null
            }
        }
        val fabOuterHalo = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = b.fabResumePlay,
            backdropSourceProvider = fabSourceProvider,
            cornerRadiusPx = 999f * d,
            tintTop = ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.WHITE, if (palette.isDark) 42 else 170),
            tintBottom = ColorUtils.setAlphaComponent(if (palette.isDark) Color.BLACK else Color.parseColor("#E8EEF6"), if (palette.isDark) 48 else 140),
            strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 72 else 145),
            strokeWidthPx = 1f,
            fallbackBgColor = if (palette.isDark) Color.parseColor("#18181E") else Color.parseColor("#EAEEF4"),
            aggressive = aggrGlass,
            clearShade = 0.44f,
            clearSoftenDp = 3f
        )
        val fabInnerCore = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.22f),
                palette.primary,
                ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.16f)
            )
        ).apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 60))
        }
        val fabHaloInset = (6 * d).toInt()
        b.fabResumePlay.backgroundTintList = null
        b.fabResumePlay.background = android.graphics.drawable.LayerDrawable(arrayOf(fabOuterHalo, fabInnerCore)).apply {
            setLayerInset(1, fabHaloInset, fabHaloInset, fabHaloInset, fabHaloInset)
        }
        b.fabResumePlay.clearColorFilter()
        b.fabResumePlay.clipToOutline = true
        val fabPad = (18 * d).toInt()
        b.fabResumePlay.setPadding(fabPad, fabPad, fabPad, fabPad)
        b.fabResumePlay.elevation = 2f * d
        ThemeEngine.attachSpringTouch(b.fabResumePlay, palette.isFluid)

        ThemeEngine.applyBottomBarStyle(
            b.bottomNavContainer,
            palette,
            prefs.bottomBarStyle,
            prefs.bottomBarBlurEnabled,
            navBarInsetPx,
            surfaceStyle = prefs.bottomBarSurfaceStyle,
            blurIntensity = prefs.bottomBarBlurIntensity,
            liquidIntensity = prefs.bottomBarLiquidIntensity,
            cornerDp = prefs.bottomBarCornerDp
        )

        b.bottomNavContainer.background = BottomBarGlass.background(b.bottomNavContainer, palette, prefs) {
            when {
                b.swipeRefresh.visibility == View.VISIBLE -> b.swipeRefresh
                b.streamsContainer.visibility == View.VISIBLE -> b.streamsContainer
                b.themesTabContainer.visibility == View.VISIBLE -> b.themesTabContainer
                b.aboutProfileContainer.visibility == View.VISIBLE -> b.aboutProfileContainer
                else -> null
            }
        }
        b.bottomNavContainer.clipToOutline = true
        b.bottomNavContainer.elevation = 2f * d
        if (b.recyclerView.tag != "glass_scroll_hooked") {
            b.recyclerView.tag = "glass_scroll_hooked"
            b.recyclerView.setItemViewCacheSize(10)
            val invalidateGlass: () -> Unit = {
                b.bottomNavContainer.invalidate()
                b.tvAppTitle.invalidate()
                b.topSearchPill.invalidate()
                b.headerMenuPill.invalidate()
                b.fabResumePlay.invalidate()
                for (i in 0 until b.kmFilterChipsRow.childCount) {
                    b.kmFilterChipsRow.getChildAt(i)?.invalidate()
                }
            }
            var smallGlassTurn = false
            fun invalidateSmallGlass() {
                b.tvAppTitle.invalidate()
                if (b.fabResumePlay.visibility == View.VISIBLE) b.fabResumePlay.invalidate()
                if (b.kmQuickFilterScroll.visibility == View.VISIBLE) b.kmFilterChipsRow.invalidate()
            }
            var lastGlassInvalidateMs = 0L
            fun invalidateGlassThrottled() {
                if (prefs.clearLensEnabled) {
                    // The large bottom bar follows every frame, the small surfaces every second one.
                    b.bottomNavContainer.invalidate()
                    smallGlassTurn = !smallGlassTurn
                    if (smallGlassTurn) invalidateSmallGlass()
                    return
                }
                val now = android.os.SystemClock.uptimeMillis()
                if (now - lastGlassInvalidateMs >= 32L) {
                    lastGlassInvalidateMs = now
                    invalidateGlass()
                }
            }
            b.recyclerView.addOnScrollListener(object : androidx.recyclerview.widget.RecyclerView.OnScrollListener() {
                override fun onScrolled(recyclerView: androidx.recyclerview.widget.RecyclerView, dx: Int, dy: Int) {
                    if (dy != 0) invalidateGlassThrottled()
                }

                override fun onScrollStateChanged(recyclerView: androidx.recyclerview.widget.RecyclerView, newState: Int) {
                    if (newState == androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_IDLE && prefs.clearLensEnabled) invalidateSmallGlass()
                }
            })
            b.rootContainer.viewTreeObserver.addOnScrollChangedListener {
                if (b.swipeRefresh.visibility != View.VISIBLE) {
                    invalidateGlassThrottled()
                }
            }
        }
        b.headerContainer.elevation = 16f * d
        b.headerContainer.bringToFront()
        updateTopScrollLayout()

        listOf(b.ivNavFolders, b.ivNavVideos, b.ivNavStreams, b.ivNavAbout).forEach {
            ThemeEngine.applyIconPackToBarIcon(it, prefs.iconPackStyle)
        }

        ThemeEngine.applyFontRecursively(b.rootContainer, prefs.appFontStyle)
        updateNavSelection()
        updateResumeFab()
    }

    /** Clear Lens: the first card in About gets a picture and a glass plate like the folder cards. */
    private fun styleProfilePlate(row: View, radiusPx: Float) {
        val d = resources.displayMetrics.density
        val clear = prefs.clearLensEnabled
        val scene = b.profileCard.findViewWithTag<ImageView>("profile_scene") ?: return
        val plate = b.profileCard.findViewWithTag<View>("profile_plate") ?: return
        val edge = (14 * d).toInt()
        row.setPadding(edge, edge, edge, edge)
        scene.visibility = if (clear) View.VISIBLE else View.GONE
        if (!clear) {
            plate.setPadding(0, 0, 0, 0)
            plate.background = null
            return
        }
        val inside = (12 * d).toInt()
        plate.setPadding(inside, inside, inside, inside)
        plate.background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
            targetView = plate,
            backdropSourceProvider = { scene },
            cornerRadiusPx = (radiusPx - 4 * d).coerceAtLeast(10 * d),
            tintTop = Color.TRANSPARENT,
            tintBottom = Color.TRANSPARENT,
            strokeColor = Color.TRANSPARENT,
            strokeWidthPx = 0f,
            fallbackBgColor = Color.parseColor("#3A4152"),
            liquidGlass = true,
            glassIntensity = prefs.playerLiquidGlassIntensityPct.coerceIn(0, 300) / 100f,
            glassBorder = prefs.playerLiquidGlassBorderPct.coerceIn(0, 100) / 100f,
            clearShade = 0.22f,
            clearSoftenDp = 4f,
            clearStill = true
        )
        val base = if (palette.isDark) Color.parseColor("#12151C") else Color.parseColor("#E8EDF4")
        scene.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ColorUtils.blendARGB(base, palette.primary, 0.75f),
                ColorUtils.blendARGB(base, palette.primary, 0.30f),
                ColorUtils.blendARGB(base, palette.secondary, 0.60f)
            )
        )
        scene.foreground = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = radiusPx
            setStroke((1.1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 90 else 170))
        }
        scene.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }
        scene.clipToOutline = true
    }

    /** Puts a very soft version of the profile photo into the first card in About. Null leaves the accent colours. */
    private fun setProfileScene(photo: android.graphics.Bitmap?) {
        val scene = b.profileCard.findViewWithTag<ImageView>("profile_scene") ?: return
        // Shrinking to a few pixels and letting them grow again is a blur that costs nothing.
        scene.setImageBitmap(photo?.let {
            val small = android.graphics.Bitmap.createScaledBitmap(it, 48, 48, true)
            android.graphics.Bitmap.createScaledBitmap(small, 12, 12, true)
        })
        scene.invalidate()
        b.profileCard.findViewWithTag<View>("profile_plate")?.invalidate()
    }

    private fun applyProfileAvatar() {
        val customUri = prefs.userAvatarUri
        val idx = prefs.userAvatarIndex.coerceIn(0, avatarIcons.lastIndex)
        val targets = listOfNotNull(b.ivProfileAvatar, b.ivProfilePreview)
        val d = resources.displayMetrics.density
        val borderPx = (2f * d).toInt().coerceAtLeast(2)
        val borderColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 72 else 145)
        if (customUri.isBlank()) setProfileScene(null)
        targets.forEach { iv ->
            iv.clipToOutline = true
            iv.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            if (customUri.isNotBlank()) {
                try {
                    iv.clearColorFilter()
                    iv.scaleType = ImageView.ScaleType.FIT_CENTER
                    val rawBmp = contentResolver.openInputStream(Uri.parse(customUri))?.use { stream ->
                        android.graphics.BitmapFactory.decodeStream(stream)
                    }
                    val circularDrawable = if (rawBmp != null) {
                        val side = minOf(rawBmp.width, rawBmp.height)
                        val x = (rawBmp.width - side) / 2
                        val y = (rawBmp.height - side) / 2
                        val square = if (rawBmp.width == rawBmp.height) rawBmp else android.graphics.Bitmap.createBitmap(rawBmp, x, y, side, side)
                        androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(resources, square).apply {
                            isCircular = true
                            setAntiAlias(true)
                        }
                    } else null
                    if (iv == b.ivProfilePreview) setProfileScene(rawBmp)
                    if (iv == b.ivProfileAvatar) {
                        val pad = (3 * d).toInt()
                        iv.setPadding(pad, pad, pad, pad)
                        iv.background = android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            if (palette.isDark) intArrayOf(
                                ColorUtils.setAlphaComponent(Color.WHITE, 46),
                                ColorUtils.setAlphaComponent(Color.BLACK, 44)
                            ) else intArrayOf(
                                ColorUtils.setAlphaComponent(Color.WHITE, 180),
                                ColorUtils.setAlphaComponent(Color.parseColor("#E2E8F0"), 145)
                            )
                        ).apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setStroke(1, borderColor)
                        }
                    } else {
                        iv.background = null
                        iv.setPadding(0, 0, 0, 0)
                    }
                    iv.foreground = null
                    if (circularDrawable != null) {
                        iv.setImageDrawable(circularDrawable)
                    } else {
                        iv.setImageURI(Uri.parse(customUri))
                    }
                } catch (_: Exception) {
                    iv.foreground = null
                    ThemeEngine.applyPillSurface(iv, palette.primary, borderColor, 999f)
                    iv.setImageResource(avatarIcons[idx])
                    iv.setColorFilter(Color.WHITE)
                }
            } else {
                iv.foreground = null
                ThemeEngine.applyPillSurface(iv, palette.primary, borderColor, 999f)
                val pad = if (iv == b.ivProfileAvatar) (8 * d).toInt() else (14 * d).toInt()
                iv.setPadding(pad, pad, pad, pad)
                iv.setImageResource(avatarIcons[idx])
                iv.setColorFilter(Color.WHITE)
            }
        }

        // Bottom bar About icon: show selected profile photo if set, otherwise keep default icon
        if (customUri.isNotBlank()) {
            try {
                b.ivNavAbout.clipToOutline = true
                b.ivNavAbout.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        outline.setOval(0, 0, view.width, view.height)
                    }
                }
                b.ivNavAbout.scaleType = ImageView.ScaleType.CENTER_CROP
                b.ivNavAbout.clearColorFilter()
                b.ivNavAbout.setImageURI(Uri.parse(customUri))
            } catch (_: Exception) {
                b.ivNavAbout.clipToOutline = false
                b.ivNavAbout.scaleType = ImageView.ScaleType.FIT_CENTER
                b.ivNavAbout.setImageResource(R.drawable.ic_person)
            }
        } else {
            b.ivNavAbout.clipToOutline = false
            b.ivNavAbout.scaleType = ImageView.ScaleType.FIT_CENTER
            b.ivNavAbout.setImageResource(R.drawable.ic_person)
        }
    }

    private fun showAvatarCropDialog(uri: Uri) {
        val raw = try {
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }
        if (raw == null) {
            Toast.makeText(this, "Could not load selected image", Toast.LENGTH_SHORT).show()
            return
        }

        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val previewSize = (220 * d).toInt()
        val ivPreview = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(previewSize, previewSize).apply {
                bottomMargin = (12 * d).toInt()
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
        }
        container.addView(ivPreview)

        var zoomPct = 100
        var offsetXPct = 50
        var offsetYPct = 50

        fun buildCroppedBitmap(): Bitmap {
            val minDim = minOf(raw.width, raw.height)
            val cropSize = ((minDim * 100f) / zoomPct).toInt().coerceIn(32, minDim)
            val maxX = (raw.width - cropSize).coerceAtLeast(0)
            val maxY = (raw.height - cropSize).coerceAtLeast(0)
            val left = (maxX * (offsetXPct / 100f)).toInt()
            val top = (maxY * (offsetYPct / 100f)).toInt()
            val out = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(raw, Rect(left, top, left + cropSize, top + cropSize), Rect(0, 0, 256, 256), paint)
            return out
        }

        fun refreshPreview() {
            ivPreview.setImageBitmap(buildCroppedBitmap())
        }

        fun addCropSlider(label: String, initial: Int, maxVal: Int, onChange: (Int) -> Unit) {
            val tv = TextView(this).apply {
                text = label
                textSize = 12f
                setTextColor(palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            val sb = SeekBar(this).apply {
                max = maxVal
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        onChange(p)
                        refreshPreview()
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            container.addView(tv)
            container.addView(sb)
        }

        addCropSlider("Zoom", 0, 150) { zoomPct = 100 + it }
        addCropSlider("Horizontal Position", 50, 100) { offsetXPct = it }
        addCropSlider("Vertical Position", 50, 100) { offsetYPct = it }
        refreshPreview()

        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = "Crop Profile Photo",
            bodyView = container,
            positiveText = "Save Avatar",
            onPositive = {
                val cropped = buildCroppedBitmap()
                val file = File(filesDir, "profile_avatar_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { cropped.compress(Bitmap.CompressFormat.PNG, 95, it) }
                prefs.userAvatarUri = Uri.fromFile(file).toString()
                applyProfileAvatar()
                updateNavSelection()
                buildAvatarPickerRow()
            },
            negativeText = "Cancel"
        )
    }

    private fun buildAvatarPickerRow() {
        b.avatarPickerRow.removeAllViews()
        val d = resources.displayMetrics.density
        avatarIcons.forEachIndexed { idx, iconRes ->
            val selected = prefs.userAvatarUri.isBlank() && prefs.userAvatarIndex == idx
            val iv = android.widget.ImageView(this).apply {
                val size = (46 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (10 * d).toInt()
                }
                setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
                setImageResource(iconRes)
                setColorFilter(Color.WHITE)
                val fill = if (selected) palette.primary else palette.surfaceElevated
                val stroke = if (selected) Color.WHITE else palette.strokeColor
                ThemeEngine.applyPillSurface(this, fill, stroke, 999f, palette.primary)
                if (!selected) setColorFilter(palette.textPrimary)
                setOnClickListener {
                    prefs.userAvatarUri = ""
                    prefs.userAvatarIndex = idx
                    applyProfileAvatar()
                    updateNavSelection()
                    buildAvatarPickerRow()
                }
            }
            b.avatarPickerRow.addView(iv)
        }
    }

    private fun showEditProfileNameDialog() {
        val et = android.widget.EditText(this).apply {
            setText(prefs.userProfileName)
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            hint = "Enter display name"
        }
        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = "Edit Profile Name",
            bodyView = et,
            positiveText = "Save",
            onPositive = {
                val name = et.text?.toString()?.trim().orEmpty().ifBlank { "Ultra User" }
                prefs.userProfileName = name
                b.tvProfileName.text = name
            },
            negativeText = "Cancel"
        )
    }

    private var topCinematicNavRow: LinearLayout? = null

    private fun updateCinematicTopNav() {
        val d = resources.displayMetrics.density
        val row = topCinematicNavRow ?: LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((12 * d).toInt(), (4 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            val idx = b.headerContainer.indexOfChild(b.headerTitleRow) + 1
            b.headerContainer.addView(this, idx)
            topCinematicNavRow = this
        }
        row.visibility = View.VISIBLE
        row.removeAllViews()
        val cherry = palette.primary
        val inactiveColor = if (palette.isDark) Color.parseColor("#9CA3AF") else Color.parseColor("#52525B")
        val items = listOf(
            Triple(Tab.FOLDERS, "Folders", R.drawable.ic_folder),
            Triple(Tab.VIDEOS, "Videos", R.drawable.ic_video),
            Triple(Tab.THEMES, "Themes", R.drawable.ic_palette),
            Triple(Tab.ABOUT, "About", R.drawable.ic_person)
        )
        items.forEach { (tab, label, iconRes) ->
            val selected = currentTab == tab
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setPadding((4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                setOnClickListener {
                    currentTab = tab
                    if (tab == Tab.FOLDERS) activeFolder = null
                    updateNavSelection()
                    renderCurrentView()
                }
            }
            val topLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val iv = ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(if (selected) cherry else inactiveColor)
                layoutParams = LinearLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt()).apply {
                    marginEnd = (5 * d).toInt()
                }
            }
            val tv = TextView(this).apply {
                text = label
                textSize = 13f
                setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(if (selected) cherry else inactiveColor)
            }
            topLine.addView(iv)
            topLine.addView(tv)
            col.addView(topLine)

            val dot = View(this).apply {
                layoutParams = LinearLayout.LayoutParams((5 * d).toInt(), (5 * d).toInt()).apply {
                    topMargin = (4 * d).toInt()
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(cherry)
                }
                visibility = if (selected) View.VISIBLE else View.INVISIBLE
            }
            col.addView(dot)
            row.addView(col)
        }
    }

    private var navLensX = Float.NaN
    private var navLensAnimator: android.animation.ValueAnimator? = null

    /** Slides the Clear Lens magnifier to the selected tab and refreshes the glass for the new content. */
    private fun moveNavLens(selected: View) {
        val dock = b.bottomNavContainer.background as? com.sauravultra.ultramx.theme.ClearLensDockDrawable ?: return
        if (selected.width == 0) {
            selected.post { if (selected.width > 0) moveNavLens(selected) }
            return
        }
        val target = selected.left + selected.width / 2f
        val width = selected.width
        navLensAnimator?.cancel()
        if (navLensX.isNaN() || navLensX == target) {
            navLensX = target
            dock.setLens(target, width)
        } else {
            dock.setLens(navLensX, width)
            navLensAnimator = android.animation.ValueAnimator.ofFloat(navLensX, target).apply {
                duration = 360L
                interpolator = android.view.animation.OvershootInterpolator(1.1f)
                addUpdateListener {
                    navLensX = it.animatedValue as Float
                    dock.setLens(navLensX, width)
                }
                start()
            }
        }
        // The new tab lays out and loads thumbnails after this call, so sample it again as it settles.
        longArrayOf(60L, 240L, 700L).forEach { delay ->
            b.bottomNavContainer.postDelayed({
                b.bottomNavContainer.invalidate()
                b.fabResumePlay.invalidate()
                b.kmFilterChipsRow.invalidate()
            }, delay)
        }
    }

    private fun updateNavSelection() {
        val clearLens = prefs.clearLensEnabled
        topCinematicNavRow?.visibility = View.GONE
        val tabs = listOf(
            Triple(Tab.FOLDERS, b.navFolders, Pair(b.ivNavFolders, b.tvNavFolders)),
            Triple(Tab.VIDEOS, b.navVideos, Pair(b.ivNavVideos, b.tvNavVideos)),
            Triple(Tab.THEMES, b.navStreams, Pair(b.ivNavStreams, b.tvNavStreams)),
            Triple(Tab.ABOUT, b.navAbout, Pair(b.ivNavAbout, b.tvNavAbout))
        )
        val d = resources.displayMetrics.density
        tabs.forEach { (tab, container, icons) ->
            val selected = currentTab == tab
            val (iv, tv) = icons
            val color = if (selected) palette.primary else ColorUtils.setAlphaComponent(Color.WHITE, 245)
            if (tab == Tab.ABOUT && prefs.userAvatarUri.isNotBlank()) {
                iv.clearColorFilter()
            } else {
                iv.setColorFilter(color)
            }
            tv.setTextColor(if (clearLens) Color.WHITE else color)
            BottomBarGlass.styleTabIcon(iv, tabs.indexOfFirst { it.first == tab }, clearLens, keepImage = tab == Tab.ABOUT && prefs.userAvatarUri.isNotBlank())
            val iconScale = if (clearLens && selected) 1.1f else 1f
            iv.scaleX = iconScale
            iv.scaleY = iconScale
            tv.setShadowLayer(4f, 0f, 1.5f, ColorUtils.setAlphaComponent(Color.BLACK, if (selected) 90 else 165))
            if (selected) {
                container.background = BottomBarGlass.selectedPill(palette, prefs, d)
                if (clearLens) {
                    container.background = null
                    moveNavLens(container)
                }
                container.elevation = 0f
                container.animate().cancel()
                container.translationX = 0f
                container.scaleX = 0.94f
                container.scaleY = 0.94f
                container.alpha = 0.72f
                container.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(240L)
                    .setInterpolator(android.view.animation.PathInterpolator(0.22f, 1f, 0.36f, 1f))
                    .withLayer()
                    .start()
                iv.animate().cancel()
                iv.translationY = -2.5f * d
                iv.animate()
                    .translationY(0f)
                    .setDuration(240L)
                    .setInterpolator(android.view.animation.OvershootInterpolator(1.8f))
                    .start()
            } else {
                container.background = null
                container.elevation = 0f
                container.animate().cancel()
                container.translationX = 0f
                container.scaleX = 1f
                container.scaleY = 1f
                container.alpha = 1f
                iv.animate().cancel()
                iv.translationY = 0f
            }
            if (container.tag != "nav_liquid_spring") {
                container.tag = "nav_liquid_spring"
                container.setOnTouchListener { v, ev ->
                    when (ev.actionMasked) {
                        android.view.MotionEvent.ACTION_DOWN -> {
                            v.animate().cancel()
                            v.animate()
                                .scaleX(0.90f)
                                .scaleY(0.90f)
                                .alpha(0.86f)
                                .setDuration(90L)
                                .setInterpolator(android.view.animation.DecelerateInterpolator())
                                .withLayer()
                                .start()
                        }
                        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                            v.animate().cancel()
                            v.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .alpha(1f)
                                .setDuration(220L)
                                .setInterpolator(android.view.animation.OvershootInterpolator(1.6f))
                                .withLayer()
                                .start()
                        }
                    }
                    false
                }
            }
        }
    }

    private var filterChipsHiddenByLogo = false

    private fun updateTopScrollLayout() {
        val d = resources.displayMetrics.density
        val swipeLp = b.swipeRefresh.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
        val allowTopScroll = prefs.cinematicUiEnabled && prefs.cinematicScrollTopBar
        val gapPx = (6 * d).toInt()
        val applyTopPad: (Int) -> Unit = { h ->
            val pad = h + gapPx
            if (b.recyclerView.paddingTop != pad) {
                val atTop = !b.recyclerView.canScrollVertically(-1)
                b.recyclerView.setPadding(0, pad, 0, (110 * d).toInt())
                if (atTop) b.recyclerView.scrollToPosition(0)
            }
            listOf(b.themesTabContainer, b.aboutProfileContainer).forEach { sv ->
                if (sv.paddingTop != pad) {
                    sv.setPadding(sv.paddingLeft, pad, sv.paddingRight, (110 * d).toInt())
                }
            }
        }
        val topPad = b.headerContainer.bottom.takeIf { it > 0 } ?: (176 * d).toInt()
        if (allowTopScroll) {
            swipeLp?.topToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
            swipeLp?.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
            b.recyclerView.clipToPadding = false
            b.recyclerView.setPadding(0, topPad + gapPx, 0, (110 * d).toInt())
            if (b.headerContainer.tag != "top_pad_hooked") {
                b.headerContainer.tag = "top_pad_hooked"
                b.headerContainer.addOnLayoutChangeListener { v, _, _, _, bottom, _, _, _, oldBottom ->
                    if (prefs.cinematicUiEnabled && bottom > 0 && bottom != oldBottom) {
                        v.post { applyTopPad(bottom) }
                    }
                }
            }
            b.headerContainer.post {
                val h = b.headerContainer.bottom
                if (h > 0 && prefs.cinematicUiEnabled) applyTopPad(h)
            }
        } else {
            swipeLp?.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
            swipeLp?.topToBottom = R.id.headerContainer
            b.recyclerView.clipToPadding = false
            b.recyclerView.setPadding(0, 0, 0, (110 * d).toInt())
        }
        b.swipeRefresh.layoutParams = swipeLp

        val allowTabTopScroll = allowTopScroll
        listOf(b.themesTabContainer, b.aboutProfileContainer).forEach { sv ->
            val lp = sv.layoutParams as? androidx.constraintlayout.widget.ConstraintLayout.LayoutParams
            if (allowTabTopScroll) {
                lp?.topToBottom = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
                lp?.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                sv.clipToPadding = false
                sv.setPadding(sv.paddingLeft, topPad + gapPx, sv.paddingRight, (110 * d).toInt())
            } else {
                lp?.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET
                lp?.topToBottom = R.id.headerContainer
                sv.clipToPadding = false
                sv.setPadding(sv.paddingLeft, (8 * d).toInt(), sv.paddingRight, (110 * d).toInt())
            }
            sv.layoutParams = lp
        }
    }

    private fun renderCurrentView() {
        PreviewLibrary.folders = allFolders
        PreviewLibrary.videos = allVideos
        updateTopScrollLayout()
        if (currentTab == Tab.THEMES) {
            b.swipeRefresh.visibility = View.GONE
            b.emptyStateCard.visibility = View.GONE
            b.folderHeaderBar.visibility = View.GONE
            b.streamsContainer.visibility = View.GONE
            b.aboutProfileContainer.visibility = View.GONE
            b.kmQuickFilterScroll.visibility = View.GONE
            b.themesTabContainer.visibility = View.VISIBLE
            if (themesShownKey != themesKey()) renderHomeThemesTab()
            updateResumeFab()
            return
        }

        b.themesTabContainer.visibility = View.GONE

        if (currentTab == Tab.ABOUT) {
            b.swipeRefresh.visibility = View.GONE
            b.emptyStateCard.visibility = View.GONE
            b.folderHeaderBar.visibility = View.GONE
            b.streamsContainer.visibility = View.GONE
            b.kmQuickFilterScroll.visibility = View.GONE
            b.aboutProfileContainer.visibility = View.VISIBLE
            updateResumeFab()
            return
        }

        b.aboutProfileContainer.visibility = View.GONE
        b.kmQuickFilterScroll.visibility = View.VISIBLE

        if (currentTab == Tab.STREAMS) {
            b.swipeRefresh.visibility = View.GONE
            b.emptyStateCard.visibility = View.GONE
            b.folderHeaderBar.visibility = View.GONE
            b.streamsContainer.visibility = View.VISIBLE
            streamAdapter.submit(prefs.getRecentStreams(), palette)
            updateResumeFab()
            return
        }

        b.streamsContainer.visibility = View.GONE
        b.swipeRefresh.visibility = View.VISIBLE

        if (!hasMediaPermission()) {
            updateEmptyState(hasPermission = false)
            return
        }

        val q = searchQuery.lowercase(Locale.ROOT)
        val cols = prefs.homeGridColumns.coerceIn(1, 3)
        if (currentTab == Tab.FOLDERS && activeFolder == null && q.isEmpty()) {
            b.folderHeaderBar.visibility = View.GONE
            b.kmFilterChipsRow.visibility = if (filterChipsHiddenByLogo) View.GONE else View.VISIBLE
            val visibleFolders = allFolders.filter {
                prefs.showHiddenFolders || !prefs.isFolderHidden(it.bucketId)
            }.sortedByDescending { prefs.isFolderPinned(it.bucketId) }
            if (visibleFolders.isEmpty()) {
                b.swipeRefresh.visibility = View.GONE
                updateEmptyState(hasPermission = true)
            } else {
                b.emptyStateCard.visibility = View.GONE
                showList(folderAdapter, folderPool, cols)
                folderAdapter.submit(visibleFolders, palette)
            }
        } else {
            val folder = activeFolder
            b.folderHeaderBar.visibility = View.GONE
            b.kmFilterChipsRow.visibility = if (filterChipsHiddenByLogo) View.GONE else View.VISIBLE

            val videos = currentDisplayedVideos()
            if (videos.isEmpty()) {
                updateEmptyState(hasPermission = true)
            } else {
                b.emptyStateCard.visibility = View.GONE
                val useCinematic = prefs.cinematicUiEnabled
                videoAdapter.cinematicMode = useCinematic
                val videoCols = prefs.videoGridColumns.coerceIn(1, 3)
                showList(videoAdapter, videoPool, videoCols)
                if (groupSeriesPlaylists && activeSeriesVideos == null) {
                    val (displayList, countsMap, groupsMap) = buildSeriesVideoItems(videos)
                    activeSeriesGroups = groupsMap
                    videoAdapter.seriesPlaylistCounts = countsMap
                    videoAdapter.seriesPlaylistSizes = groupsMap.mapValues { (_, group) -> group.sumOf { it.sizeBytes } }
                    videoAdapter.submit(withContinueWatching(displayList), palette, useCinematic || videoCols > 1)
                    videoAdapter.notifyDataSetChanged()
                } else {
                    activeSeriesGroups = emptyMap()
                    videoAdapter.seriesPlaylistCounts = emptyMap()
                    videoAdapter.seriesPlaylistSizes = emptyMap()
                    videoAdapter.submit(withContinueWatching(videos), palette, useCinematic || videoCols > 1)
                    videoAdapter.notifyDataSetChanged()
                }
            }
            b.headerContainer.post { updateTopScrollLayout() }
        }
        updateResumeFab()
    }

    private fun buildClearLensFilterChips() {
        val d = resources.displayMetrics.density
        fun addChip(label: String, selected: Boolean, onClick: () -> Unit) {
            b.kmFilterChipsRow.addView(ClearLensKit.label(this, 13f, bold = true).apply {
                text = label
                isSelected = selected
                gravity = Gravity.CENTER
                setPadding(ClearLensKit.px(this@MainActivity, 16f), 0, ClearLensKit.px(this@MainActivity, 16f), 0)
                setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                setOnClickListener { onClick() }
            }, LinearLayout.LayoutParams(ClearLensKit.WRAP, ClearLensKit.px(this, 38f)).apply {
                marginEnd = ClearLensKit.px(this@MainActivity, 8f)
            })
        }
        // The row draws the glass for all chips at once from the page scrolling underneath.
        b.kmFilterChipsRow.background = com.sauravultra.ultramx.theme.GlassChipRowDrawable(
            b.kmFilterChipsRow, { b.swipeRefresh }, d, palette.isDark, PageBackground.topColor(palette, prefs), palette.primary
        )
        b.kmQuickFilterScroll.setOnScrollChangeListener { _, _, _, _, _ -> b.kmFilterChipsRow.invalidate() }
        if (currentTab == Tab.FOLDERS && activeFolder == null) {
            val style = if (prefs.homeGridColumns > 1) "Grid" else CLEAR_FOLDER_STYLES[prefs.clearFolderStyle]
            addChip("$style ▾", false) { showFolderStylePicker() }
        } else if (activeSeriesVideos == null) {
            addChip("Playlists", groupSeriesPlaylists) {
                groupSeriesPlaylists = !groupSeriesPlaylists
                buildKmFilterChips()
                renderCurrentView()
            }
        }
        QuickFilter.entries.forEach { filter ->
            addChip(filter.label, activeFilter == filter) {
                activeFilter = filter
                if (filter == QuickFilter.EXPLORER) {
                    currentTab = Tab.FOLDERS
                    activeFolder = null
                    updateNavSelection()
                } else if (filter != QuickFilter.ALL && currentTab == Tab.FOLDERS && activeFolder == null) {
                    currentTab = Tab.VIDEOS
                    updateNavSelection()
                }
                buildKmFilterChips()
                renderCurrentView()
            }
        }
        val onFolders = currentTab == Tab.FOLDERS && activeFolder == null
        val anyExpanded = if (onFolders) allFolders.any { !prefs.isFolderCollapsed(it.bucketId) }
        else currentDisplayedVideos().any { !prefs.isVideoCollapsed(it.uriString) }
        addChip(if (anyExpanded) "Collapse all" else "Expand all", false) {
            if (onFolders) {
                if (anyExpanded) prefs.collapseAllFolders(allFolders.map { it.bucketId }) else prefs.expandAllFolders()
                folderAdapter.notifyDataSetChanged()
            } else {
                if (anyExpanded) prefs.collapseAllVideos(currentDisplayedVideos().map { it.uriString }) else prefs.expandAllVideos()
                videoAdapter.notifyDataSetChanged()
            }
            buildKmFilterChips()
        }
    }

    /** Folder card style and columns, opened from the Folders tab, with the user's own folder as preview. */
    private fun showFolderStylePicker() {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val d = resources.displayMetrics.density
        fun choose(change: () -> Unit, fill: () -> Unit) {
            change()
            renderCurrentView()
            buildKmFilterChips()
            fill()
        }
        val preview = previews.cards(forFolders = true, maxHeightPx = (260 * d).toInt())
        body.addView(preview, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))
        val options = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(options)
        fun fill() {
            options.removeAllViews()
            val columns = prefs.homeGridColumns
            val wide = LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP)
            CLEAR_FOLDER_STYLES.mapIndexed { i, label ->
                Triple(label, columns == 1 && prefs.clearFolderStyle == i) {
                    choose({ prefs.homeGridColumns = 1; prefs.clearFolderStyle = i }, ::fill)
                }
            }.chunked(3).forEachIndexed { line, items ->
                options.addView(
                    ClearLensKit.segmented(this, items, palette.isDark),
                    LinearLayout.LayoutParams(wide).apply { topMargin = ((if (line == 0) 14 else 6) * d).toInt() }
                )
            }
            options.addView(ClearLensKit.segmented(this, listOf("1 column", "2 columns", "3 columns").mapIndexed { i, label ->
                Triple(label, columns == i + 1) { choose({ prefs.homeGridColumns = i + 1 }, ::fill) }
            }, palette.isDark), LinearLayout.LayoutParams(wide).apply { topMargin = (10 * d).toInt() })
            preview.refresh()
        }
        fill()
        ThemeEngine.showStyledDialog(context = this, palette = palette, title = "Folder Card Style", bodyView = body, positiveText = "Done")
    }

    private fun buildKmFilterChips() {
        b.kmFilterChipsRow.removeAllViews()
        b.kmFilterChipsRow.background = null
        val d = resources.displayMetrics.density
        if (prefs.clearLensEnabled) {
            buildClearLensFilterChips()
            return
        }
        if (prefs.cinematicUiEnabled) {
            val cherry = palette.primary
            val inactiveFill = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 42) else ColorUtils.setAlphaComponent(Color.WHITE, 210)
            val inactiveStroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 90) else ColorUtils.setAlphaComponent(Color.BLACK, 28)
            QuickFilter.entries.forEach { filter ->
                val selected = activeFilter == filter
                val chip = TextView(this).apply {
                    text = filter.label
                    textSize = 13f
                    setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setPadding((16 * d).toInt(), (7 * d).toInt(), (16 * d).toInt(), (7 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        (34 * d).toInt()
                    ).apply { marginEnd = (8 * d).toInt() }
                    if (selected) {
                        backgroundTintList = null
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                            cornerRadius = 999f * d
                            setColor(cherry)
                            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 65))
                        }
                        elevation = 0f
                    } else {
                        val chipSourceProvider: () -> View? = {
                            when {
                                b.swipeRefresh.visibility == View.VISIBLE -> b.swipeRefresh
                                b.streamsContainer.visibility == View.VISIBLE -> b.streamsContainer
                                b.themesTabContainer.visibility == View.VISIBLE -> b.themesTabContainer
                                b.aboutProfileContainer.visibility == View.VISIBLE -> b.aboutProfileContainer
                                else -> null
                            }
                        }
                        val aggr = prefs.aggressiveGlassBlur
                        background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
                            targetView = this,
                            backdropSourceProvider = chipSourceProvider,
                            cornerRadiusPx = 999f * d,
                            tintTop = if (aggr) {
                                if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 48)
                                else ColorUtils.setAlphaComponent(Color.WHITE, 116)
                            } else {
                                if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 46)
                                else ColorUtils.setAlphaComponent(Color.WHITE, 190)
                            },
                            tintBottom = if (aggr) {
                                if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 18)
                                else ColorUtils.setAlphaComponent(Color.parseColor("#EEF2F8"), 88)
                            } else {
                                if (palette.isDark) ColorUtils.setAlphaComponent(Color.BLACK, 52)
                                else ColorUtils.setAlphaComponent(Color.parseColor("#E6ECF4"), 150)
                            },
                            strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 58 else 145),
                            strokeWidthPx = 1f,
                            fallbackBgColor = if (palette.isDark) Color.parseColor("#0B0B10") else Color.parseColor("#EAEEF4"),
                            aggressive = aggr,
                            clearLive = false
                        )
                        clipToOutline = true
                    }
                    setTextColor(if (selected) Color.WHITE else if (palette.isDark) Color.WHITE else Color.parseColor("#09090B"))
                    setOnClickListener {
                        activeFilter = filter
                        if (filter == QuickFilter.EXPLORER) {
                            currentTab = Tab.FOLDERS
                            activeFolder = null
                            updateNavSelection()
                        } else if (filter != QuickFilter.ALL && currentTab == Tab.FOLDERS && activeFolder == null) {
                            currentTab = Tab.VIDEOS
                            updateNavSelection()
                        }
                        buildKmFilterChips()
                        renderCurrentView()
                    }
                }
                b.kmFilterChipsRow.addView(chip)
            }
            val onFoldersHome = currentTab == Tab.FOLDERS && activeFolder == null
            val anyExpanded = if (onFoldersHome) {
                allFolders.any { !prefs.isFolderCollapsed(it.bucketId) }
            } else {
                currentDisplayedVideos().any { !prefs.isVideoCollapsed(it.uriString) }
            }
            val toggleAllChip = TextView(this).apply {
                text = if (anyExpanded) "Collapse All" else "Expand All"
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                val aggr = prefs.aggressiveGlassBlur
                background = com.sauravultra.ultramx.theme.FrostedGlassBackdropDrawable(
                    targetView = this,
                    backdropSourceProvider = { b.swipeRefresh },
                    cornerRadiusPx = 999f * d,
                    tintTop = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 42 else 170),
                    tintBottom = if (palette.isDark) ColorUtils.setAlphaComponent(Color.BLACK, 52) else ColorUtils.setAlphaComponent(Color.parseColor("#E6ECF4"), 150),
                    strokeColor = ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 58 else 145),
                    strokeWidthPx = 1f,
                    fallbackBgColor = if (palette.isDark) Color.parseColor("#0B0B10") else Color.parseColor("#EAEEF4"),
                    aggressive = aggr,
                    clearLive = false
                )
                clipToOutline = true
                setTextColor(palette.primary)
                setOnClickListener {
                    if (onFoldersHome) {
                        if (anyExpanded) prefs.collapseAllFolders(allFolders.map { it.bucketId })
                        else prefs.expandAllFolders()
                        folderAdapter.notifyDataSetChanged()
                    } else {
                        val vids = currentDisplayedVideos()
                        if (anyExpanded) prefs.collapseAllVideos(vids.map { it.uriString })
                        else prefs.expandAllVideos()
                        videoAdapter.notifyDataSetChanged()
                    }
                    buildKmFilterChips()
                }
            }
            b.kmFilterChipsRow.addView(toggleAllChip)
            return
        }
        QuickFilter.entries.forEach { filter ->
            val selected = activeFilter == filter
            val chip = TextView(this).apply {
                text = filter.label
                textSize = 14f
                setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding((18 * d).toInt(), (9 * d).toInt(), (18 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (9 * d).toInt() }
                if (selected) {
                    val activeColors = intArrayOf(Color.parseColor("#FF2A40"), Color.parseColor("#E31B23"))
                    val bg = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, activeColors
                    ).apply {
                        cornerRadius = 24f * d
                        setStroke((1f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 90))
                    }
                    background = bg
                    elevation = 8f * d
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        outlineSpotShadowColor = Color.parseColor("#E31B23")
                        outlineAmbientShadowColor = Color.parseColor("#E31B23")
                    }
                    setTextColor(Color.WHITE)
                } else {
                    val fillTop = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 40) else ColorUtils.setAlphaComponent(Color.WHITE, 185)
                    val fillBot = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 14) else ColorUtils.setAlphaComponent(Color.WHITE, 120)
                    val stroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 88) else Color.WHITE
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(fillTop, fillBot)
                    ).apply {
                        cornerRadius = 999f * d
                        setStroke((1f * d).toInt().coerceAtLeast(1), stroke)
                    }
                    elevation = 2.5f * d
                    setTextColor(if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A"))
                }
                ThemeEngine.attachSpringTouch(this, palette.isFluid)
                setOnClickListener {
                    activeFilter = filter
                    if (filter == QuickFilter.EXPLORER) {
                        currentTab = Tab.FOLDERS
                        activeFolder = null
                        updateNavSelection()
                    } else if (filter != QuickFilter.ALL && currentTab == Tab.FOLDERS && activeFolder == null) {
                        currentTab = Tab.VIDEOS
                        updateNavSelection()
                    }
                    buildKmFilterChips()
                    renderCurrentView()
                }
            }
            b.kmFilterChipsRow.addView(chip)
        }

        // Context-aware Collapse All / Expand All toggle chip for Folders & Videos tabs
        val onFoldersHome = currentTab == Tab.FOLDERS && activeFolder == null
        val anyExpanded = if (onFoldersHome) {
            allFolders.any { !prefs.isFolderCollapsed(it.bucketId) }
        } else {
            currentDisplayedVideos().any { !prefs.isVideoCollapsed(it.uriString) }
        }
        val toggleAllChip = TextView(this).apply {
            text = if (anyExpanded) "Collapse All" else "Expand All"
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (9 * d).toInt() }
            val fillTop = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 40) else ColorUtils.setAlphaComponent(Color.WHITE, 185)
            val fillBot = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 14) else ColorUtils.setAlphaComponent(Color.WHITE, 120)
            val stroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 88) else Color.WHITE
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(fillTop, fillBot)
            ).apply {
                cornerRadius = 999f * d
                setStroke((1f * d).toInt().coerceAtLeast(1), stroke)
            }
            setTextColor(palette.primary)
            elevation = 2.5f * d
            ThemeEngine.attachSpringTouch(this, palette.isFluid)
            setOnClickListener {
                if (onFoldersHome) {
                    if (anyExpanded) prefs.collapseAllFolders(allFolders.map { it.bucketId })
                    else prefs.expandAllFolders()
                    folderAdapter.notifyDataSetChanged()
                } else {
                    val vids = currentDisplayedVideos()
                    if (anyExpanded) prefs.collapseAllVideos(vids.map { it.uriString })
                    else prefs.expandAllVideos()
                    videoAdapter.notifyDataSetChanged()
                }
                buildKmFilterChips()
            }
        }
        b.kmFilterChipsRow.addView(toggleAllChip)
    }

    private fun currentDisplayedVideos(): List<VideoItem> {
        val series = activeSeriesVideos?.let { list ->
            val liveUris = allVideos.mapTo(HashSet()) { it.uriString }
            list.filter { it.uriString in liveUris }.also {
                if (it.isEmpty()) activeSeriesVideos = null else activeSeriesVideos = it
            }
        }
        val base = series ?: activeFolder?.videos ?: allVideos
        val filteredByChip = when (activeFilter) {
            QuickFilter.ALL, QuickFilter.EXPLORER -> base
            QuickFilter.WATCHED -> base.filter { prefs.isWatched(it.uriString) }
            QuickFilter.FAVORITES -> base.filter { prefs.isFavorite(it.uriString) }
            QuickFilter.HD_4K -> base.filter { it.height >= 1080 || it.width >= 1920 }
        }
        val q = searchQuery.lowercase(Locale.ROOT)
        return if (q.isEmpty()) filteredByChip else filteredByChip.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.folderName.lowercase(Locale.ROOT).contains(q)
        }
    }

    private fun extractSeriesName(rawTitle: String): String {
        var s = rawTitle.substringBeforeLast('.')
            .replace(Regex("^\\[[^\\]]+\\]\\s*"), "")
            .replace('.', ' ')
            .replace('_', ' ')
        s = s.replace(Regex("(?i)\\b(S\\d{1,2}(?:\\s*[-_ ]?\\s*E\\d{1,3})?|Season\\s*\\d{1,2}|\\d{1,2}x\\d{1,3}|EP(?:ISODE)?\\.?\\s*\\d{1,3}|E\\d{2,3}|Part\\s*\\d{1,2}|Vol\\.?\\s*\\d{1,2}|#\\d{1,3})\\b.*$"), "")
        s = s.replace(Regex("(?i)\\b(1080p|720p|2160p|4k|480p|x264|x265|hevc|10bit|web[- ]?dl|bluray|hdrip|dual\\s*audio)\\b.*$"), "")
        s = s.replace(Regex("\\s*[\\[(][^\\])]*[\\])]\\s*$"), "")
        s = s.replace(Regex("\\s*[-–—:|]+\\s*\\d{1,3}\\s*$"), "")
        s = s.replace(Regex("\\s+\\d{1,3}\\s*$"), "")
        s = s.replace(Regex("\\s*[-–—:|]+\\s*$"), "").replace(Regex("\\s+"), " ").trim()
        return s.ifEmpty { rawTitle.trim() }
    }

    private fun buildSeriesVideoItems(
        videos: List<VideoItem>
    ): Triple<List<VideoItem>, Map<String, Int>, Map<String, List<VideoItem>>> {
        val grouped = LinkedHashMap<String, MutableList<VideoItem>>()
        val displayNames = HashMap<String, String>()
        for (v in videos) {
            val name = extractSeriesName(v.title)
            val key = name.lowercase(Locale.ROOT)
            if (!displayNames.containsKey(key)) displayNames[key] = name
            grouped.getOrPut(key) { mutableListOf() }.add(v)
        }
        val result = ArrayList<VideoItem>(grouped.size)
        val counts = HashMap<String, Int>()
        val groups = HashMap<String, List<VideoItem>>()
        for ((key, list) in grouped) {
            if (list.size >= 2) {
                val sorted = list.sortedBy { it.title.lowercase(Locale.ROOT) }
                val rep = sorted.first().copy(title = displayNames[key] ?: key)
                result.add(rep)
                counts[rep.uriString] = sorted.size
                groups[rep.uriString] = sorted
            } else {
                result.add(list.first())
            }
        }
        return Triple(result, counts, groups)
    }

    private fun updateEmptyState(hasPermission: Boolean) {
        b.emptyStateCard.visibility = View.VISIBLE
        if (!hasPermission) {
            b.tvEmptyTitle.text = "Media Access Required"
            b.tvEmptyBody.text = getString(R.string.permission_rationale)
            b.btnEmptyPrimary.text = getString(R.string.grant_permission)
        } else if (isLibraryLoading) {
            b.tvEmptyTitle.text = "Loading Your Library"
            b.tvEmptyBody.text = "Your videos will appear here as soon as the scan finishes. You can use the app while it loads."
            b.btnEmptyPrimary.text = "Open Video"
        } else {
            b.tvEmptyTitle.text = "No Videos Found"
            b.tvEmptyBody.text = "Pull down to refresh or open any video file directly."
            b.btnEmptyPrimary.text = "Refresh Library"
        }
    }

    private fun updateResumeFab() {
        b.otaBadgeDot.visibility = if (availableOtaRelease != null) View.VISIBLE else View.GONE
        b.fabResumePlay.visibility = if (currentTab != Tab.STREAMS && currentTab != Tab.ABOUT && currentTab != Tab.THEMES && allVideos.isNotEmpty()) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private val expandedClearRows = mutableSetOf<String>()

    /** Live preview with the Clear Lens switch, then brightness and accent colours. */
    private fun addClearThemesTop(accentRow: LinearLayout, refreshAll: () -> Unit) {
        val dark = palette.isDark
        fun dp(v: Float) = ClearLensKit.px(this, v)
        b.homeThemeControlsCard.addView(ClearLensKit.panel(this, dark).apply {
            addView(previews.cards(forFolders = true, maxHeightPx = dp(300f), plain = true),
                LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))
            addView(LinearLayout(this@MainActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(6f), dp(14f), dp(14f))
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(ClearLensKit.label(this@MainActivity, 16f, palette.textPrimary, bold = true).apply { text = "Clear Lens Glass" })
                    addView(ClearLensKit.label(this@MainActivity, 12.5f, palette.textSecondary).apply {
                        text = "Home tabs and player"
                        setPadding(0, dp(4f), 0, 0)
                    })
                }, LinearLayout.LayoutParams(0, ClearLensKit.WRAP, 1f))
                addView(MaterialSwitch(this@MainActivity).apply {
                    ThemeEngine.styleSwitch(this, palette)
                    contentDescription = "Clear Lens Glass"
                    isChecked = true
                    setOnCheckedChangeListener { _, on ->
                        prefs.clearLensEnabled = on
                        clearLensShown = on
                        refreshAll()
                    }
                })
            })
        })
        b.homeThemeControlsCard.addView(ClearLensKit.panel(this, dark).apply {
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
            val modes = com.sauravultra.ultramx.data.ThemeBrightness.entries.zip(listOf("Auto", "Light", "Dark", "AMOLED"))
            addView(ClearLensKit.segmented(this@MainActivity, modes.map { (mode, label) ->
                Triple(label, prefs.themeBrightness == mode) {
                    prefs.themeBrightness = mode
                    UltraMxApp.instance.applyNightMode(mode)
                    refreshAll()
                }
            }, dark), LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP).apply { bottomMargin = dp(15f) })
            addView(android.widget.HorizontalScrollView(this@MainActivity).apply {
                isHorizontalScrollBarEnabled = false
                addView(accentRow)
            })
        })
    }

    /** One settings row that opens its options underneath. Returns the container for those options. */
    private fun addClearThemesRow(rows: LinearLayout, title: String): LinearLayout {
        val density = resources.displayMetrics.density
        val icon: Int
        val color: String
        val label: String
        val value: String
        when {
            title.contains("Theme") -> {
                icon = R.drawable.ic_theme_contrast; color = "#E0457B"; label = "Style and effects"; value = prefs.designStyle.label
            }
            title.contains("Background") -> {
                icon = R.drawable.ic_palette; color = "#0EA5C6"; label = "Background"; value = PageBackground.STYLES[prefs.pageBgStyle]
            }
            title.contains("Folder") -> {
                icon = R.drawable.ic_theme_grid; color = "#2F6FFF"; label = "Folder cards"
                value = if (prefs.homeGridColumns > 1) "${prefs.homeGridColumns} columns" else CLEAR_FOLDER_STYLES[prefs.clearFolderStyle]
            }
            title.contains("Header") -> {
                icon = R.drawable.ic_theme_layers; color = "#8B5CF6"; label = "Logo and bottom bar"; value = prefs.bottomBarStyle.label
            }
            title.contains("Video") -> {
                icon = R.drawable.ic_nav_videos; color = "#F08A24"; label = "Video cards and player"
                value = if (prefs.videoGridColumns > 1) "${prefs.videoGridColumns} columns" else CLEAR_VIDEO_STYLES[if (prefs.clearVideoList) 0 else 1]
            }
            else -> {
                icon = R.drawable.ic_tune; color = "#17A673"; label = "Font and text size"; value = "${(prefs.appDpiScale * 100).toInt()}%"
            }
        }
        val open = label in expandedClearRows
        if (rows.childCount > 0) {
            rows.addView(View(this).apply {
                setBackgroundColor(ColorUtils.setAlphaComponent(palette.textPrimary, 24))
            }, LinearLayout.LayoutParams(ClearLensKit.MATCH, density.toInt().coerceAtLeast(1)).apply {
                marginStart = ClearLensKit.px(this@MainActivity, 59f)
                marginEnd = ClearLensKit.px(this@MainActivity, 14f)
            })
        }
        val row = ClearLensKit.settingRow(this, icon, Color.parseColor(color), label, value, open, palette.textPrimary, palette.textSecondary)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (open) View.VISIBLE else View.GONE
            setPadding((14 * density).toInt(), 0, (14 * density).toInt(), (16 * density).toInt())
        }
        row.setOnClickListener {
            val show = content.visibility != View.VISIBLE
            content.visibility = if (show) View.VISIBLE else View.GONE
            if (show) expandedClearRows.add(label) else expandedClearRows.remove(label)
            row.findViewWithTag<View>("chevron")?.animate()?.rotation(if (show) 90f else 0f)?.setDuration(160L)?.start()
        }
        rows.addView(row, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))
        rows.addView(content, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))
        return content
    }

    /** Round swatches: the accent colour, the ready-made sets and the user's own colour. */
    private fun buildBackgroundColors(refreshAll: () -> Unit): LinearLayout {
        val untinted = prefs.pageBgStyle == PageBackground.BLUR && prefs.pageBgTint == 0
        fun choose(index: Int) {
            prefs.pageBgColors = index
            if (untinted) prefs.pageBgTint = 35 // a picked colour should show
            refreshAll()
        }
        fun dp(v: Float) = ClearLensKit.px(this, v)
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val names = listOf("Accent") + PageBackground.COLORS.map { it.first } + "Custom"
        names.forEachIndexed { i, name ->
            val on = !untinted && prefs.pageBgColors.coerceAtMost(PageBackground.CUSTOM) == i
            val colors = PageBackground.colors(i, palette, prefs)
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                contentDescription = "$name background"
                addView(TextView(this@MainActivity).apply {
                    gravity = Gravity.CENTER
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    text = if (on) "✓" else if (i == PageBackground.CUSTOM) "+" else ""
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(colors[0], colors[1])
                    ).apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        if (on) setStroke(dp(2f), palette.textPrimary)
                    }
                }, LinearLayout.LayoutParams(dp(38f), dp(38f)))
                addView(ClearLensKit.label(this@MainActivity, 10.5f, if (on) palette.textPrimary else palette.textSecondary, bold = on).apply {
                    text = name
                    setPadding(0, dp(5f), 0, 0)
                })
                setOnClickListener {
                    if (i == PageBackground.CUSTOM) {
                        ColorPickerDialogHelper.showColorDialog(this@MainActivity, prefs, "Background Color", prefs.pageBgCustomColor) {
                            prefs.pageBgCustomColor = it
                            choose(i)
                        }
                    } else {
                        choose(i)
                    }
                }
            }, LinearLayout.LayoutParams(dp(58f), ClearLensKit.WRAP))
        }
        return row
    }

    private val expandedThemeCards = mutableSetOf("Theme, Brightness & Colors")

    private fun renderHomeThemesTab() {
        themesShownKey = themesKey()
        val d = resources.displayMetrics.density
        b.homeThemePreviewCard.visibility = View.GONE
        b.homeThemeControlsCard.background = null
        b.homeThemeControlsCard.elevation = 0f
        b.homeThemeControlsCard.setPadding(0, 0, 0, 0)
        b.btnOpenPlaybackSettings.backgroundTintList = null
        b.btnOpenPlaybackSettings.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#F43F5E"), Color.parseColor("#E11D48"), Color.parseColor("#BE123C"))
        ).apply {
            cornerRadius = 999f * d
        }
        b.btnOpenPlaybackSettings.elevation = 2f * d
        b.btnOpenPlaybackSettings.setTextColor(Color.WHITE)
        val clear = prefs.clearLensEnabled
        if (clear) {
            b.btnOpenPlaybackSettings.background = com.sauravultra.ultramx.theme.ClearLensCardDrawable(999f * d, d, palette.isDark)
            b.btnOpenPlaybackSettings.elevation = 0f
            b.btnOpenPlaybackSettings.setTextColor(palette.textPrimary)
        }

        b.homeThemeControlsCard.removeAllViews()

        fun refreshAll() {
            applyTheme()
            renderHomeThemesTab()
        }

        fun buildAccentRow(): LinearLayout {
            val accentRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            com.sauravultra.ultramx.data.AccentPreset.entries.forEach { preset ->
                val selected = prefs.customAccentHex == 0 && prefs.accentPreset == preset
                accentRow.addView(TextView(this).apply {
                    val sz = (32 * d).toInt()
                    layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (8 * d).toInt() }
                    gravity = Gravity.CENTER
                    text = if (selected) "✓" else ""
                    textSize = 12f
                    setTextColor(Color.WHITE)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(preset.primaryHex)
                        if (selected) setStroke((2 * d).toInt(), palette.textPrimary)
                    }
                    setOnClickListener {
                        prefs.accentPreset = preset
                        prefs.customAccentHex = 0
                        refreshAll()
                    }
                })
            }
            accentRow.addView(TextView(this).apply {
                text = "Custom"
                textSize = 11.5f
                setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
                ThemeEngine.applyPillSurface(this, palette.surfaceElevated, palette.strokeColor, 999f, palette.primary)
                setTextColor(palette.primary)
                setOnClickListener {
                    ColorPickerDialogHelper.showThemeColorDialog(this@MainActivity, prefs) {
                        refreshAll()
                    }
                }
            })
            return accentRow
        }

        var clearRows: LinearLayout? = null
        if (clear) {
            addClearThemesTop(buildAccentRow(), ::refreshAll)
            clearRows = ClearLensKit.panel(this, palette.isDark).also { b.homeThemeControlsCard.addView(it) }
        }

        fun createCard(title: String, subtitle: String? = null): LinearLayout {
            clearRows?.let { return addClearThemesRow(it, title) }
            val isExpanded = expandedThemeCards.contains(title)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * d).toInt() }
            }
            card.background = if (prefs.clearLensEnabled) {
                com.sauravultra.ultramx.theme.ClearLensCardDrawable(24f * d, d, palette.isDark)
            } else {
                ThemeEngine.frostedGradientDrawable(this, palette, 24f, elevated = true, forceGlass = true)
            }
            card.elevation = 0f

            val contentContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (isExpanded) View.VISIBLE else View.GONE
                setPadding(0, (10 * d).toInt(), 0, 0)
            }

            // 56dp double-layered glass halo medallion + crisp vector glyph
            val (medallionColors, medallionIconRes) = when {
                title.contains("Theme", ignoreCase = true) ->
                    intArrayOf(Color.parseColor("#F43F5E"), Color.parseColor("#E11D48")) to R.drawable.ic_theme_contrast
                title.contains("Background", ignoreCase = true) ->
                    intArrayOf(Color.parseColor("#22B8D6"), Color.parseColor("#0891B2")) to R.drawable.ic_palette
                title.contains("Folder", ignoreCase = true) ->
                    intArrayOf(Color.parseColor("#3B82F6"), Color.parseColor("#2563EB")) to R.drawable.ic_theme_grid
                title.contains("Header", ignoreCase = true) ->
                    intArrayOf(Color.parseColor("#A855F7"), Color.parseColor("#7C3AED")) to R.drawable.ic_theme_layers
                title.contains("Video", ignoreCase = true) ->
                    intArrayOf(Color.parseColor("#EC4899"), Color.parseColor("#DB2777")) to R.drawable.ic_theme_play
                else ->
                    intArrayOf(Color.parseColor("#F59E0B"), Color.parseColor("#D97706")) to 0
            }
            val medColorTop = medallionColors[0]
            val medColorBot = medallionColors[1]
            val medGlow = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                gradientRadius = 30f * d
                colors = intArrayOf(
                    ColorUtils.setAlphaComponent(medColorTop, if (palette.isDark) 96 else 56),
                    Color.TRANSPARENT
                )
            }
            val medOuterHalo = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                if (palette.isDark) intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, 46),
                    ColorUtils.setAlphaComponent(Color.BLACK, 64)
                ) else intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, 230),
                    ColorUtils.setAlphaComponent(Color.parseColor("#CBD5E1"), 165)
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(
                    1,
                    if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 72)
                    else ColorUtils.setAlphaComponent(medColorTop, 55)
                )
            }
            val medInnerCore = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.blendARGB(medColorTop, Color.WHITE, 0.16f),
                    medColorTop,
                    medColorBot
                )
            ).apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 95))
            }
            val medallion = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams((56 * d).toInt(), (56 * d).toInt()).apply {
                    marginEnd = (12 * d).toInt()
                }
                background = android.graphics.drawable.LayerDrawable(arrayOf(medGlow, medOuterHalo, medInnerCore)).apply {
                    val haloInset = (2 * d).toInt()
                    val coreInset = (7 * d).toInt()
                    setLayerInset(1, haloInset, haloInset, haloInset, haloInset)
                    setLayerInset(2, coreInset, coreInset, coreInset, coreInset)
                }
                if (medallionIconRes != 0) {
                    addView(ImageView(this@MainActivity).apply {
                        setImageResource(medallionIconRes)
                        setColorFilter(Color.WHITE)
                        val iconSz = (21 * d).toInt()
                        layoutParams = android.widget.FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
                    })
                } else {
                    addView(TextView(this@MainActivity).apply {
                        text = "Aa"
                        textSize = 18.5f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        layoutParams = android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER
                        )
                    })
                }
            }

            // Live preview badge
            val badgeText = when {
                title.contains("Theme", ignoreCase = true) -> if (palette.isDark) "Dark" else "Light"
                title.contains("Background", ignoreCase = true) -> PageBackground.STYLES[prefs.pageBgStyle]
                title.contains("Folder", ignoreCase = true) -> "Grid & Glass"
                title.contains("Header", ignoreCase = true) -> "Live Blur"
                title.contains("Video", ignoreCase = true) -> "16:9 Cinema"
                else -> "Default DPI"
            }
            val badgeColor = medColorTop
            val badgePill = TextView(this).apply {
                text = badgeText
                textSize = 10f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(badgeColor)
                setPadding((9 * d).toInt(), (4 * d).toInt(), (9 * d).toInt(), (4 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = (8 * d).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(ColorUtils.setAlphaComponent(badgeColor, if (palette.isDark) 36 else 22))
                    setStroke(1, ColorUtils.setAlphaComponent(badgeColor, 85))
                }
            }

            // 34dp circular glass chevron button
            val chevronTv = TextView(this).apply {
                text = if (isExpanded) "⌄" else "›"
                textSize = 17f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(Color.parseColor("#E11D48"))
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams((34 * d).toInt(), (34 * d).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(ColorUtils.setAlphaComponent(Color.parseColor("#E11D48"), if (palette.isDark) 32 else 18))
                    setStroke(1, ColorUtils.setAlphaComponent(Color.parseColor("#E11D48"), 68))
                }
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (8 * d).toInt()
                }
            }
            textCol.addView(TextView(this).apply {
                text = title
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(if (palette.isDark) Color.WHITE else Color.parseColor("#09090B"))
            })
            if (!subtitle.isNullOrBlank()) {
                textCol.addView(TextView(this).apply {
                    text = subtitle
                    textSize = 11.5f
                    setTextColor(if (palette.isDark) Color.parseColor("#A1A1AA") else Color.parseColor("#52525B"))
                    maxLines = 2
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }

            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(medallion)
                addView(textCol)
                addView(badgePill)
                addView(chevronTv)
                setOnClickListener {
                    if (expandedThemeCards.contains(title)) {
                        expandedThemeCards.remove(title)
                        contentContainer.visibility = View.GONE
                        chevronTv.text = "›"
                    } else {
                        expandedThemeCards.add(title)
                        contentContainer.visibility = View.VISIBLE
                        chevronTv.text = "⌄"
                    }
                }
            }
            ThemeEngine.attachSpringTouch(headerRow, palette.isFluid)

            card.addView(headerRow)
            card.addView(contentContainer)
            b.homeThemeControlsCard.addView(card)
            return contentContainer
        }

        fun addPreview(parent: LinearLayout, build: () -> View): LazyPreview =
            LazyPreview(this, build).also {
                parent.addView(it, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP).apply {
                    topMargin = (2 * d).toInt()
                    bottomMargin = (8 * d).toInt()
                })
            }

        fun addSubTitle(parent: LinearLayout, label: String) {
            parent.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                setPadding(0, (10 * d).toInt(), 0, (6 * d).toInt())
            })
        }

        fun addChipRow(parent: LinearLayout, items: List<Triple<String, Boolean, () -> Unit>>, scrollable: Boolean = false) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            items.forEach { (label, selected, onClick) ->
                row.addView(TextView(this).apply {
                    text = label
                    textSize = 11.5f
                    setTypeface(null, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
                    layoutParams = if (scrollable) {
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                            .apply { marginEnd = (6 * d).toInt() }
                    } else {
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            .apply { marginEnd = (6 * d).toInt() }
                    }
                    background = if (selected) {
                        android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                            intArrayOf(
                                ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f),
                                palette.primary,
                                ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.14f)
                            )
                        ).apply {
                            cornerRadius = 999f * d
                            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 72))
                        }
                    } else {
                        android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(
                                ColorUtils.setAlphaComponent(
                                    if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A"),
                                    if (palette.isDark) 24 else 14
                                )
                            )
                            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 48 else 120))
                        }
                    }
                    setTextColor(if (selected) Color.WHITE else palette.textPrimary)
                    elevation = 0f
                    ThemeEngine.attachSpringTouch(this, palette.isFluid)
                    setOnClickListener { onClick() }
                })
            }
            if (scrollable) {
                parent.addView(android.widget.HorizontalScrollView(this).apply {
                    isHorizontalScrollBarEnabled = false
                    addView(row)
                })
            } else {
                parent.addView(row)
            }
        }

        fun addToggle(parent: LinearLayout, label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
            parent.addView(MaterialSwitch(this).apply {
                ThemeEngine.styleSwitch(this, palette)
                text = label
                textSize = 13f
                setTextColor(palette.textPrimary)
                isChecked = checked
                setOnCheckedChangeListener { _, c -> onToggle(c) }
            })
        }

        fun addSeekSlider(
            parent: LinearLayout,
            label: String,
            minVal: Int,
            maxVal: Int,
            currentVal: Int,
            unit: String,
            onPreview: (Int) -> Unit = {},
            onCommit: (Int) -> Unit
        ) {
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (8 * d).toInt(), 0, (2 * d).toInt())
            }
            val tvLabel = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvVal = TextView(this).apply {
                text = "$currentVal$unit"
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.primary)
            }
            headerRow.addView(tvLabel)
            headerRow.addView(tvVal)
            parent.addView(headerRow)

            val sb = SeekBar(this).apply {
                max = (maxVal - minVal).coerceAtLeast(1)
                progress = (currentVal - minVal).coerceIn(0, max)
                ThemeEngine.styleThemedSeekBar(this, palette)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        tvVal.text = "${minVal + p}$unit"
                        if (fromUser) onPreview(minVal + p)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {
                        onCommit(minVal + (s?.progress ?: 0))
                    }
                })
            }
            parent.addView(sb)
        }

        // CARD 1: Design Style, Brightness (incl. System Dark Pitch Black) & Accent Color
        val cardDesign = createCard("Theme, Brightness & Colors", "Preview updates live across the app")
        addPreview(cardDesign) { previews.home() }
        if (!clear) addToggle(cardDesign, "Clear Lens Glass (Home tabs & Player)", prefs.clearLensEnabled) {
            prefs.clearLensEnabled = it; clearLensShown = it; refreshAll()
        }
        addToggle(cardDesign, "3D Glassmorphic UI (ColorOS 17)", prefs.glass3dEnabled) {
            prefs.glass3dEnabled = it; refreshAll()
        }
        addToggle(cardDesign, "Cinematic UI Mode (Top Nav & 16:9 Cards)", prefs.cinematicUiEnabled) {
            prefs.cinematicUiEnabled = it; refreshAll()
        }

        addSubTitle(cardDesign, "Design Style")
        addChipRow(
            cardDesign,
            listOf(
                Triple("Material 3", prefs.designStyle == DesignStyle.MATERIAL_3) {
                    prefs.designStyle = DesignStyle.MATERIAL_3; refreshAll()
                },
                Triple("ColorOS 17", prefs.designStyle == DesignStyle.COLOROS_17_FLUID) {
                    prefs.designStyle = DesignStyle.COLOROS_17_FLUID; refreshAll()
                },
                Triple("Colorful", prefs.designStyle == DesignStyle.COLORFUL) {
                    prefs.designStyle = DesignStyle.COLORFUL; refreshAll()
                }
            )
        )

        if (!clear) addSubTitle(cardDesign, "Surface Brightness")
        if (!clear) addChipRow(
            cardDesign,
            com.sauravultra.ultramx.data.ThemeBrightness.entries.map { mode ->
                Triple(mode.label, prefs.themeBrightness == mode) {
                    prefs.themeBrightness = mode
                    UltraMxApp.instance.applyNightMode(mode)
                    refreshAll()
                }
            },
            scrollable = true
        )
        addToggle(cardDesign, "Pitch Black when System Dark", prefs.systemDarkPitchBlack) {
            prefs.systemDarkPitchBlack = it; refreshAll()
        }

        if (!clear) addSubTitle(cardDesign, "Accent & Custom Color")
        if (!clear) cardDesign.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(buildAccentRow())
        })

        // Page background of all tabs
        val cardBackground = createCard("Page Background", "Colour, blur, glow or photo behind all tabs")
        val backgroundPreview = addPreview(cardBackground) { previews.home() }
        fun pickPhoto() = backgroundPickerLauncher.launch(
            androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
        addChipRow(cardBackground, PageBackground.ORDER.map { style ->
            Triple(PageBackground.STYLES[style], prefs.pageBgStyle == style) {
                if (style == PageBackground.PHOTO && prefs.pageBgPhotoStamp == 0L) {
                    pickPhoto()
                } else {
                    prefs.pageBgStyle = style
                    refreshAll()
                }
            }
        }, scrollable = true)
        fun addBackgroundSlider(label: String, max: Int, now: Int, live: Boolean, save: (Int) -> Unit) =
            addSeekSlider(cardBackground, label, 0, max, now, "%", onPreview = {
                if (live) {
                    save(it)
                    PageBackground.create(palette, prefs)?.let { page -> b.rootContainer.background = page }
                    backgroundPreview.refresh()
                }
            }) {
                save(it)
                applyTheme()
                backgroundPreview.refresh()
            }
        if (prefs.pageBgStyle == PageBackground.PLAIN || prefs.pageBgStyle == PageBackground.GLOW) {
            addSubTitle(cardBackground, "Background Color")
            cardBackground.addView(android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(buildBackgroundColors(::refreshAll))
            })
            addBackgroundSlider("Color Strength", 100, prefs.pageBgStrength, live = true) { prefs.pageBgStrength = it }
        } else if (prefs.pageBgStyle == PageBackground.BLUR) {
            addSubTitle(cardBackground, "Frosted glass without glow. Color is optional.")
            cardBackground.addView(android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(buildBackgroundColors(::refreshAll))
            })
            addBackgroundSlider("Color Tint", 100, prefs.pageBgTint, live = true) { prefs.pageBgTint = it }
        } else if (prefs.pageBgStyle == PageBackground.PHOTO) {
            addBackgroundSlider("Photo Blur", 100, prefs.pageBgBlur, live = false) { prefs.pageBgBlur = it }
            addBackgroundSlider("Photo Fade", 90, prefs.pageBgFade, live = true) { prefs.pageBgFade = it }
            addSubTitle(cardBackground, "More fade makes text easier to read")
            addChipRow(cardBackground, listOf(Triple("Change Photo", false, ::pickPhoto)))
        }

        // CARD 2: Homepage Folder, Icon Badge Shape & App Icon Pack
        val cardFolder = createCard("Homepage Folder & Icon Style", "Only options applicable to your active layout are shown")
        val isColorful = prefs.designStyle == DesignStyle.COLORFUL
        val colsPrev = prefs.homeGridColumns.coerceIn(1, 3)

        addPreview(cardFolder) { previews.cards(forFolders = true, maxHeightPx = (300 * d).toInt()) }
        addSubTitle(cardFolder, "Homepage Folder Columns")
        addChipRow(
            cardFolder,
            listOf(1 to "1 Column", 2 to "2 Columns", 3 to "3 Columns").map { (c, label) ->
                Triple(label, prefs.homeGridColumns == c) {
                    prefs.homeGridColumns = c
                    refreshAll()
                    renderCurrentView()
                }
            }
        )

        val modernCards = prefs.clearFolderCardsActive
        if (clear && colsPrev == 1) {
            addSubTitle(cardFolder, "Folder Card Style")
            addChipRow(cardFolder, CLEAR_FOLDER_STYLES.mapIndexed { style, label ->
                Triple(label, prefs.clearFolderStyle == style) {
                    prefs.clearFolderStyle = style
                    refreshAll()
                }
            }, scrollable = true)
        }
        val carouselActive = colsPrev == 1 && prefs.acrylicFolderCardsEnabled && !modernCards
        if (colsPrev == 1 && !modernCards) {
            addToggle(cardFolder, "3D Acrylic Folder Cards (Carousel)", prefs.acrylicFolderCardsEnabled) {
                prefs.acrylicFolderCardsEnabled = it
                refreshAll()
                renderCurrentView()
            }
        }

        if (carouselActive) {
            addSubTitle(cardFolder, "Folder Carousel Style")
            addChipRow(
                cardFolder,
                listOf(
                    Triple("3 Cards", prefs.folderCarouselStyle == 0) {
                        prefs.folderCarouselStyle = 0
                        refreshAll()
                        renderCurrentView()
                    },
                    Triple("5 Cards", prefs.folderCarouselStyle == 1) {
                        prefs.folderCarouselStyle = 1
                        refreshAll()
                        renderCurrentView()
                    },
                    Triple("5 Cards Pills", prefs.folderCarouselStyle == 2) {
                        prefs.folderCarouselStyle = 2
                        refreshAll()
                        renderCurrentView()
                    }
                )
            )
            // Row-height chips apply ONLY to the 3-Card acrylic layout
            if (prefs.folderCarouselStyle == 0) {
                addSubTitle(cardFolder, "3-Card Deck Height")
                addChipRow(
                    cardFolder,
                    listOf(
                        Triple("4 Rows (Default)", prefs.acrylicFolderRows == 4) {
                            prefs.acrylicFolderRows = 4
                            refreshAll()
                            renderCurrentView()
                        },
                        Triple("3 Rows (+40%)", prefs.acrylicFolderRows == 3) {
                            prefs.acrylicFolderRows = 3
                            refreshAll()
                            renderCurrentView()
                        }
                    )
                )
            }

        } else if (!modernCards) {
            addSubTitle(cardFolder, "Folder & Icon Shape")
            addChipRow(
                cardFolder,
                com.sauravultra.ultramx.data.FolderShape.entries.map { s ->
                    Triple(s.label, prefs.folderShape == s) {
                        prefs.folderShape = s; refreshAll()
                    }
                }
            )
        }

        addSubTitle(cardFolder, "App Icon Pack (Global)")
        addChipRow(
            cardFolder,
            com.sauravultra.ultramx.data.IconPackStyle.entries.map { p ->
                Triple(p.label, prefs.iconPackStyle == p) {
                    prefs.iconPackStyle = p; refreshAll()
                }
            },
            scrollable = true
        )

        addSubTitle(cardFolder, "Folder Card Surface")
        addChipRow(
            cardFolder,
            com.sauravultra.ultramx.data.FolderSurfaceStyle.entries.map { s ->
                Triple(s.label, prefs.folderSurfaceStyle == s) {
                    prefs.folderSurfaceStyle = s; refreshAll()
                }
            }
        )
        addToggle(cardFolder, "Folder & Icon Border", prefs.folderBorderEnabled) {
            prefs.folderBorderEnabled = it; refreshAll()
        }

        // CARD 3: Header Logo & Bottom Navigation Bar
        val cardBars = createCard("Header Logo & Bottom Bar", "Logo pill & floating bar controls")

        val barPreview = addPreview(cardBars) { previews.home() }

        addSubTitle(cardBars, "ULTRA Player Logo Pill Style")
        addChipRow(
            cardBars,
            com.sauravultra.ultramx.data.LogoPillStyle.entries.map { s ->
                Triple(s.label, prefs.logoPillStyle == s) {
                    prefs.logoPillStyle = s; refreshAll()
                }
            }
        )
        addSubTitle(cardBars, "ULTRA Player Logo Icon")
        addChipRow(
            cardBars,
            listOf(
                Triple("None", prefs.logoIconStyle == 0) { prefs.logoIconStyle = 0; refreshAll() },
                Triple("Frosted Play", prefs.logoIconStyle == 1) { prefs.logoIconStyle = 1; refreshAll() },
                Triple("Glass Prism", prefs.logoIconStyle == 2) { prefs.logoIconStyle = 2; refreshAll() }
            )
        )

        addSubTitle(cardBars, "Bottom Bar Shape")
        addChipRow(
            cardBars,
            com.sauravultra.ultramx.data.BottomBarStyle.entries.map { s ->
                Triple(s.label, prefs.bottomBarStyle == s) {
                    prefs.bottomBarStyle = s; refreshAll()
                }
            }
        )
        // The Clear Lens bar has one glass surface of its own, so these only apply to the original look.
        if (!clear) {
            addSubTitle(cardBars, "Bottom Bar Card Surface")
            addChipRow(
                cardBars,
                com.sauravultra.ultramx.data.FolderSurfaceStyle.entries.map { s ->
                    Triple(s.label, prefs.bottomBarSurfaceStyle == s) {
                        prefs.bottomBarSurfaceStyle = s; refreshAll()
                    }
                }
            )
            addToggle(cardBars, "Frosted Blur on Bottom Bar", prefs.bottomBarBlurEnabled) {
                prefs.bottomBarBlurEnabled = it; refreshAll()
            }
            addSeekSlider(cardBars, "Bottom Bar Blur Alpha (Min → Max)", 0, 100, prefs.bottomBarBlurIntensity, "%", onPreview = {
                prefs.bottomBarBlurIntensity = it; barPreview.refresh()
            }) {
                prefs.bottomBarBlurIntensity = it; refreshAll()
            }
        }
        addToggle(cardBars, "Scroll Videos Behind Top Bar (Cinematic)", prefs.cinematicScrollTopBar) {
            prefs.cinematicScrollTopBar = it; refreshAll()
        }

        // CARD 4: Video Card, Progress Bar & Player Bars
        val cardVideo = createCard("Video Card, Progress & Player Bars", "Inside-folder cards, seek & title widths")
        addPreview(cardVideo) { previews.cards(forFolders = false, maxHeightPx = (300 * d).toInt()) }

        addSubTitle(cardVideo, "Video List / Grid Columns")
        addChipRow(
            cardVideo,
            listOf(1, 2, 3).map { c ->
                Triple("$c Col", prefs.videoGridColumns == c) {
                    prefs.videoGridColumns = c
                    prefs.isGridView = c > 1
                    refreshAll()
                }
            }
        )
        if (clear && prefs.videoGridColumns == 1) {
            addSubTitle(cardVideo, "Video Card Style")
            addChipRow(cardVideo, CLEAR_VIDEO_STYLES.mapIndexed { i, label ->
                Triple(label, prefs.clearVideoList == (i == 0)) {
                    prefs.clearVideoList = i == 0
                    refreshAll()
                }
            })
        }
        addToggle(cardVideo, "Show FPS, Size & Quality Badges", prefs.showVideoProMeta) {
            prefs.showVideoProMeta = it; refreshAll()
        }
        addSubTitle(cardVideo, "Popup Menus")
        val popupPreview = addPreview(cardVideo) { previews.popup() }
        addSeekSlider(cardVideo, "Popup Frost Alpha / Opacity", 20, 100, prefs.popupMenuOpacity, "%", onPreview = {
            prefs.popupMenuOpacity = it; popupPreview.refresh()
        }) {
            prefs.popupMenuOpacity = it; refreshAll()
        }
        addSeekSlider(cardVideo, "Popup Menu Blur", 0, 100, prefs.popupMenuBlur, "%", onPreview = {
            prefs.popupMenuBlur = it; popupPreview.refresh()
        }) {
            prefs.popupMenuBlur = it; refreshAll()
        }
        addSubTitle(cardVideo, "Player")
        addPreview(cardVideo) { previews.player() }
        addToggle(cardVideo, "Liquid Glass Player HUD Blur", prefs.playerLiquidGlassBlur) {
            prefs.playerLiquidGlassBlur = it; refreshAll()
        }
        addToggle(cardVideo, "Aggressive Glassified Blur (All Tabs)", prefs.aggressiveGlassBlur) {
            prefs.aggressiveGlassBlur = it; refreshAll()
        }

        // CARD 5: Typography & Display DPI
        val cardFont = createCard("Typography & Display DPI", "Global font family & interface scale")
        val fontPreview = previews.FontPreview()
        cardFont.addView(fontPreview, LinearLayout.LayoutParams(ClearLensKit.MATCH, ClearLensKit.WRAP))

        addSubTitle(cardFont, "Application Font")
        addChipRow(
            cardFont,
            com.sauravultra.ultramx.data.AppFontStyle.entries.map { f ->
                Triple(f.label, prefs.appFontStyle == f) {
                    prefs.appFontStyle = f; refreshAll()
                }
            },
            scrollable = true
        )

        val currentFontPct = (prefs.appDpiScale * 100).toInt().coerceIn(30, 130)
        addSeekSlider(cardFont, "Font Size Scale (30% – 130%)", 30, 130, currentFontPct, "%", onPreview = { fontPreview.show(font = it) }) { pct ->
            prefs.appDpiScale = pct / 100f
            recreate()
        }
        val currentDisplayPct = (prefs.appDisplayDensityScale * 100).toInt().coerceIn(50, 130)
        addSeekSlider(cardFont, "Display Size / Element DPI (50% – 130%)", 50, 130, currentDisplayPct, "%", onPreview = { fontPreview.show(display = it) }) { pct ->
            prefs.appDisplayDensityScale = pct / 100f
            recreate()
        }

        ThemeEngine.applyFontRecursively(b.themesTabContainer, prefs.appFontStyle)
    }

    private fun showFolderMenu(folder: VideoFolder) {
        val d = resources.displayMetrics.density
        val isHidden = prefs.isFolderHidden(folder.bucketId)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
        }

        lateinit var dialogRef: androidx.appcompat.app.AlertDialog

        fun addMenuBtn(label: String, isDanger: Boolean = false, onClick: () -> Unit) {
            root.addView(TextView(this).apply {
                text = label
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * d).toInt() }
                val color = if (isDanger) Color.parseColor("#EF4444") else palette.primary
                // The glass behind lets more through in Clear Lens, so the writing is a little darker on light.
                setTextColor(if (prefs.clearLensEnabled && !palette.isDark) ColorUtils.blendARGB(color, Color.BLACK, 0.3f) else color)
                ThemeEngine.applyPillSurface(
                    this,
                    ColorUtils.setAlphaComponent(color, 22),
                    ColorUtils.setAlphaComponent(color, 70),
                    14f,
                    color
                )
                setOnClickListener {
                    dialogRef.dismiss()
                    onClick()
                }
            })
        }

        val isPinned = prefs.isFolderPinned(folder.bucketId)
        addMenuBtn(if (isPinned) "Unpin Folder" else "Pin Folder to Top") {
            val nowPinned = prefs.togglePinFolder(folder.bucketId)
            Toast.makeText(this, if (nowPinned) "Pinned ${folder.name}" else "Unpinned ${folder.name}", Toast.LENGTH_SHORT).show()
            renderCurrentView()
        }
        val isCollapsed = prefs.isFolderCollapsed(folder.bucketId)
        addMenuBtn(if (isCollapsed) "Expand Card" else "Collapse Card to Row") {
            prefs.setFolderCollapsed(folder.bucketId, !isCollapsed)
            folderAdapter.notifyDataSetChanged()
        }
        val anyFolderExpanded = allFolders.any { !prefs.isFolderCollapsed(it.bucketId) }
        addMenuBtn(if (anyFolderExpanded) "Collapse All Folders" else "Expand All Folders") {
            if (anyFolderExpanded) {
                prefs.collapseAllFolders(allFolders.map { it.bucketId })
            } else {
                prefs.expandAllFolders()
            }
            folderAdapter.notifyDataSetChanged()
        }

        addMenuBtn(if (isHidden) "Unhide Folder" else "Hide Folder") {
            prefs.setFolderHidden(folder.bucketId, !isHidden)
            Toast.makeText(
                this,
                if (isHidden) "${folder.name} unhidden" else "${folder.name} hidden (enable 'Show Hidden Folders' in menu to restore)",
                Toast.LENGTH_SHORT
            ).show()
            renderCurrentView()
        }

        addMenuBtn("Delete Folder (${folder.videos.size} videos)", isDanger = true) {
            val msg = TextView(this).apply {
                text = "Delete all ${folder.videos.size} videos in '${folder.name}' from device storage?"
                textSize = 14f
                setTextColor(palette.textSecondary)
            }
            ThemeEngine.showStyledDialog(
                context = this,
                palette = palette,
                title = "Delete Folder",
                bodyView = msg,
                positiveText = "Delete",
                onPositive = { deleteFolderVideos(folder) },
                negativeText = "Cancel"
            )
        }

        dialogRef = ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = folder.name,
            bodyView = root,
            positiveText = "Close"
        )
    }

    private fun deleteFolderVideos(folder: VideoFolder) {
        // Android's delete request only takes videos from its own list and fails on any other file.
        val (uris, files) = folder.videos.map { Uri.parse(it.uriString) }.partition { it.scheme == "content" }
        if (uris.isEmpty()) {
            val deleted = files.count { uri -> runCatching { File(uri.path.orEmpty()).delete() }.getOrDefault(false) }
            Toast.makeText(this, "Deleted $deleted items", Toast.LENGTH_SHORT).show()
            loadLibrary()
            return
        }
        if (files.isNotEmpty()) Toast.makeText(this, "Files that are still downloading are kept", Toast.LENGTH_LONG).show()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pi = MediaStore.createDeleteRequest(contentResolver, uris)
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } else {
                var deleted = 0
                uris.forEach { uri ->
                    deleted += contentResolver.delete(uri, null, null)
                }
                Toast.makeText(this, "Deleted $deleted items", Toast.LENGTH_SHORT).show()
                loadLibrary()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Delete failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun checkOtaSilently() {
        lifecycleScope.launch {
            val res = OtaUpdateManager.checkForUpdates()
            if (res is OtaCheckResult.UpdateAvailable) {
                availableOtaRelease = res.release
                updateResumeFab()
                if (!isFinishing && !isDestroyed) {
                    OtaBottomSheet(this@MainActivity, res.release).show()
                }
            }
        }
    }

    private fun showVideoMenu(video: VideoItem, anchor: View) {
        val d = resources.displayMetrics.density
        val cardWidth = (248 * d).toInt()
        lateinit var popupWin: android.widget.PopupWindow

        val cornerPx = 24f * d
        val menuOpacity = prefs.popupMenuOpacity / 94f
        val topCol = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#1E2028") else Color.parseColor("#FFFFFF"),
            ((if (palette.isDark) 156 else 188) * menuOpacity).toInt().coerceIn(40, 255)
        )
        val botCol = ColorUtils.setAlphaComponent(
            if (palette.isDark) Color.parseColor("#101218") else Color.parseColor("#EDF1F7"),
            (172 * menuOpacity).toInt().coerceIn(40, 255)
        )
        val tintLayer = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(topCol, botCol)
        ).apply {
            cornerRadius = cornerPx
            setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 82 else 175))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * d).toInt(), (14 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            background = tintLayer
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, cornerPx)
                }
            }
            clipToOutline = true
            elevation = 8f * d
        }

        val selectedVideos = videoAdapter.getSelectedVideos()
        val isMultiSelect = selectedVideos.size > 1

        val header = TextView(this).apply {
            text = if (isMultiSelect) "${selectedVideos.size} videos selected" else video.displayName
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding((4 * d).toInt(), 0, (4 * d).toInt(), (10 * d).toInt())
        }
        root.addView(header)

        val isFav = prefs.isFavorite(video.uriString)
        data class MenuAction(val id: Int, val label: String, val iconRes: Int, val accentTint: Int? = null)
        val isVideoCollapsed = prefs.isVideoCollapsed(video.uriString)
        val actions = if (isMultiSelect) {
            listOf(
                MenuAction(9, "Mark as New (${selectedVideos.size})", R.drawable.ic_video, palette.primary),
                MenuAction(12, "Collapse / Expand (${selectedVideos.size})", R.drawable.ic_folder),
                MenuAction(3, "Add to Favorites", R.drawable.ic_video),
                MenuAction(5, "Share (${selectedVideos.size})", R.drawable.ic_forward_10),
                MenuAction(7, "Copy to Folder", R.drawable.ic_folder),
                MenuAction(8, "Move to Folder", R.drawable.ic_folder),
                MenuAction(10, "Select All", R.drawable.ic_video),
                MenuAction(11, "Clear Selection", R.drawable.ic_close),
                MenuAction(6, "Delete (${selectedVideos.size})", R.drawable.ic_delete, Color.parseColor("#F43F5E"))
            )
        } else {
            listOf(
                MenuAction(1, "Play / Resume", R.drawable.ic_play, palette.primary),
                MenuAction(2, "Start from Beginning", R.drawable.ic_replay_10),
                MenuAction(9, "Mark as New", R.drawable.ic_video, palette.primary),
                MenuAction(12, if (isVideoCollapsed) "Expand Card" else "Collapse Card to Row", R.drawable.ic_folder),
                MenuAction(3, if (isFav) "Remove Favorite" else "Add to Favorites", R.drawable.ic_video),
                MenuAction(4, "Properties", R.drawable.ic_storage_chip),
                MenuAction(5, "Share", R.drawable.ic_forward_10),
                MenuAction(7, "Copy to Folder", R.drawable.ic_folder),
                MenuAction(8, "Move to Folder", R.drawable.ic_folder),
                MenuAction(6, "Delete", R.drawable.ic_delete, Color.parseColor("#F43F5E"))
            )
        }

        val list = currentDisplayedVideos()
        val idx = list.indexOfFirst { it.uriString == video.uriString }.coerceAtLeast(0)

        actions.forEachIndexed { index, act ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding((12 * d).toInt(), (9 * d).toInt(), (12 * d).toInt(), (9 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index < actions.lastIndex) bottomMargin = (6 * d).toInt()
                }
                val rowFill = when (act.id) {
                    1 -> ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 44 else 28)
                    6 -> ColorUtils.setAlphaComponent(Color.parseColor("#F43F5E"), if (palette.isDark) 34 else 22)
                    else -> ColorUtils.setAlphaComponent(
                        if (palette.isDark) Color.WHITE else Color.parseColor("#0F172A"),
                        if (palette.isDark) 18 else 12
                    )
                }
                val rowStroke = when (act.id) {
                    1 -> ColorUtils.setAlphaComponent(palette.primary, 110)
                    6 -> ColorUtils.setAlphaComponent(Color.parseColor("#F43F5E"), 95)
                    else -> ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 38 else 110)
                }
                val bgShape = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 14f * d
                    setColor(rowFill)
                    setStroke(1, rowStroke)
                }
                val mask = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 14f * d
                    setColor(Color.WHITE)
                }
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(ColorUtils.setAlphaComponent(palette.primary, 40)),
                    bgShape,
                    mask
                )
            }
            val icon = ImageView(this).apply {
                setImageResource(act.iconRes)
                setColorFilter(act.accentTint ?: palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams((16 * d).toInt(), (16 * d).toInt()).apply {
                    marginEnd = (10 * d).toInt()
                }
            }
            val label = TextView(this).apply {
                text = act.label
                textSize = 13.5f
                if (act.id == 1 || act.id == 6 || act.id == 9) setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(act.accentTint ?: palette.textPrimary)
            }
            row.addView(icon)
            row.addView(label)
            row.setOnClickListener {
                popupWin.dismiss()
                when (act.id) {
                    1 -> launchPlayer(list, idx, forceStartOver = false)
                    2 -> launchPlayer(list, idx, forceStartOver = true)
                    9 -> {
                        if (isMultiSelect) {
                            selectedVideos.forEach { prefs.markAsNew(it.uriString) }
                            Toast.makeText(this, "Marked ${selectedVideos.size} videos as New", Toast.LENGTH_SHORT).show()
                            videoAdapter.clearSelection()
                        } else {
                            prefs.markAsNew(video.uriString)
                        }
                        videoAdapter.notifyDataSetChanged()
                    }
                    12 -> {
                        if (isMultiSelect) {
                            val next = !isVideoCollapsed
                            selectedVideos.forEach { prefs.setVideoCollapsed(it.uriString, next) }
                            videoAdapter.clearSelection()
                        } else {
                            prefs.setVideoCollapsed(video.uriString, !isVideoCollapsed)
                        }
                        videoAdapter.notifyDataSetChanged()
                    }
                    3 -> {
                        if (isMultiSelect) {
                            selectedVideos.forEach { prefs.toggleFavorite(it.uriString) }
                            Toast.makeText(this, "Updated favorites for ${selectedVideos.size} videos", Toast.LENGTH_SHORT).show()
                            videoAdapter.clearSelection()
                        } else {
                            prefs.toggleFavorite(video.uriString)
                        }
                        videoAdapter.notifyDataSetChanged()
                    }
                    4 -> showPropertiesDialog(video)
                    5 -> {
                        if (isMultiSelect) {
                            val uris = ArrayList(selectedVideos.map { Uri.parse(it.uriString) })
                            val share = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                type = "video/*"
                                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(share, "Share ${uris.size} Videos"))
                        } else {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = video.mimeType.ifBlank { "video/*" }
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(video.uriString))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            startActivity(Intent.createChooser(share, "Share Video"))
                        }
                    }
                    6 -> if (isMultiSelect) deleteSelectedVideos() else deleteVideo(video)
                    7 -> if (isMultiSelect) transferSelectedVideos(isMove = false) else showFolderPickerDialog(video, isMove = false)
                    8 -> if (isMultiSelect) transferSelectedVideos(isMove = true) else showFolderPickerDialog(video, isMove = true)
                    10 -> videoAdapter.selectAll()
                    11 -> videoAdapter.clearSelection()
                }
            }
            root.addView(row)
        }
        ThemeEngine.applyFontRecursively(root, prefs.appFontStyle)

        popupWin = android.widget.PopupWindow(
            root,
            cardWidth,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            elevation = 12f * d
            root.measure(
                View.MeasureSpec.makeMeasureSpec(cardWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val loc = IntArray(2)
            anchor.getLocationOnScreen(loc)
            val screenH = resources.displayMetrics.heightPixels
            val popH = root.measuredHeight
            val spaceBelow = screenH - (loc[1] + anchor.height)
            if (spaceBelow < popH + (24 * d).toInt() && loc[1] > popH) {
                val targetX = (loc[0] + anchor.width - cardWidth).coerceAtLeast((12 * d).toInt())
                val targetY = (loc[1] - popH - (8 * d).toInt()).coerceAtLeast((24 * d).toInt())
                showAtLocation(b.rootContainer, Gravity.TOP or Gravity.START, targetX, targetY)
            } else {
                showAsDropDown(anchor, (-cardWidth + anchor.width), (4 * d).toInt())
            }
        }
        root.post {
            try {
                val w = root.width
                val h = root.height
                if (w <= 4 || h <= 4 || !popupWin.isShowing || prefs.popupMenuBlur <= 0) return@post
                val popLoc = IntArray(2)
                val srcLoc = IntArray(2)
                root.getLocationOnScreen(popLoc)
                b.rootContainer.getLocationOnScreen(srcLoc)
                val dx = (popLoc[0] - srcLoc[0]).toFloat()
                val dy = (popLoc[1] - srcLoc[1]).toFloat()
                val scale = 0.125f
                val bw = (w * scale).toInt().coerceIn(16, 160)
                val bh = (h * scale).toInt().coerceIn(16, 200)
                val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
                val cc = android.graphics.Canvas(bmp)
                cc.scale(bw.toFloat() / w.toFloat(), bh.toFloat() / h.toFloat())
                cc.translate(-dx, -dy)
                b.rootContainer.draw(cc)
                val pixels = IntArray(bw * bh)
                val tmp = IntArray(bw * bh)
                repeat(2) {
                    val rad = ((if (it == 0) 4 else 3) * prefs.popupMenuBlur / 75f).roundToInt().coerceAtLeast(1)
                    val div = rad * 2 + 1
                    bmp.getPixels(pixels, 0, bw, 0, 0, bw, bh)
                    for (y in 0 until bh) {
                        val row = y * bw
                        var rS = 0; var gS = 0; var bS = 0
                        for (i in -rad..rad) {
                            val px = pixels[row + i.coerceIn(0, bw - 1)]
                            rS += (px shr 16) and 0xFF; gS += (px shr 8) and 0xFF; bS += px and 0xFF
                        }
                        for (x in 0 until bw) {
                            tmp[row + x] = (0xFF shl 24) or ((rS / div) shl 16) or ((gS / div) shl 8) or (bS / div)
                            val pA = pixels[row + (x + rad + 1).coerceAtMost(bw - 1)]
                            val pR = pixels[row + (x - rad).coerceAtLeast(0)]
                            rS += ((pA shr 16) and 0xFF) - ((pR shr 16) and 0xFF)
                            gS += ((pA shr 8) and 0xFF) - ((pR shr 8) and 0xFF)
                            bS += (pA and 0xFF) - (pR and 0xFF)
                        }
                    }
                    for (x in 0 until bw) {
                        var rS = 0; var gS = 0; var bS = 0
                        for (i in -rad..rad) {
                            val py = tmp[i.coerceIn(0, bh - 1) * bw + x]
                            rS += (py shr 16) and 0xFF; gS += (py shr 8) and 0xFF; bS += py and 0xFF
                        }
                        for (y in 0 until bh) {
                            pixels[y * bw + x] = (0xFF shl 24) or ((rS / div) shl 16) or ((gS / div) shl 8) or (bS / div)
                            val pA = tmp[(y + rad + 1).coerceAtMost(bh - 1) * bw + x]
                            val pR = tmp[(y - rad).coerceAtLeast(0) * bw + x]
                            rS += ((pA shr 16) and 0xFF) - ((pR shr 16) and 0xFF)
                            gS += ((pA shr 8) and 0xFF) - ((pR shr 8) and 0xFF)
                            bS += (pA and 0xFF) - (pR and 0xFF)
                        }
                    }
                    bmp.setPixels(pixels, 0, bw, 0, 0, bw, bh)
                }
                val bmpDr = android.graphics.drawable.BitmapDrawable(resources, bmp)
                root.background = android.graphics.drawable.LayerDrawable(arrayOf(bmpDr, tintLayer))
                root.invalidate()
            } catch (_: Exception) {
            }
        }
    }

    private fun showFolderPickerDialog(video: VideoItem, isMove: Boolean) {
        val d = resources.displayMetrics.density
        val targetFolders = allFolders.filter { it.name != video.folderName }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val subtitle = TextView(this).apply {
            text = "${if (isMove) "Move" else "Copy"} \"${video.displayName}\" to:"
            textSize = 13f
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        container.addView(subtitle)

        val radioGroup = android.widget.RadioGroup(this).apply {
            orientation = android.widget.RadioGroup.VERTICAL
        }
        val tintList = android.content.res.ColorStateList.valueOf(palette.accent.primaryHex)
        val folderIndexByRadioId = mutableMapOf<Int, VideoFolder>()

        targetFolders.forEach { folder ->
            val rb = android.widget.RadioButton(this).apply {
                id = View.generateViewId()
                text = "${folder.name} (${folder.videos.size})"
                textSize = 14f
                setTextColor(palette.textPrimary)
                buttonTintList = tintList
                setPadding((6 * d).toInt(), (8 * d).toInt(), 0, (8 * d).toInt())
            }
            folderIndexByRadioId[rb.id] = folder
            radioGroup.addView(rb)
        }

        val newFolderRb = android.widget.RadioButton(this).apply {
            id = View.generateViewId()
            text = "+ Create New Folder"
            textSize = 14f
            setTextColor(palette.accent.primaryHex)
            buttonTintList = tintList
            setPadding((6 * d).toInt(), (8 * d).toInt(), 0, (8 * d).toInt())
        }
        radioGroup.addView(newFolderRb)
        container.addView(radioGroup)

        val newFolderInput = android.widget.EditText(this).apply {
            hint = "New folder name (in Movies/)"
            textSize = 14f
            setTextColor(palette.textPrimary)
            setHintTextColor(palette.textSecondary)
            setSingleLine(true)
            setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt(), (10 * d).toInt())
            visibility = if (targetFolders.isEmpty()) View.VISIBLE else View.GONE
        }
        container.addView(newFolderInput)

        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            newFolderInput.visibility = if (checkedId == newFolderRb.id) View.VISIBLE else View.GONE
        }

        if (targetFolders.isNotEmpty()) {
            radioGroup.check(folderIndexByRadioId.keys.first())
        } else {
            radioGroup.check(newFolderRb.id)
        }

        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = if (isMove) "Move Video" else "Copy Video",
            bodyView = container,
            positiveText = if (isMove) "Move" else "Copy",
            onPositive = {
                val checkedId = radioGroup.checkedRadioButtonId
                if (checkedId == newFolderRb.id) {
                    val rawName = newFolderInput.text.toString().trim()
                        .replace("/", "_")
                        .replace("\\", "_")
                    if (rawName.isBlank()) {
                        Toast.makeText(this, "Please enter a folder name", Toast.LENGTH_SHORT).show()
                    } else {
                        val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_MOVIES
                        )
                        val targetPath = File(moviesDir, rawName).absolutePath
                        executeVideoTransfer(video, targetPath, rawName, isMove)
                    }
                } else {
                    val folder = folderIndexByRadioId[checkedId]
                    if (folder != null) {
                        executeVideoTransfer(video, folder.path, folder.name, isMove)
                    }
                }
            },
            negativeText = "Cancel"
        )
    }

    private fun executeVideoTransfer(
        video: VideoItem,
        targetFolderPath: String,
        targetFolderName: String,
        isMove: Boolean
    ) {
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val statusTv = TextView(this).apply {
            text = "${if (isMove) "Moving" else "Copying"} ${video.displayName} to $targetFolderName..."
            textSize = 13f
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        val progressBar = android.widget.ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            progress = 0
            isIndeterminate = video.sizeBytes <= 0L
            progressTintList = android.content.res.ColorStateList.valueOf(palette.primary)
        }
        val pctTv = TextView(this).apply {
            text = "0% (${MediaScanner.formatSize(0L)} / ${MediaScanner.formatSize(video.sizeBytes)})"
            textSize = 12f
            setTextColor(palette.textSecondary)
            setPadding(0, (8 * d).toInt(), 0, 0)
        }
        body.addView(statusTv)
        body.addView(progressBar)
        body.addView(pctTv)

        val dialog = ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = if (isMove) "Moving Video" else "Copying Video",
            bodyView = body,
            positiveText = "Hide"
        )
        dialog.setCancelable(false)

        lifecycleScope.launch {
            val result = MediaScanner.copyOrMoveVideo(
                this@MainActivity,
                video,
                targetFolderPath,
                targetFolderName,
                isMove
            ) { copied, total ->
                if (total > 0L) {
                    val pct = ((copied * 100L) / total).toInt().coerceIn(0, 100)
                    progressBar.isIndeterminate = false
                    progressBar.progress = pct
                    pctTv.text = "$pct% (${MediaScanner.formatSize(copied)} / ${MediaScanner.formatSize(total)})"
                } else {
                    progressBar.isIndeterminate = true
                    pctTv.text = MediaScanner.formatSize(copied)
                }
            }
            if (dialog.isShowing) dialog.dismiss()
            if (result.success) {
                val pendingUri = result.pendingDeleteUri
                if (isMove && pendingUri != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pending = MediaStore.createDeleteRequest(contentResolver, listOf(pendingUri))
                        deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    } else {
                        try {
                            contentResolver.delete(pendingUri, null, null)
                        } catch (_: Exception) {
                        }
                    }
                }
                Toast.makeText(
                    this@MainActivity,
                    "${if (isMove) "Moved" else "Copied"} to $targetFolderName",
                    Toast.LENGTH_SHORT
                ).show()
                loadLibrary()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    result.errorMessage ?: "Transfer failed",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private var multiSelectBar: LinearLayout? = null

    private fun updateSelectionUi(count: Int) {
        if (count > 0) {
            b.tvAppTitle.text = "$count selected"
            b.tvAppTitle.setOnClickListener { videoAdapter.clearSelection() }
            showBottomMultiSelectBar(count)
        } else {
            b.tvAppTitle.text = android.text.SpannableString("ULTRA Player").apply {
                setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, 5, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(android.text.style.ScaleXSpan(1.06f), 0, 5, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            b.tvAppTitle.setOnClickListener(null)
            multiSelectBar?.visibility = View.GONE
        }
    }

    private fun showBottomMultiSelectBar(count: Int) {
        val d = resources.displayMetrics.density
        val bar = multiSelectBar ?: LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            val lp = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(
                0,
                androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID
                bottomToTop = b.bottomNavContainer.id
                setMargins((14 * d).toInt(), 0, (14 * d).toInt(), (10 * d).toInt())
            }
            layoutParams = lp
            elevation = 12f * d
            (b.rootContainer as? android.view.ViewGroup)?.addView(this)
            multiSelectBar = this
        }
        bar.background = ThemeEngine.frostedGradientDrawable(this, palette, 22f, elevated = true, opacityPct = prefs.popupMenuOpacity)
        bar.clipToOutline = true
        bar.removeAllViews()
        val countLabel = TextView(this).apply {
            text = "$count selected"
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((6 * d).toInt(), (8 * d).toInt(), (6 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        bar.addView(countLabel)

        val btnAll = TextView(this).apply {
            text = "All"
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            gravity = android.view.Gravity.CENTER
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            setOnClickListener { videoAdapter.selectAll() }
        }
        ThemeEngine.attachSpringTouch(btnAll, palette.isFluid)
        bar.addView(btnAll)

        val btnClear = TextView(this).apply {
            text = "Clear"
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textSecondary)
            gravity = android.view.Gravity.CENTER
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            setOnClickListener { videoAdapter.clearSelection() }
        }
        ThemeEngine.attachSpringTouch(btnClear, palette.isFluid)
        bar.addView(btnClear)

        val btnOptions = TextView(this).apply {
            text = "Options ⋮"
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = android.view.Gravity.CENTER
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (6 * d).toInt() }
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.20f),
                    palette.primary,
                    ColorUtils.blendARGB(palette.primary, Color.BLACK, 0.14f)
                )
            ).apply {
                cornerRadius = 999f * d
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 60))
            }
            setOnClickListener { anchor ->
                val target = videoAdapter.getSelectedVideos().firstOrNull() ?: return@setOnClickListener
                showVideoMenu(target, anchor)
            }
        }
        ThemeEngine.attachSpringTouch(btnOptions, palette.isFluid)
        bar.addView(btnOptions)
        bar.visibility = View.VISIBLE
    }

    private var aboutStorageCard: LinearLayout? = null

    private fun updateAboutStorageCard() {
        val parent = b.aboutAppCard.parent as? android.view.ViewGroup ?: return
        val d = resources.displayMetrics.density
        val card = aboutStorageCard ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (8 * d).toInt() }
            val idx = parent.indexOfChild(b.aboutAppCard).coerceAtLeast(0)
            parent.addView(this, idx)
            aboutStorageCard = this
        }
        val cardFill = if (palette.isDark) Color.parseColor("#08090B") else ColorUtils.setAlphaComponent(Color.WHITE, 215)
        val cardStroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 34) else ColorUtils.setAlphaComponent(Color.parseColor("#64748B"), 55)
        card.background = if (prefs.clearLensEnabled) {
            com.sauravultra.ultramx.theme.ClearLensCardDrawable(prefs.aboutCardRadiusDp.coerceIn(8, 32) * d, d, palette.isDark)
        } else {
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = prefs.aboutCardRadiusDp.coerceIn(8, 32) * d
                setColor(cardFill)
                setStroke(1, cardStroke)
            }
        }
        card.setPadding((16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
        card.elevation = 0f
        card.removeAllViews()

        val totalVideoBytes = allVideos.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val stat = runCatching {
            android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path)
        }.getOrNull()
        val totalDeviceBytes = stat?.totalBytes?.coerceAtLeast(1L) ?: (totalVideoBytes + (100L * 1024 * 1024 * 1024))
        val freeDeviceBytes = stat?.availableBytes ?: (totalDeviceBytes - totalVideoBytes).coerceAtLeast(0L)

        fun fmtSize(bytes: Long): String {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1000.0) String.format(Locale.US, "%.2f TB", gb / 1024.0)
            else if (gb >= 1.0) String.format(Locale.US, "%.2f GB", gb)
            else String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
        }
        fun fmtShortSize(bytes: Long): String {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) String.format(Locale.US, "%.1f GB", gb)
            else String.format(Locale.US, "%.0f MB", bytes / (1024.0 * 1024.0))
        }

        val barColors = listOf(
            Color.parseColor("#0EA5FF"), // Blue
            Color.parseColor("#06D6E8"), // Cyan
            Color.parseColor("#9333EA"), // Purple
            Color.parseColor("#F97316"), // Orange
            Color.parseColor("#EF4444")  // Red
        )
        val dotColors = listOf(
            Color.parseColor("#EF4444"),
            Color.parseColor("#3B82F6"),
            Color.parseColor("#F97316"),
            Color.parseColor("#9333EA")
        )
        val sortedFolders = allFolders.sortedByDescending { it.totalSizeBytes }

        // Header: drive icon + "Video Storage Pool" (+15%)
        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, (14 * d).toInt())
        }
        headRow.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_storage_chip)
            setColorFilter(palette.textSecondary)
            layoutParams = LinearLayout.LayoutParams((19 * d).toInt(), (19 * d).toInt()).apply {
                marginEnd = (9 * d).toInt()
            }
        })
        headRow.addView(TextView(this).apply {
            text = "Video Storage Pool"
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        card.addView(headRow)

        // Headline: "294.66 GB | 388.01 GB" (+15%)
        val sizeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.BOTTOM
            setPadding(0, 0, 0, (16 * d).toInt())
        }
        sizeRow.addView(TextView(this).apply {
            text = fmtSize(totalVideoBytes)
            textSize = 31f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        sizeRow.addView(TextView(this).apply {
            text = "  |  "
            textSize = 18.5f
            setTextColor(ColorUtils.setAlphaComponent(palette.textSecondary, 140))
            setPadding(0, 0, 0, (4 * d).toInt())
        })
        sizeRow.addView(TextView(this).apply {
            text = fmtSize(totalDeviceBytes)
            textSize = 17.2f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, (4 * d).toInt())
        })
        card.addView(sizeRow)

        // Full-width thick multi-segment rounded pill bar (+15% height: 35dp)
        val barContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (35 * d).toInt()
            )
            val trackBg = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(if (palette.isDark) Color.parseColor("#242730") else Color.parseColor("#E2E8F0"))
            }
            background = trackBg
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(v: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, v.width, v.height, 999f * d)
                }
            }
            clipToOutline = true
        }
        val denom = totalDeviceBytes.coerceAtLeast(1L).toFloat()
        val top5 = sortedFolders.take(5)
        var usedWeight = 0f
        top5.forEachIndexed { idx, f ->
            val w = (f.totalSizeBytes.coerceAtLeast(0L).toFloat() / denom).coerceAtLeast(0.03f)
            usedWeight += w
            barContainer.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, w)
                setBackgroundColor(barColors[idx % barColors.size])
            })
        }
        val freeWeight = (1f - usedWeight).coerceAtLeast(0.08f)
        barContainer.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, freeWeight)
            setBackgroundColor(Color.TRANSPARENT)
        })
        card.addView(barContainer)

        // Summary line (+15%)
        card.addView(TextView(this).apply {
            text = "${allVideos.size} videos across ${allFolders.size} folders • ${fmtSize(freeDeviceBytes)} free"
            textSize = 13.8f
            setTextColor(palette.textSecondary)
            setPadding(0, (14 * d).toInt(), 0, (14 * d).toInt())
        })

        // Bottom folder legend pills + inline-expanding "+N More ▾"
        val legendRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val pillBgColor = if (palette.isDark) Color.parseColor("#1D2027") else Color.parseColor("#F1F5F9")
        val pillStrokeColor = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 34) else Color.parseColor("#CBD5E1")
        sortedFolders.take(3).forEachIndexed { idx, f ->
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((9 * d).toInt(), (7 * d).toInt(), (9 * d).toInt(), (7 * d).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                ).apply { marginEnd = (6 * d).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 15f * d
                    setColor(pillBgColor)
                    setStroke(1, pillStrokeColor)
                }
            }
            pill.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), (8 * d).toInt()).apply {
                    marginEnd = (6 * d).toInt()
                }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 2.5f * d
                    setColor(dotColors[idx % dotColors.size])
                }
            })
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            col.addView(TextView(this).apply {
                text = f.name
                textSize = 10.8f
                setTextColor(palette.textSecondary)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            col.addView(TextView(this).apply {
                text = fmtShortSize(f.totalSizeBytes)
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                maxLines = 1
            })
            pill.addView(col)
            legendRow.addView(pill)
        }
        val extraFolders = (sortedFolders.size - 3).coerceAtLeast(0)
        val isExpanded = card.tag == "expanded"
        if (extraFolders > 0) {
            legendRow.addView(TextView(this).apply {
                text = if (isExpanded) "Less ▴" else "+$extraFolders More ▾"
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                setPadding((11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt(), (11 * d).toInt())
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 15f * d
                    setColor(pillBgColor)
                    setStroke(1, pillStrokeColor)
                }
                setOnClickListener {
                    card.tag = if (isExpanded) "" else "expanded"
                    updateAboutStorageCard()
                }
            })
        }
        card.addView(legendRow)

        if (isExpanded && sortedFolders.size > 3) {
            val inlineList = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, (12 * d).toInt(), 0, 0)
            }
            sortedFolders.drop(3).forEachIndexed { i, sf ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    setPadding((12 * d).toInt(), (9 * d).toInt(), (12 * d).toInt(), (9 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = (6 * d).toInt() }
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 13f * d
                        setColor(pillBgColor)
                        setStroke(1, pillStrokeColor)
                    }
                }
                row.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), (8 * d).toInt()).apply {
                        marginEnd = (10 * d).toInt()
                    }
                    background = android.graphics.drawable.GradientDrawable().apply {
                        cornerRadius = 2.5f * d
                        setColor(barColors[(i + 3) % barColors.size])
                    }
                })
                row.addView(TextView(this).apply {
                    text = "${sf.name}  •  ${sf.videos.size} videos"
                    textSize = 12f
                    setTextColor(palette.textPrimary)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
                row.addView(TextView(this).apply {
                    text = fmtShortSize(sf.totalSizeBytes)
                    textSize = 12f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(palette.textPrimary)
                })
                inlineList.addView(row)
            }
            card.addView(inlineList)
        }
    }

    private fun transferSelectedVideos(isMove: Boolean) {
        val selected = videoAdapter.getSelectedVideos()
        if (selected.isEmpty()) return
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val subtitle = TextView(this).apply {
            text = "${if (isMove) "Move" else "Copy"} ${selected.size} selected video(s) to:"
            textSize = 13f
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        container.addView(subtitle)

        val radioGroup = android.widget.RadioGroup(this).apply { orientation = android.widget.RadioGroup.VERTICAL }
        val tintList = android.content.res.ColorStateList.valueOf(palette.primary)
        val folderById = mutableMapOf<Int, VideoFolder>()
        allFolders.forEach { folder ->
            val rb = android.widget.RadioButton(this).apply {
                id = View.generateViewId()
                text = "${folder.name} (${folder.videos.size})"
                textSize = 14f
                setTextColor(palette.textPrimary)
                buttonTintList = tintList
                setPadding((6 * d).toInt(), (8 * d).toInt(), 0, (8 * d).toInt())
            }
            folderById[rb.id] = folder
            radioGroup.addView(rb)
        }
        if (folderById.isNotEmpty()) radioGroup.check(folderById.keys.first())
        container.addView(radioGroup)

        ThemeEngine.showStyledDialog(
            context = this,
            palette = palette,
            title = if (isMove) "Move ${selected.size} Videos" else "Copy ${selected.size} Videos",
            bodyView = container,
            positiveText = if (isMove) "Move" else "Copy",
            onPositive = {
                val folder = folderById[radioGroup.checkedRadioButtonId] ?: return@showStyledDialog
                videoAdapter.clearSelection()
                lifecycleScope.launch {
                    var okCount = 0
                    val pendingDeletes = mutableListOf<Uri>()
                    selected.forEach { video ->
                        val res = MediaScanner.copyOrMoveVideo(this@MainActivity, video, folder.path, folder.name, isMove)
                        if (res.success) {
                            okCount++
                            res.pendingDeleteUri?.let { pendingDeletes.add(it) }
                        }
                    }
                    if (isMove && pendingDeletes.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pending = MediaStore.createDeleteRequest(contentResolver, pendingDeletes)
                        deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                    }
                    Toast.makeText(
                        this@MainActivity,
                        "${if (isMove) "Moved" else "Copied"} $okCount/${selected.size} to ${folder.name}",
                        Toast.LENGTH_SHORT
                    ).show()
                    loadLibrary()
                }
            },
            negativeText = "Cancel"
        )
    }

    private fun deleteSelectedVideos() {
        val selected = videoAdapter.getSelectedVideos()
        if (selected.isEmpty()) return
        val contentUris = selected.mapNotNull {
            val u = Uri.parse(it.uriString)
            if (u.scheme == "content") u else null
        }
        val filePaths = selected.mapNotNull {
            val u = Uri.parse(it.uriString)
            if (u.scheme == "file" && it.path.isNotBlank()) it.path else null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && contentUris.isNotEmpty()) {
            val pending = MediaStore.createDeleteRequest(contentResolver, contentUris)
            deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
            filePaths.forEach { p -> runCatching { File(p).delete() } }
            videoAdapter.clearSelection()
        } else {
            val tv = TextView(this).apply {
                text = "Permanently delete ${selected.size} selected video(s)?"
                textSize = 13f
                setTextColor(palette.textPrimary)
            }
            ThemeEngine.showStyledDialog(
                context = this,
                palette = palette,
                title = "Delete Selected",
                bodyView = tv,
                positiveText = "Delete",
                onPositive = {
                    contentUris.forEach { u -> runCatching { contentResolver.delete(u, null, null) } }
                    filePaths.forEach { p -> runCatching { File(p).delete() } }
                    videoAdapter.clearSelection()
                    loadLibrary()
                },
                negativeText = "Cancel"
            )
        }
    }

    private fun showPropertiesDialog(video: VideoItem) {
        val details = """
            File: ${video.displayName}
            Folder: ${video.folderName}
            Resolution: ${video.width} × ${video.height} (${video.resolutionBadge})
            Duration: ${MediaScanner.formatDuration(video.durationMs)}
            Size: ${MediaScanner.formatSize(video.sizeBytes)}
            Type: ${video.mimeType}
            Path: ${video.path.ifBlank { video.uriString }}
        """.trimIndent()
        val tv = TextView(this).apply {
            text = details
            textSize = 13f
            setTextColor(palette.textPrimary)
        }
        ThemeEngine.showStyledDialog(this, palette, "Video Properties", tv, positiveText = "OK")
    }

    private fun deleteVideo(video: VideoItem) {
        val uri = Uri.parse(video.uriString)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.scheme == "content") {
            val pending = MediaStore.createDeleteRequest(contentResolver, listOf(uri))
            deleteRequestLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } else {
            val tv = TextView(this).apply {
                text = "Permanently delete ${video.displayName}?"
                textSize = 13f
                setTextColor(palette.textPrimary)
            }
            ThemeEngine.showStyledDialog(
                context = this,
                palette = palette,
                title = "Delete Video",
                bodyView = tv,
                positiveText = "Delete",
                onPositive = {
                    try {
                        if (uri.scheme == "content") contentResolver.delete(uri, null, null)
                        else if (!File(video.path).delete()) Toast.makeText(this, "Delete failed", Toast.LENGTH_SHORT).show()
                        loadLibrary()
                    } catch (e: Exception) {
                        Toast.makeText(this, e.localizedMessage ?: "Delete failed", Toast.LENGTH_SHORT).show()
                    }
                },
                negativeText = "Cancel"
            )
        }
    }

    private fun launchPlayer(list: List<VideoItem>, index: Int, forceStartOver: Boolean = false) {
        PlayerHolder.playlist = list
        PlayerHolder.currentIndex = index
        val target = list[index]
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URI, target.uriString)
            putExtra(PlayerActivity.EXTRA_TITLE, target.title)
            putExtra(PlayerActivity.EXTRA_PATH, target.path)
            putExtra(PlayerActivity.EXTRA_START_OVER, forceStartOver)
        })
    }

    private fun launchPlayerUri(uri: Uri, title: String) {
        PlayerHolder.playlist = emptyList()
        PlayerHolder.currentIndex = 0
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URI, uri.toString())
            putExtra(PlayerActivity.EXTRA_TITLE, title)
        })
    }
    private data class CompactSliderSpec(
        val label: String,
        val min: Int,
        val max: Int,
        val current: Int,
        val defaultVal: Int,
        val suffix: String,
        val visibleForTargets: Set<Int>? = null,
        val onChange: (Int) -> Unit
    )

    private data class CompactToggleSpec(
        val label: String,
        val initial: Boolean,
        val defaultVal: Boolean = false,
        val visibleForTargets: Set<Int>? = null,
        val onToggle: (Boolean) -> Unit
    )

    private val previews by lazy {
        SettingPreviews(
            this, prefs,
            palette = { palette },
            pageBackground = { PageBackground.create(palette, prefs) ?: b.rootContainer.background?.constantState?.newDrawable(resources) },
            folders = { allFolders },
            videos = { allVideos },
            styleLogo = ::styleLogo
        )
    }

    private var customizeDialog: androidx.appcompat.app.AlertDialog? = null

    private fun showCompactGridCustomizeDialog(
        title: String,
        sliders: List<CompactSliderSpec>,
        toggles: List<CompactToggleSpec> = emptyList(),
        pillTargetOptions: List<String>? = null,
        pillTargetTitle: String = "Target Pill:",
        initialPillTarget: Int = 0,
        onPillTargetChange: ((Int) -> Unit)? = null,
        onLiveRefresh: () -> Unit = { renderCurrentView() },
        onResetAll: () -> Unit
    ) {
        val d = resources.displayMetrics.density
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((2 * d).toInt(), 0, (2 * d).toInt(), 0)
        }
        val resetters = mutableListOf<() -> Unit>()

        val dragHandle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams((42 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, 80))
            }
        }
        body.addView(dragHandle)

        lateinit var customDialog: androidx.appcompat.app.AlertDialog
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (14 * d).toInt() }
        }
        val tvTitle = TextView(this).apply {
            text = title
            textSize = 18.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseX = TextView(this).apply {
            text = "✕"
            textSize = 14f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(palette.textSecondary)
            layoutParams = LinearLayout.LayoutParams((32 * d).toInt(), (32 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(if (palette.isDark) Color.WHITE else Color.BLACK, 28))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 42))
            }
            setOnClickListener { customDialog.dismiss() }
        }
        headerRow.addView(tvTitle)
        headerRow.addView(btnCloseX)
        body.addView(headerRow)

        val isFolderDlg = title.contains("Folder", ignoreCase = true)
        val isAboutDlg = title.contains("About", ignoreCase = true)

        val previewStage = android.widget.FrameLayout(this).apply {
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (92 * d).toInt()
            ).apply { bottomMargin = (12 * d).toInt() }
        }
        val previewBackdrop = View(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
            val baseStart = if (palette.isDark) ColorUtils.blendARGB(Color.parseColor("#181B24"), palette.primary, 0.22f) else ColorUtils.blendARGB(Color.parseColor("#E2E8F0"), palette.primary, 0.14f)
            val baseMid = if (palette.isDark) Color.parseColor("#12151C") else Color.parseColor("#F1F5F9")
            val baseEnd = if (palette.isDark) ColorUtils.blendARGB(Color.parseColor("#141926"), Color.parseColor("#3B82F6"), 0.20f) else ColorUtils.blendARGB(Color.parseColor("#DBEAFE"), palette.primary, 0.10f)
            val baseGrad = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(baseStart, baseMid, baseEnd)
            )
            val accentGlow = android.graphics.drawable.GradientDrawable().apply {
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                gradientRadius = 115f * d
                setGradientCenter(0.18f, 0.52f)
                colors = intArrayOf(
                    ColorUtils.setAlphaComponent(palette.primary, if (palette.isDark) 135 else 85),
                    Color.TRANSPARENT
                )
            }
            val coolGlow = android.graphics.drawable.GradientDrawable().apply {
                gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
                gradientRadius = 120f * d
                setGradientCenter(0.84f, 0.48f)
                colors = intArrayOf(
                    ColorUtils.setAlphaComponent(Color.parseColor("#38BDF8"), if (palette.isDark) 95 else 65),
                    Color.TRANSPARENT
                )
            }
            background = android.graphics.drawable.LayerDrawable(arrayOf(baseGrad, accentGlow, coolGlow))
        }
        val previewScrim = View(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(ColorUtils.setAlphaComponent(if (palette.isDark) Color.BLACK else Color.WHITE, if (palette.isDark) 40 else 20))
        }
        val previewContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            layoutParams = android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val previewTopRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (6 * d).toInt() }
        }
        val previewDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams((7 * d).toInt(), (7 * d).toInt()).apply {
                marginEnd = (6 * d).toInt()
            }
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.WHITE)
            }
        }
        val previewLabel = TextView(this).apply {
            text = "LIVE PREVIEW"
            textSize = 9.5f
            letterSpacing = 0.09f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, 235))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val previewMeta = TextView(this).apply {
            textSize = 9.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(ColorUtils.setAlphaComponent(Color.BLACK, 105))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 64))
            }
        }
        previewTopRow.addView(previewDot)
        previewTopRow.addView(previewLabel)
        previewTopRow.addView(previewMeta)

        val previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val previewAvatar = View(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (36 * d).toInt()).apply {
                marginEnd = (10 * d).toInt()
            }
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(palette.primary, 220))
                setStroke((1.5f * d).toInt().coerceAtLeast(1), Color.WHITE)
            }
        }
        val previewCarouselRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (6 * d).toInt()
            }
        }
        val previewChip = TextView(this).apply {
            text = if (isFolderDlg) "12 Videos · 4.2 GB" else if (isAboutDlg) "ULTRA Player" else "1080p · HEVC"
            textSize = 10f
            maxLines = 1
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((10 * d).toInt(), (5 * d).toInt(), (10 * d).toInt(), (5 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * d).toInt() }
        }
        val previewSizeChip = TextView(this).apply {
            text = "420 MB"
            textSize = 9.5f
            maxLines = 1
            visibility = View.GONE
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (6 * d).toInt() }
        }
        val previewSpacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val previewPill = TextView(this).apply {
            text = if (isFolderDlg) "▶ Play Button" else if (isAboutDlg) "Check Update" else "▶ Resume"
            textSize = 10.5f
            maxLines = 1
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((14 * d).toInt(), (6 * d).toInt(), (14 * d).toInt(), (6 * d).toInt())
        }
        previewCard.addView(previewAvatar)
        previewCard.addView(previewCarouselRow)
        previewCard.addView(previewChip)
        previewCard.addView(previewSizeChip)
        previewCard.addView(previewSpacer)
        previewCard.addView(previewPill)

        previewContent.addView(previewTopRow)
        previewContent.addView(previewCard)
        previewStage.addView(previewBackdrop)
        previewStage.addView(previewScrim)
        previewStage.addView(previewContent)

        var activeTabIdx = initialPillTarget.coerceIn(0, (pillTargetOptions?.lastIndex ?: 0))

        val screen = resources.displayMetrics
        val cardPreview = when {
            isAboutDlg -> null
            else -> previews.cards(isFolderDlg, (screen.heightPixels * 0.36f).toInt())
        }
        val navPreview = if (pillTargetOptions?.contains("Nav Bar") == true) previews.home() else null

        fun updatePreview() {
            if (cardPreview != null) {
                val showNav = navPreview != null && pillTargetOptions?.getOrNull(activeTabIdx) == "Nav Bar"
                navPreview?.visibility = if (showNav) View.VISIBLE else View.GONE
                cardPreview.visibility = if (showNav) View.GONE else View.VISIBLE
                if (showNav) navPreview?.refresh() else cardPreview.refresh()
                return
            }
            val activeLabel = pillTargetOptions?.getOrNull(activeTabIdx) ?: ""
            val borderA = when {
                isFolderDlg -> prefs.folderCardBorderAlpha
                isAboutDlg -> 112
                else -> prefs.videoCardBorderAlpha
            }
            val blurPct = when {
                isFolderDlg -> prefs.folderFrostBlurPct
                isAboutDlg -> 45
                else -> prefs.videoFrostBlurPct
            }
            val frostPad = ((when {
                isFolderDlg -> prefs.folderFrostHeightDp
                isAboutDlg -> 10
                else -> prefs.videoFrostHeightDp
            }).coerceIn(2, 24) * d * 0.68f).toInt().coerceAtLeast((5 * d).toInt())
            val footerRad = when {
                isFolderDlg -> prefs.folderFooterRadiusDp * d
                isAboutDlg -> prefs.aboutCardRadiusDp * d
                else -> prefs.videoFooterRadiusDp * d
            }
            val stageRad = when {
                isFolderDlg -> prefs.folderBottomThumbRadiusDp.coerceAtLeast(8) * d
                isAboutDlg -> prefs.aboutCardRadiusDp.coerceAtLeast(8) * d
                else -> 16f * d
            }
            val pillScale = when {
                isFolderDlg -> prefs.folderPillSizePct / 100f
                isAboutDlg -> 1f
                else -> prefs.videoPillSizePct / 100f
            }
            val pillRad = when {
                isFolderDlg -> prefs.folderPillRadiusDp * d
                isAboutDlg -> 999f * d
                else -> prefs.videoPillRadiusDp * d
            }
            val chipScale = if (isFolderDlg) prefs.folderChipSizePct / 100f else pillScale
            val resumeScale = when {
                isFolderDlg -> prefs.folderResumePillSizePct / 100f
                isAboutDlg -> 1f
                else -> prefs.videoResumePillSizePct / 100f
            }
            val resumeRad = when {
                isFolderDlg -> prefs.folderResumePillRadiusDp * d
                isAboutDlg -> 999f * d
                else -> prefs.videoResumePillRadiusDp * d
            }
            val frostFillA = (36 + (blurPct * 1.55f)).toInt().coerceIn(32, 205)

            // Apply real GPU blur to backdrop on Android 12+ (API 31+)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val blurPx = (blurPct / 100f) * 26f * d
                previewBackdrop.setRenderEffect(
                    if (blurPx > 0.5f) {
                        android.graphics.RenderEffect.createBlurEffect(
                            blurPx,
                            blurPx,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    } else null
                )
            }
            previewScrim.setBackgroundColor(
                ColorUtils.setAlphaComponent(
                    if (palette.isDark) Color.BLACK else Color.WHITE,
                    (20 + (blurPct * 0.72f)).toInt().coerceIn(18, 125)
                )
            )

            // Stage outer radius & border + subtle dynamic height response
            previewStage.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = stageRad
                setColor(if (palette.isDark) Color.parseColor("#111318") else Color.parseColor("#E2E8F0"))
                setStroke(
                    (if (borderA > 0) 1.5f * d else 0f).toInt(),
                    ColorUtils.setAlphaComponent(Color.WHITE, borderA.coerceIn(0, 220))
                )
            }
            val stageH = when {
                isFolderDlg -> (84 + ((prefs.folderCardHeightDp - 50) * 0.16f)).toInt().coerceIn(82, 108)
                isAboutDlg -> (88 + ((prefs.aboutAvatarSizeDp - 68) * 0.28f)).toInt().coerceIn(86, 112)
                else -> (82 + ((prefs.videoCardHeightPct - 60) * 0.25f)).toInt().coerceIn(80, 106)
            }
            val stageLp = previewStage.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (stageH * d).toInt())
            stageLp.height = (stageH * d).toInt()
            previewStage.layoutParams = stageLp

            // Frosted footer bar inside stage
            previewCard.setPadding((10 * d).toInt(), frostPad, (10 * d).toInt(), frostPad)
            previewCard.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(Color.WHITE, (frostFillA * 0.42f).toInt().coerceIn(18, 110)),
                    ColorUtils.setAlphaComponent(if (palette.isDark) Color.parseColor("#12151C") else Color.WHITE, frostFillA)
                )
            ).apply {
                cornerRadius = footerRad
                setStroke(
                    (if (borderA > 0) 1f * d else 0f).toInt().coerceAtLeast(if (borderA > 0) 1 else 0),
                    ColorUtils.setAlphaComponent(Color.WHITE, (borderA * 0.85f).toInt().coerceIn(0, 220))
                )
            }

            // Reset visibility before switching per target tab
            previewAvatar.visibility = View.GONE
            previewCarouselRow.visibility = View.GONE
            previewSizeChip.visibility = View.GONE
            previewChip.visibility = View.VISIBLE
            previewPill.visibility = View.VISIBLE
            previewSpacer.visibility = View.VISIBLE

            val pillLp = previewPill.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            pillLp.width = if (isAboutDlg && prefs.aboutBtnWidthDp > 0) {
                (prefs.aboutBtnWidthDp * d * 0.65f).toInt().coerceIn((70 * d).toInt(), (190 * d).toInt())
            } else {
                LinearLayout.LayoutParams.WRAP_CONTENT
            }
            pillLp.height = when {
                isFolderDlg -> (prefs.folderResumePillHeightDp * d).toInt().coerceIn((20 * d).toInt(), (48 * d).toInt())
                isAboutDlg -> (prefs.aboutBtnHeightDp * d * 0.82f).toInt().coerceIn((24 * d).toInt(), (46 * d).toInt())
                else -> LinearLayout.LayoutParams.WRAP_CONTENT
            }
            previewPill.layoutParams = pillLp
            previewPill.textSize = if (isAboutDlg) prefs.aboutBtnFontSp * 0.82f else 10.5f

            when {
                isAboutDlg -> {
                    val avSz = (prefs.aboutAvatarSizeDp * d * 0.44f).toInt().coerceIn((26 * d).toInt(), (54 * d).toInt())
                    previewAvatar.visibility = View.VISIBLE
                    previewAvatar.layoutParams = (previewAvatar.layoutParams as LinearLayout.LayoutParams).apply {
                        width = avSz
                        height = avSz
                    }
                    previewChip.text = "ULTRA Player"
                    previewPill.text = "Check Update"
                    previewMeta.text = "R ${prefs.aboutCardRadiusDp}dp · ${prefs.aboutAvatarSizeDp}dp"
                }
                activeLabel.contains("Carousel", ignoreCase = true) -> {
                    previewChip.visibility = View.GONE
                    previewPill.visibility = View.GONE
                    previewSpacer.visibility = View.GONE
                    previewCarouselRow.visibility = View.VISIBLE
                    previewCarouselRow.removeAllViews()
                    val count = prefs.folderCarouselCardCount.coerceIn(3, 5)
                    val cBorder = prefs.folderCarouselBorderAlpha.coerceIn(0, 220)
                    for (i in 0 until count) {
                        val mini = View(this).apply {
                            layoutParams = LinearLayout.LayoutParams(0, (34 * d).toInt(), 1f).apply {
                                if (i < count - 1) marginEnd = (5 * d).toInt()
                            }
                            background = android.graphics.drawable.GradientDrawable().apply {
                                cornerRadius = (8 * d)
                                setColor(ColorUtils.setAlphaComponent(if (i == count / 2) palette.primary else Color.WHITE, if (i == count / 2) 195 else 46))
                                setStroke(
                                    (if (cBorder > 0) 1.2f * d else 0f).toInt(),
                                    ColorUtils.setAlphaComponent(Color.WHITE, cBorder)
                                )
                            }
                        }
                        previewCarouselRow.addView(mini)
                    }
                    previewMeta.text = "$count Cards · B $cBorder"
                }
                activeLabel.contains("Play", ignoreCase = true) || activeLabel.contains("Resume", ignoreCase = true) -> {
                    previewChip.visibility = View.GONE
                    previewPill.text = if (isFolderDlg) "▶ Play Button" else "▶ Resume · 12:34"
                    previewMeta.text = "Scale ${(resumeScale * 100).toInt()}% · R ${(resumeRad / d).toInt()}dp"
                }
                activeLabel.contains("Meta", ignoreCase = true) || activeLabel.contains("Folder Pill", ignoreCase = true) -> {
                    previewPill.visibility = View.GONE
                    previewChip.text = if (isFolderDlg) "12 Videos · 4.2 GB" else "1080p · HEVC"
                    if (!isFolderDlg && prefs.videoSizePillEnabled) {
                        previewSizeChip.visibility = View.VISIBLE
                    }
                    previewMeta.text = "Size ${(chipScale * 100).toInt()}% · R ${(pillRad / d).toInt()}dp"
                }
                else -> {
                    previewChip.text = if (isFolderDlg) "12 Videos · 4.2 GB" else "1080p · HEVC"
                    if (!isFolderDlg && prefs.videoSizePillEnabled) {
                        previewSizeChip.visibility = View.VISIBLE
                    }
                    previewPill.text = if (isFolderDlg) "▶ Play" else "▶ Resume"
                    previewMeta.text = "Blur $blurPct% · B $borderA"
                }
            }

            previewChip.scaleX = chipScale.coerceIn(0.70f, 1.30f)
            previewChip.scaleY = chipScale.coerceIn(0.70f, 1.30f)
            previewChip.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = pillRad
                setColor(ColorUtils.setAlphaComponent(Color.BLACK, 92))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, (borderA * 0.72f).toInt().coerceIn(28, 220)))
            }
            previewSizeChip.scaleX = pillScale.coerceIn(0.70f, 1.30f)
            previewSizeChip.scaleY = pillScale.coerceIn(0.70f, 1.30f)
            previewSizeChip.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = pillRad
                setColor(ColorUtils.setAlphaComponent(palette.primary, 155))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 120))
            }
            previewPill.scaleX = resumeScale.coerceIn(0.70f, 1.30f)
            previewPill.scaleY = resumeScale.coerceIn(0.70f, 1.30f)
            previewPill.background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.14f),
                    palette.primary
                )
            ).apply {
                cornerRadius = resumeRad
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 96))
            }
            previewStage.requestLayout()
            previewStage.invalidate()
            previewBackdrop.invalidate()
            previewCard.invalidate()
            previewChip.invalidate()
            previewSizeChip.invalidate()
            previewPill.invalidate()
        }
        updatePreview()

        // Rebinding the whole page on every slider step stutters, so it follows at a calmer pace.
        var pageRefreshQueued = false
        val wrappedRefresh: () -> Unit = {
            updatePreview()
            if (!pageRefreshQueued) {
                pageRefreshQueued = true
                b.root.postDelayed({
                    pageRefreshQueued = false
                    if (!isDestroyed) onLiveRefresh()
                }, 140L)
            }
        }

        var tabBarRefresh: ((Int) -> Unit)? = null
        val sliderContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        if (!pillTargetOptions.isNullOrEmpty() && onPillTargetChange != null) {
            body.addView(TextView(this).apply {
                text = pillTargetTitle
                textSize = 11.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (4 * d).toInt() }
            })
            val hScroll = android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * d).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 999f * d
                    setColor(if (palette.isDark) ColorUtils.setAlphaComponent(Color.parseColor("#1D2028"), 210) else Color.parseColor("#EEF2F6"))
                    setStroke(1, if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 46) else Color.parseColor("#CBD5E1"))
                }
            }
            val tabRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                val pad = (3 * d).toInt()
                setPadding(pad, pad, pad, pad)
            }
            val tabViews = mutableListOf<TextView>()
            fun styleTabs(selectedIdx: Int) {
                tabViews.forEachIndexed { idx, tv ->
                    val sel = idx == selectedIdx
                    tv.setTextColor(if (sel) Color.WHITE else palette.textSecondary)
                    tv.background = if (sel) {
                        android.graphics.drawable.GradientDrawable().apply {
                            cornerRadius = 999f * d
                            setColor(palette.primary)
                        }
                    } else null
                }
            }
            pillTargetOptions.forEachIndexed { idx, label ->
                val tv = TextView(this).apply {
                    text = label
                    textSize = 12.5f
                    minHeight = (40 * d).toInt()
                    maxLines = 1
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    gravity = android.view.Gravity.CENTER
                    setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
                    setOnClickListener {
                        activeTabIdx = idx
                        onPillTargetChange(idx)
                        styleTabs(idx)
                        tabBarRefresh?.invoke(idx)
                        wrappedRefresh()
                    }
                }
                tabViews.add(tv)
                tabRow.addView(tv)
            }
            styleTabs(activeTabIdx)
            hScroll.addView(tabRow)
            body.addView(hScroll)
            resetters.add {
                activeTabIdx = 0
                styleTabs(0)
            }
        }
        if (cardPreview == null) {
            body.addView(previewStage)
        } else if (screen.heightPixels >= 480 * d) {
            listOfNotNull(cardPreview, navPreview).forEach {
                body.addView(it, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * d).toInt() })
            }
        }

        fun makeCell(spec: CompactSliderSpec): LinearLayout {
            val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(0, (4 * d).toInt(), 0, 0)
            }
            val tvLabel = TextView(this).apply {
                text = spec.label
                textSize = 11f
                maxLines = 1
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textPrimary)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvVal = TextView(this).apply {
                text = "${spec.current}${spec.suffix}"
                textSize = 10.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.primary)
            }
            val btnResetOne = TextView(this).apply {
                text = "↺"
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(palette.textSecondary)
                setPadding((5 * d).toInt(), 0, (2 * d).toInt(), 0)
            }
            header.addView(tvLabel)
            header.addView(tvVal)
            header.addView(btnResetOne)
            cell.addView(header)

            val trackFrame = android.widget.FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (30 * d).toInt()
                )
            }
            val sb = android.widget.SeekBar(this).apply {
                this.max = (spec.max - spec.min).coerceAtLeast(1)
                progress = (spec.current - spec.min).coerceIn(0, this.max)
                splitTrack = false
                thumb = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setSize((18 * d).toInt(), (18 * d).toInt())
                    setColor(Color.WHITE)
                    setStroke((3 * d).toInt(), palette.primary)
                }
                progressDrawable = ThemeEngine.createProgressDrawable(
                    d, 8, palette.primary, ColorUtils.setAlphaComponent(Color.WHITE, 64)
                )
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, fromUser: Boolean) {
                        val v = spec.min + p
                        tvVal.text = "$v${spec.suffix}"
                        if (fromUser) {
                            spec.onChange(v)
                            wrappedRefresh()
                        }
                    }
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                })
            }
            val defFrac = ((spec.defaultVal - spec.min).toFloat() / (spec.max - spec.min).coerceAtLeast(1)).coerceIn(0f, 1f)
            val tick = View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 99f * d
                    setColor(ColorUtils.setAlphaComponent(Color.WHITE, 190))
                }
                layoutParams = android.widget.FrameLayout.LayoutParams(
                    (2.5f * d).toInt().coerceAtLeast(2),
                    (12 * d).toInt(),
                    android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                )
            }
            trackFrame.addView(sb)
            trackFrame.addView(tick)
            trackFrame.post {
                val usable = (sb.width - sb.paddingLeft - sb.paddingRight).coerceAtLeast(1)
                tick.translationX = sb.paddingLeft + (usable * defFrac) - tick.width * 0.5f
            }

            val doResetOne = {
                sb.progress = (spec.defaultVal - spec.min).coerceIn(0, sb.max)
                tvVal.text = "${spec.defaultVal}${spec.suffix}"
                spec.onChange(spec.defaultVal)
                wrappedRefresh()
            }
            btnResetOne.setOnClickListener { doResetOne() }
            resetters.add {
                sb.progress = (spec.defaultVal - spec.min).coerceIn(0, sb.max)
                tvVal.text = "${spec.defaultVal}${spec.suffix}"
            }
            cell.addView(trackFrame)
            return cell
        }

        fun rebuildSliderRows(targetIdx: Int) {
            sliderContainer.removeAllViews()
            resetters.clear()
            val visibleSpecs = sliders.filter { spec ->
                spec.visibleForTargets == null || spec.visibleForTargets.contains(targetIdx)
            }
            visibleSpecs.chunked(2).forEach { pair ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                }
                val left = makeCell(pair[0])
                left.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (pair.size > 1) (8 * d).toInt() else 0
                }
                row.addView(left)
                if (pair.size > 1) {
                    val right = makeCell(pair[1])
                    right.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = (8 * d).toInt()
                    }
                    row.addView(right)
                }
                sliderContainer.addView(row)
            }
            val visibleToggles = toggles.filter { t ->
                t.visibleForTargets == null || t.visibleForTargets.contains(targetIdx)
            }
            visibleToggles.forEach { spec ->
                var state = spec.initial
                val row = ToggleRow(this, spec.label, palette, read = { state }) { on ->
                    state = on
                    spec.onToggle(on)
                    wrappedRefresh()
                }
                resetters.add {
                    state = spec.defaultVal
                    row.refresh()
                }
                sliderContainer.addView(row, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (4 * d).toInt() })
            }
        }
        tabBarRefresh = { rebuildSliderRows(it) }
        rebuildSliderRows(activeTabIdx)
        // Only the controls scroll; the preview and the Done row stay in view.
        body.addView(android.widget.ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(sliderContainer)
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ))

        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val btnResetAll = TextView(this).apply {
            text = "↺  Reset All Defaults"
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textSecondary)
            setPadding((6 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                onResetAll()
                resetters.forEach { it() }
                wrappedRefresh()
            }
        }
        val btnDone = TextView(this).apply {
            text = "Done"
            textSize = 13.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((24 * d).toInt(), (10 * d).toInt(), (24 * d).toInt(), (10 * d).toInt())
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.blendARGB(palette.primary, Color.WHITE, 0.14f),
                    palette.primary
                )
            ).apply {
                cornerRadius = 999f * d
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, 80))
            }
            setOnClickListener {
                wrappedRefresh()
                customDialog.dismiss()
            }
        }
        footerRow.addView(btnResetAll)
        footerRow.addView(btnDone)
        body.addView(footerRow)

        val outerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (12 * d).toInt(), (18 * d).toInt(), (16 * d).toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 24f * d
                setColor(ColorUtils.setAlphaComponent(if (palette.isDark) Color.parseColor("#13161C") else Color.parseColor("#F8FAFC"), 244))
                setStroke(1, ColorUtils.setAlphaComponent(Color.WHITE, if (palette.isDark) 52 else 180))
            }
            addView(body)
        }
        customDialog = androidx.appcompat.app.AlertDialog.Builder(this)
            .setView(outerCard)
            .create()
        customDialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        customDialog.window?.setDimAmount(0.22f)
        customDialog.window?.let { ThemeEngine.blurBehind(it, prefs) }
        ThemeEngine.glassPanel(this, palette, prefs)?.let { outerCard.background = it }
        customDialog.show()
        customDialog.window?.setLayout((screen.widthPixels * 0.95f).toInt(), android.view.WindowManager.LayoutParams.WRAP_CONTENT)
        customizeDialog = customDialog
    }

    private fun showAboutCustomizeDialog() {
        showCompactGridCustomizeDialog(
            title = "Customize About Tab",
            toggles = listOf(
                CompactToggleSpec(
                    label = "Liquid Glass",
                    initial = prefs.liquidGlassTabsEnabled,
                    defaultVal = true
                ) { prefs.liquidGlassTabsEnabled = it; prefs.aggressiveGlassBlur = it }
            ),
            sliders = listOf(
                CompactSliderSpec("Avatar Size", 68, 120, prefs.aboutAvatarSizeDp, 92, " dp") {
                    prefs.aboutAvatarSizeDp = it
                },
                CompactSliderSpec("Button Height", 32, 56, prefs.aboutBtnHeightDp, 42, " dp") {
                    prefs.aboutBtnHeightDp = it
                },
                CompactSliderSpec("Button Width", 0, 260, prefs.aboutBtnWidthDp, 0, " dp") {
                    prefs.aboutBtnWidthDp = it
                },
                CompactSliderSpec("Button Font", 10, 20, prefs.aboutBtnFontSp, 14, " sp") {
                    prefs.aboutBtnFontSp = it
                },
                CompactSliderSpec("Card Radius", 8, 32, prefs.aboutCardRadiusDp, 22, " dp") {
                    prefs.aboutCardRadiusDp = it
                },
                CompactSliderSpec("Glass Intensity", 0, 300, prefs.playerLiquidGlassIntensityPct, 75, "%") {
                    prefs.playerLiquidGlassIntensityPct = it
                },
                CompactSliderSpec("Glass Border", 0, 100, prefs.playerLiquidGlassBorderPct, 60, "%") {
                    prefs.playerLiquidGlassBorderPct = it
                }
            ),
            onLiveRefresh = {
                applyTheme()
            },
            onResetAll = {
                prefs.aboutAvatarSizeDp = 92
                prefs.aboutBtnHeightDp = 42
                prefs.aboutBtnWidthDp = 0
                prefs.aboutBtnFontSp = 14
                prefs.aboutCardRadiusDp = 22
            }
        )
    }

    /** Reopens a customize popup, because each card style has its own set of controls. */
    private fun reopenCustomizeDialog(show: () -> Unit) {
        customizeDialog?.dismiss()
        b.root.post { if (!isDestroyed) show() }
    }

    private fun showClearFolderCustomizeDialog() {
        showCompactGridCustomizeDialog(
            title = "Customize Folder Cards",
            pillTargetTitle = "Card style",
            pillTargetOptions = CLEAR_FOLDER_STYLES,
            initialPillTarget = prefs.clearFolderStyle,
            onPillTargetChange = {
                prefs.clearFolderStyle = it
                if (it == 2) reopenCustomizeDialog(::showFolderCustomizeDialog)
            },
            onLiveRefresh = {
                folderAdapter.notifyDataSetChanged()
                applyTheme()
            },
            sliders = listOf(
                CompactSliderSpec("Card Height", 50, 200, prefs.folderCardHeightDp, 126, "") {
                    prefs.folderCardHeightDp = it
                },
                CompactSliderSpec("Card Border", 0, 220, prefs.folderCardBorderAlpha, 136, "") {
                    prefs.folderCardBorderAlpha = it
                },
                CompactSliderSpec("Text Size", 70, 130, prefs.folderPillSizePct, 100, "%") {
                    prefs.folderPillSizePct = it
                },
                CompactSliderSpec("Glass Intensity", 0, 300, prefs.playerLiquidGlassIntensityPct, 75, "%", setOf(0, 3)) {
                    prefs.playerLiquidGlassIntensityPct = it
                },
                CompactSliderSpec("Glass Border", 0, 100, prefs.playerLiquidGlassBorderPct, 60, "%", setOf(0, 3)) {
                    prefs.playerLiquidGlassBorderPct = it
                }
            ),
            onResetAll = {
                prefs.folderCardHeightDp = 126
                prefs.folderCardBorderAlpha = 136
                prefs.folderPillSizePct = 100
                prefs.playerLiquidGlassIntensityPct = 75
                prefs.playerLiquidGlassBorderPct = 60
            }
        )
    }

    private fun showClearVideoCustomizeDialog() {
        showCompactGridCustomizeDialog(
            title = "Customize Video Cards",
            pillTargetTitle = "Card style",
            pillTargetOptions = CLEAR_VIDEO_STYLES,
            onPillTargetChange = {
                if (it == 1) {
                    prefs.clearVideoList = false
                    reopenCustomizeDialog(::showVideoCustomizeDialog)
                }
            },
            onLiveRefresh = {
                videoAdapter.notifyDataSetChanged()
                applyTheme()
            },
            sliders = listOf(
                CompactSliderSpec("Card Height", 60, 140, prefs.videoCardHeightPct, 100, "%") {
                    prefs.videoCardHeightPct = it
                },
                CompactSliderSpec("Text Size", 70, 130, prefs.videoPillSizePct, 100, "%") {
                    prefs.videoPillSizePct = it
                },
                CompactSliderSpec("Card Border", 0, 220, prefs.videoCardBorderAlpha, 112, "") {
                    prefs.videoCardBorderAlpha = it
                }
            ),
            onResetAll = {
                prefs.videoCardHeightPct = 100
                prefs.videoPillSizePct = 100
                prefs.videoCardBorderAlpha = 112
            }
        )
    }

    private fun showFolderCustomizeDialog() {
        if (prefs.clearFolderCardsActive) {
            showClearFolderCustomizeDialog()
            return
        }
        showCompactGridCustomizeDialog(
            title = "Customize Folder Cards",
            pillTargetOptions = listOf("Folder Card", "Carousel", "Folder Pill", "Meta Pills", "Play Button", "Frosted Footer", "Nav Bar"),
            initialPillTarget = prefs.folderPillTarget.coerceIn(0, 6),
            onPillTargetChange = { prefs.folderPillTarget = it },
            onLiveRefresh = {
                folderAdapter.notifyDataSetChanged()
                applyTheme()
            },
            toggles = listOf(
                CompactToggleSpec(
                    label = "Liquid Glass",
                    initial = prefs.liquidGlassTabsEnabled,
                    defaultVal = true
                ) { prefs.liquidGlassTabsEnabled = it; prefs.aggressiveGlassBlur = it }
            ) + if (prefs.clearLensEnabled && prefs.homeGridColumns == 1) listOf(
                CompactToggleSpec("New Folder Cards", initial = false) {
                    prefs.clearFolderStyle = 0
                    reopenCustomizeDialog(::showFolderCustomizeDialog)
                }
            ) else emptyList(),
            sliders = listOf(
                CompactSliderSpec("Folder Card H", 50, 200, prefs.folderCardHeightDp, 126, " dp", setOf(0, 1)) {
                    prefs.folderCardHeightDp = it
                },
                CompactSliderSpec("Video Card H", 28, 96, prefs.folderVideoCardHeightDp, 42, " dp", setOf(0, 1, 5)) {
                    prefs.folderVideoCardHeightDp = it
                },
                CompactSliderSpec("Card Border", 0, 220, prefs.folderCardBorderAlpha, 136, "", setOf(0, 1, 2, 3, 5)) {
                    prefs.folderCardBorderAlpha = it
                },
                CompactSliderSpec("Carousel Cards", 3, 5, prefs.folderCarouselCardCount, 5, "", setOf(1)) {
                    prefs.folderCarouselCardCount = it
                },
                CompactSliderSpec("Carousel Border", 0, 220, prefs.folderCarouselBorderAlpha, 136, "", setOf(1)) {
                    prefs.folderCarouselBorderAlpha = it
                },
                CompactSliderSpec("Pill Size", 70, 130, prefs.folderPillSizePct, 100, "%", setOf(2, 3, 4)) {
                    prefs.folderPillSizePct = it
                },
                CompactSliderSpec("Pill Radius", 0, 32, prefs.folderPillRadiusDp, 24, " dp", setOf(2, 3)) {
                    prefs.folderPillRadiusDp = it
                },
                CompactSliderSpec("Chip Size", 70, 130, prefs.folderChipSizePct, 100, "%", setOf(3)) {
                    prefs.folderChipSizePct = it
                },
                CompactSliderSpec("Frost Blur", 0, 100, prefs.folderFrostBlurPct, 65, "%", setOf(5)) {
                    prefs.folderFrostBlurPct = it
                },
                CompactSliderSpec("Frost Height", 2, 32, prefs.folderFrostHeightDp, 8, " dp", setOf(5)) {
                    prefs.folderFrostHeightDp = it
                },
                CompactSliderSpec("Footer Radius", 0, 32, prefs.folderFooterRadiusDp, 15, " dp", setOf(5)) {
                    prefs.folderFooterRadiusDp = it
                },
                CompactSliderSpec("Bottom Rad", 0, 24, prefs.folderBottomThumbRadiusDp, 10, " dp", setOf(5)) {
                    prefs.folderBottomThumbRadiusDp = it
                },
                CompactSliderSpec("Resume Pill", 70, 130, prefs.folderResumePillSizePct, 100, "%", setOf(4, 5)) {
                    prefs.folderResumePillSizePct = it
                },
                CompactSliderSpec("Resume Rad", 0, 32, prefs.folderResumePillRadiusDp, 24, " dp", setOf(4)) {
                    prefs.folderResumePillRadiusDp = it
                },
                CompactSliderSpec("Resume Height", 20, 48, prefs.folderResumePillHeightDp, 28, " dp", setOf(4, 5)) {
                    prefs.folderResumePillHeightDp = it
                },
                CompactSliderSpec("Glass Intensity", 0, 300, prefs.playerLiquidGlassIntensityPct, 75, "%") {
                    prefs.playerLiquidGlassIntensityPct = it
                },
                CompactSliderSpec("Glass Border", 0, 100, prefs.playerLiquidGlassBorderPct, 60, "%") {
                    prefs.playerLiquidGlassBorderPct = it
                },
                CompactSliderSpec("Nav Blur", 0, 100, prefs.bottomBarBlurIntensity, 60, "%", setOf(6)) {
                    prefs.bottomBarBlurIntensity = it
                }
            ),
            onResetAll = {
                prefs.folderPillTarget = 0
                prefs.folderPillBgStyle = 0
                prefs.folderCardBorderAlpha = 136
                prefs.folderCardHeightDp = 126
                prefs.folderVideoCardHeightDp = 42
                prefs.folderPillSizePct = 100
                prefs.folderPillRadiusDp = 24
                prefs.folderFooterRadiusDp = 15
                prefs.folderResumePillRadiusDp = 24
                prefs.folderResumePillHeightDp = 28
                prefs.folderChipSizePct = 100
                prefs.folderFrostBlurPct = 65
                prefs.folderFrostHeightDp = 8
                prefs.folderCarouselCardCount = 5
                prefs.folderCarouselBorderAlpha = 136
                prefs.folderBottomThumbRadiusDp = 10
                prefs.folderResumePillSizePct = 100
            }
        )
    }

    private fun showVideoCustomizeDialog() {
        if (prefs.clearVideoListActive) {
            showClearVideoCustomizeDialog()
            return
        }
        showCompactGridCustomizeDialog(
            title = "Customize Video Cards",
            pillTargetOptions = listOf("Video Cards", "Play / Resume", "Frosted Bar", "Meta Pills"),
            initialPillTarget = prefs.videoPillTarget.coerceIn(0, 3),
            onPillTargetChange = { prefs.videoPillTarget = it },
            onLiveRefresh = {
                videoAdapter.notifyDataSetChanged()
                applyTheme()
            },
            toggles = listOf(
                CompactToggleSpec(
                    label = "Liquid Glass",
                    initial = prefs.liquidGlassTabsEnabled,
                    defaultVal = true
                ) { prefs.liquidGlassTabsEnabled = it; prefs.aggressiveGlassBlur = it },
                CompactToggleSpec(
                    label = "Size Blur Pill (+12%)",
                    initial = prefs.videoSizePillEnabled,
                    defaultVal = false,
                    visibleForTargets = setOf(0, 3)
                ) { prefs.videoSizePillEnabled = it }
            ) + if (prefs.clearLensEnabled && prefs.videoGridColumns == 1) listOf(
                CompactToggleSpec("New Video List", initial = false) {
                    prefs.clearVideoList = true
                    reopenCustomizeDialog(::showVideoCustomizeDialog)
                }
            ) else emptyList(),
            sliders = listOf(
                CompactSliderSpec("Video Border", 0, 220, prefs.videoCardBorderAlpha, 112, "", setOf(0, 2)) {
                    prefs.videoCardBorderAlpha = it
                },
                CompactSliderSpec("Video Height", 60, 140, prefs.videoCardHeightPct, 100, "%", setOf(0)) {
                    prefs.videoCardHeightPct = it
                },
                CompactSliderSpec("Pill Size", 70, 130, prefs.videoPillSizePct, 100, "%", setOf(1, 3)) {
                    prefs.videoPillSizePct = it
                },
                CompactSliderSpec("Pill Radius", 0, 32, prefs.videoPillRadiusDp, 24, " dp", setOf(3)) {
                    prefs.videoPillRadiusDp = it
                },
                CompactSliderSpec("Bar Blur", 0, 100, prefs.videoFrostBlurPct, 65, "%", setOf(2)) {
                    prefs.videoFrostBlurPct = it
                },
                CompactSliderSpec("Bar Height", 2, 28, prefs.videoFrostHeightDp, 6, " dp", setOf(2)) {
                    prefs.videoFrostHeightDp = it
                },
                CompactSliderSpec("Bar Radius", 0, 32, prefs.videoFooterRadiusDp, 15, " dp", setOf(2)) {
                    prefs.videoFooterRadiusDp = it
                },
                CompactSliderSpec("Resume Pill", 70, 130, prefs.videoResumePillSizePct, 100, "%", setOf(1)) {
                    prefs.videoResumePillSizePct = it
                },
                CompactSliderSpec("Resume Rad", 0, 32, prefs.videoResumePillRadiusDp, 24, " dp", setOf(1)) {
                    prefs.videoResumePillRadiusDp = it
                },
                CompactSliderSpec("Glass Intensity", 0, 300, prefs.playerLiquidGlassIntensityPct, 75, "%") {
                    prefs.playerLiquidGlassIntensityPct = it
                },
                CompactSliderSpec("Glass Border", 0, 100, prefs.playerLiquidGlassBorderPct, 60, "%") {
                    prefs.playerLiquidGlassBorderPct = it
                }
            ),
            onResetAll = {
                prefs.videoPillTarget = 0
                prefs.videoSizePillEnabled = false
                prefs.videoCardBorderAlpha = 112
                prefs.videoPillSizePct = 100
                prefs.videoPillRadiusDp = 24
                prefs.videoFooterRadiusDp = 15
                prefs.videoResumePillRadiusDp = 24
                prefs.videoFrostBlurPct = 65
                prefs.videoFrostHeightDp = 6
                prefs.videoCardHeightPct = 100
                prefs.videoResumePillSizePct = 100
            }
        )
    }
}

private val CLEAR_FOLDER_STYLES = listOf("Cinema", "Stack", "Classic", "3 Cards", "Folder Tab", "Mini")
private val CLEAR_VIDEO_STYLES = listOf("List", "Classic")
