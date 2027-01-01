package com.sauravultra.ultramx.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import com.sauravultra.ultramx.player.VideoFilterConfig
import org.json.JSONArray
import org.json.JSONObject

class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ultramx_prefs", Context.MODE_PRIVATE)

    /** Changes whenever any setting changes. */
    fun stateKey(): Int = prefs.all.hashCode()

    var designStyle: DesignStyle
        get() = runCatching {
            DesignStyle.valueOf(prefs.getString(KEY_DESIGN_STYLE, DesignStyle.MATERIAL_3.name)!!)
        }.getOrDefault(DesignStyle.MATERIAL_3)
        set(value) = prefs.edit().putString(KEY_DESIGN_STYLE, value.name).apply()

    var themeBrightness: ThemeBrightness
        get() = runCatching {
            ThemeBrightness.valueOf(prefs.getString(KEY_THEME_BRIGHTNESS, ThemeBrightness.DARK.name)!!)
        }.getOrDefault(ThemeBrightness.DARK)
        set(value) = prefs.edit().putString(KEY_THEME_BRIGHTNESS, value.name).apply()

    var accentPreset: AccentPreset
        get() = runCatching {
            AccentPreset.valueOf(prefs.getString(KEY_ACCENT_PRESET, AccentPreset.COBALT_BLUE.name)!!)
        }.getOrDefault(AccentPreset.COBALT_BLUE)
        set(value) = prefs.edit().putString(KEY_ACCENT_PRESET, value.name).apply()

    var customAccentHex: Int
        get() = prefs.getInt(KEY_CUSTOM_ACCENT, 0)
        set(value) = prefs.edit().putInt(KEY_CUSTOM_ACCENT, value).apply()

    var folderCardStyle: FolderCardStyle
        get() = runCatching {
            FolderCardStyle.valueOf(prefs.getString(KEY_FOLDER_CARD_STYLE, FolderCardStyle.CARD_BORDER.name)!!)
        }.getOrDefault(FolderCardStyle.CARD_BORDER)
        set(value) = prefs.edit().putString(KEY_FOLDER_CARD_STYLE, value.name).apply()

    var showVideoProMeta: Boolean
        get() = prefs.getBoolean(KEY_SHOW_VIDEO_PRO_META, true)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_VIDEO_PRO_META, value).apply()

    var userProfileName: String
        get() = prefs.getString(KEY_PROFILE_NAME, "UltraMx User") ?: "UltraMx User"
        set(value) = prefs.edit().putString(KEY_PROFILE_NAME, value).apply()

    var userAvatarIndex: Int
        get() = prefs.getInt(KEY_AVATAR_INDEX, 0)
        set(value) = prefs.edit().putInt(KEY_AVATAR_INDEX, value).apply()

    var userAvatarUri: String
        get() = prefs.getString(KEY_AVATAR_URI, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AVATAR_URI, value).apply()

    var folderShape: FolderShape
        get() = runCatching {
            FolderShape.valueOf(prefs.getString(KEY_FOLDER_SHAPE, FolderShape.SQUIRCLE.name)!!)
        }.getOrDefault(FolderShape.SQUIRCLE)
        set(value) = prefs.edit().putString(KEY_FOLDER_SHAPE, value.name).apply()

    var folderSurfaceStyle: FolderSurfaceStyle
        get() = runCatching {
            FolderSurfaceStyle.valueOf(prefs.getString(KEY_FOLDER_SURFACE, FolderSurfaceStyle.SOLID.name)!!)
        }.getOrDefault(FolderSurfaceStyle.SOLID)
        set(value) = prefs.edit().putString(KEY_FOLDER_SURFACE, value.name).apply()

    var folderBorderEnabled: Boolean
        get() = prefs.getBoolean(KEY_FOLDER_BORDER, true)
        set(value) = prefs.edit().putBoolean(KEY_FOLDER_BORDER, value).apply()

    var bottomBarStyle: BottomBarStyle
        get() = runCatching {
            BottomBarStyle.valueOf(prefs.getString(KEY_BOTTOM_BAR_STYLE, BottomBarStyle.FLOATING_PILL.name)!!)
        }.getOrDefault(BottomBarStyle.FLOATING_PILL)
        set(value) = prefs.edit().putString(KEY_BOTTOM_BAR_STYLE, value.name).apply()

    var bottomBarBlurEnabled: Boolean
        get() = prefs.getBoolean(KEY_BOTTOM_BAR_BLUR, true)
        set(value) = prefs.edit().putBoolean(KEY_BOTTOM_BAR_BLUR, value).apply()

    var homeGridColumns: Int
        get() = prefs.getInt(KEY_HOME_GRID_COLS, 1).coerceIn(1, 3)
        set(value) = prefs.edit().putInt(KEY_HOME_GRID_COLS, value.coerceIn(1, 3)).apply()

    var progressThicknessDp: Int
        get() = prefs.getInt(KEY_PROGRESS_THICKNESS, 8).coerceIn(4, 14)
        set(value) = prefs.edit().putInt(KEY_PROGRESS_THICKNESS, value.coerceIn(4, 14)).apply()

    var playerSeekWidthPct: Int
        get() = prefs.getInt(KEY_PLAYER_SEEK_WIDTH_PCT, 70).coerceIn(40, 100)
        set(value) = prefs.edit().putInt(KEY_PLAYER_SEEK_WIDTH_PCT, value.coerceIn(40, 100)).apply()

    var appFontStyle: AppFontStyle
        get() = runCatching {
            AppFontStyle.valueOf(prefs.getString(KEY_APP_FONT, AppFontStyle.DEFAULT.name)!!)
        }.getOrDefault(AppFontStyle.DEFAULT)
        set(value) = prefs.edit().putString(KEY_APP_FONT, value.name).apply()

    var appDpiScale: Float
        get() = prefs.getFloat(KEY_APP_DPI_SCALE, 1.0f).coerceIn(0.30f, 1.35f)
        set(value) = prefs.edit().putFloat(KEY_APP_DPI_SCALE, value.coerceIn(0.30f, 1.35f)).apply()

    var appDisplayDensityScale: Float
        get() = prefs.getFloat(KEY_APP_DISPLAY_DENSITY_SCALE, 1.0f).coerceIn(0.50f, 1.35f)
        set(value) = prefs.edit().putFloat(KEY_APP_DISPLAY_DENSITY_SCALE, value.coerceIn(0.50f, 1.35f)).apply()

    var videoGridColumns: Int
        get() = prefs.getInt(KEY_VIDEO_GRID_COLS, if (isGridView) 2 else 1).coerceIn(1, 3)
        set(value) = prefs.edit().putInt(KEY_VIDEO_GRID_COLS, value.coerceIn(1, 3)).apply()

    var isGridView: Boolean
        get() = prefs.getBoolean(KEY_GRID_VIEW, false)
        set(value) = prefs.edit().putBoolean(KEY_GRID_VIEW, value).apply()

    var sortOrder: SortOrder
        get() = runCatching {
            SortOrder.valueOf(prefs.getString(KEY_SORT_ORDER, SortOrder.DATE_DESC.name)!!)
        }.getOrDefault(SortOrder.DATE_DESC)
        set(value) = prefs.edit().putString(KEY_SORT_ORDER, value.name).apply()

    var decoderMode: DecoderMode
        get() = runCatching {
            DecoderMode.valueOf(prefs.getString(KEY_DECODER_MODE, DecoderMode.HW_PLUS.name)!!)
        }.getOrDefault(DecoderMode.HW_PLUS)
        set(value) = prefs.edit().putString(KEY_DECODER_MODE, value.name).apply()

    var doubleTapSeekSec: Int
        get() = prefs.getInt(KEY_DOUBLE_TAP_SEC, 10)
        set(value) = prefs.edit().putInt(KEY_DOUBLE_TAP_SEC, value).apply()

    var autoResume: Boolean
        get() = prefs.getBoolean(KEY_AUTO_RESUME, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_RESUME, value).apply()

    var backgroundPlay: Boolean
        get() = prefs.getBoolean(KEY_BACKGROUND_PLAY, false)
        set(value) = prefs.edit().putBoolean(KEY_BACKGROUND_PLAY, value).apply()

    var autoPlayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, value).apply()

    var gesturesEnabled: Boolean
        get() = prefs.getBoolean(KEY_GESTURES_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GESTURES_ENABLED, value).apply()

    var screenMoveEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCREEN_MOVE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SCREEN_MOVE_ENABLED, value).apply()

    var force60FpsEnabled: Boolean
        get() = prefs.getBoolean(KEY_FORCE_60FPS, false)
        set(value) = prefs.edit().putBoolean(KEY_FORCE_60FPS, value).apply()

    var cinemaBarsEnabled: Boolean
        get() = prefs.getBoolean("cinema_bars_enabled", false)
        set(value) = prefs.edit().putBoolean("cinema_bars_enabled", value).apply()

    var savedAspectMode: AspectMode
        get() = runCatching {
            AspectMode.valueOf(prefs.getString(KEY_SAVED_ASPECT_MODE, AspectMode.FIT.name)!!)
        }.getOrDefault(AspectMode.FIT)
        set(value) = prefs.edit().putString(KEY_SAVED_ASPECT_MODE, value.name).apply()

    var savedVideoZoom: Float
        get() = prefs.getFloat(KEY_SAVED_VIDEO_ZOOM, 1.0f).coerceIn(0.5f, 4.0f)
        set(value) = prefs.edit().putFloat(KEY_SAVED_VIDEO_ZOOM, value.coerceIn(0.5f, 4.0f)).apply()

    var autoCheckOta: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_OTA, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_OTA, value).apply()

    /** The app asks for "All files access" by itself only once. */
    var allFilesAsked: Boolean
        get() = prefs.getBoolean("all_files_asked", false)
        set(value) = prefs.edit().putBoolean("all_files_asked", value).apply()

    var autoRefreshLibrary: Boolean
        get() = prefs.getBoolean("auto_refresh_library", true)
        set(value) = prefs.edit().putBoolean("auto_refresh_library", value).apply()

    var eqPresetIndex: Int
        get() = prefs.getInt(KEY_EQ_PRESET, 0)
        set(value) = prefs.edit().putInt(KEY_EQ_PRESET, value).apply()

    var loudnessBoostPercent: Int
        get() = prefs.getInt(KEY_LOUDNESS_BOOST, 0).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_LOUDNESS_BOOST, value.coerceIn(0, 100)).apply()

    var defaultFilterConfig: VideoFilterConfig
        get() = VideoFilterConfig.fromJsonString(prefs.getString(KEY_DEFAULT_FILTER, null))
        set(value) = prefs.edit().putString(KEY_DEFAULT_FILTER, value.toJsonString()).apply()

    var subtitleStyle: SubtitleStyleConfig
        get() = SubtitleStyleConfig(
            fontSizeSp = prefs.getFloat(KEY_SUB_SIZE, 18f),
            bottomPaddingPercent = prefs.getInt(KEY_SUB_BOTTOM, 8),
            bgAlphaPercent = prefs.getInt(KEY_SUB_BG_ALPHA, 45),
            textColorHex = prefs.getInt(KEY_SUB_COLOR, Color.WHITE),
            bold = prefs.getBoolean(KEY_SUB_BOLD, false)
        )
        set(value) {
            prefs.edit()
                .putFloat(KEY_SUB_SIZE, value.fontSizeSp)
                .putInt(KEY_SUB_BOTTOM, value.bottomPaddingPercent)
                .putInt(KEY_SUB_BG_ALPHA, value.bgAlphaPercent)
                .putInt(KEY_SUB_COLOR, value.textColorHex)
                .putBoolean(KEY_SUB_BOLD, value.bold)
                .apply()
        }

    fun getSavedPosition(uriString: String): Long {
        return prefs.getLong("pos_${uriString.hashCode()}", 0L)
    }

    fun savePosition(uriString: String, positionMs: Long, durationMs: Long) {
        val editor = prefs.edit()
        if (durationMs > 0 && positionMs >= durationMs - 2500L) {
            editor.remove("pos_${uriString.hashCode()}")
        } else if (positionMs > 1500L) {
            editor.putLong("pos_${uriString.hashCode()}", positionMs)
        }
        val watched = prefs.getStringSet(KEY_WATCHED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        watched.add(uriString)
        editor.putStringSet(KEY_WATCHED_SET, watched)
        editor.putString(KEY_LAST_URI, uriString)
        editor.apply()
    }

    fun isWatched(uriString: String): Boolean {
        return prefs.getStringSet(KEY_WATCHED_SET, emptySet())?.contains(uriString) == true
    }

    fun markAsNew(uriString: String) {
        val editor = prefs.edit()
        editor.remove("pos_${uriString.hashCode()}")
        val watched = prefs.getStringSet(KEY_WATCHED_SET, emptySet())?.toMutableSet() ?: mutableSetOf()
        watched.remove(uriString)
        editor.putStringSet(KEY_WATCHED_SET, watched)
        if (prefs.getString(KEY_LAST_URI, null) == uriString) {
            editor.remove(KEY_LAST_URI)
        }
        editor.apply()
    }

    fun getLastPlayedUri(): String? = prefs.getString(KEY_LAST_URI, null)

    fun setLastPlayedMeta(uriString: String, title: String) {
        prefs.edit()
            .putString(KEY_LAST_URI, uriString)
            .putString(KEY_LAST_TITLE, title)
            .apply()
    }

    fun getLastPlayedTitle(): String? = prefs.getString(KEY_LAST_TITLE, null)

    fun isFavorite(uriString: String): Boolean {
        return prefs.getStringSet(KEY_FAVORITES, emptySet())?.contains(uriString) == true
    }

    fun toggleFavorite(uriString: String): Boolean {
        val favs = prefs.getStringSet(KEY_FAVORITES, emptySet())?.toMutableSet() ?: mutableSetOf()
        val added = if (favs.contains(uriString)) {
            favs.remove(uriString)
            false
        } else {
            favs.add(uriString)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITES, favs).apply()
        return added
    }

    fun getRecentStreams(): List<StreamEntry> {
        val raw = prefs.getString(KEY_STREAMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        StreamEntry(
                            title = obj.optString("title", "Network Stream"),
                            url = obj.getString("url"),
                            addedAtMs = obj.optLong("addedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addRecentStream(title: String, url: String) {
        val current = getRecentStreams().filterNot { it.url == url }.toMutableList()
        current.add(0, StreamEntry(title.ifBlank { url }, url, System.currentTimeMillis()))
        val trimmed = current.take(20)
        val arr = JSONArray()
        trimmed.forEach { entry ->
            arr.put(JSONObject().apply {
                put("title", entry.title)
                put("url", entry.url)
                put("addedAtMs", entry.addedAtMs)
            })
        }
        prefs.edit().putString(KEY_STREAMS, arr.toString()).apply()
    }

    fun removeRecentStream(url: String) {
        val current = getRecentStreams().filterNot { it.url == url }
        val arr = JSONArray()
        current.forEach { entry ->
            arr.put(JSONObject().apply {
                put("title", entry.title)
                put("url", entry.url)
                put("addedAtMs", entry.addedAtMs)
            })
        }
        prefs.edit().putString(KEY_STREAMS, arr.toString()).apply()
    }

    var iconPackStyle: IconPackStyle
        get() = runCatching {
            IconPackStyle.valueOf(prefs.getString(KEY_ICON_PACK, IconPackStyle.MATERIAL.name)!!)
        }.getOrDefault(IconPackStyle.MATERIAL)
        set(value) = prefs.edit().putString(KEY_ICON_PACK, value.name).apply()

    var systemDarkPitchBlack: Boolean
        get() = prefs.getBoolean(KEY_SYS_DARK_PITCH_BLACK, false)
        set(value) = prefs.edit().putBoolean(KEY_SYS_DARK_PITCH_BLACK, value).apply()

    var bottomBarBlurIntensity: Int
        get() = prefs.getInt(KEY_BOTTOM_BAR_BLUR_INTENSITY, 70).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_BOTTOM_BAR_BLUR_INTENSITY, value.coerceIn(0, 100)).apply()

    var bottomBarLiquidIntensity: Int
        get() = prefs.getInt(KEY_BOTTOM_BAR_LIQUID_INTENSITY, 50).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_BOTTOM_BAR_LIQUID_INTENSITY, value.coerceIn(0, 100)).apply()

    var bottomBarSurfaceStyle: FolderSurfaceStyle
        get() = runCatching {
            FolderSurfaceStyle.valueOf(prefs.getString(KEY_BOTTOM_BAR_SURFACE, FolderSurfaceStyle.GLASS.name)!!)
        }.getOrDefault(FolderSurfaceStyle.GLASS)
        set(value) = prefs.edit().putString(KEY_BOTTOM_BAR_SURFACE, value.name).apply()

    var bottomBarCornerDp: Int
        get() = prefs.getInt(KEY_BOTTOM_BAR_CORNER_DP, 30).coerceIn(0, 80)
        set(value) = prefs.edit().putInt(KEY_BOTTOM_BAR_CORNER_DP, value.coerceIn(0, 80)).apply()

    var logoPillStyle: LogoPillStyle
        get() = runCatching {
            LogoPillStyle.valueOf(prefs.getString(KEY_LOGO_PILL_STYLE, LogoPillStyle.MULTICOLOR.name)!!)
        }.getOrDefault(LogoPillStyle.MULTICOLOR)
        set(value) = prefs.edit().putString(KEY_LOGO_PILL_STYLE, value.name).apply()

    // 0 = None, 1 = Frosted Play Circle, 2 = 3D Glass Prism Play
    var logoIconStyle: Int
        get() = prefs.getInt("logo_icon_style", 1).coerceIn(0, 2)
        set(value) = prefs.edit().putInt("logo_icon_style", value.coerceIn(0, 2)).apply()

    var glass3dEnabled: Boolean
        get() = prefs.getBoolean(KEY_GLASS_3D_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_GLASS_3D_ENABLED, value).apply()

    var cinematicUiEnabled: Boolean
        get() = prefs.getBoolean(KEY_CINEMATIC_UI_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_CINEMATIC_UI_ENABLED, value).apply()

    var cinematicScrollTopBar: Boolean
        get() = prefs.getBoolean("cinematic_scroll_top_bar", false)
        set(value) = prefs.edit().putBoolean("cinematic_scroll_top_bar", value).apply()

    var acrylicFolderCardsEnabled: Boolean
        get() = prefs.getBoolean("acrylic_folder_cards_enabled", false)
        set(value) = prefs.edit().putBoolean("acrylic_folder_cards_enabled", value).apply()

    var acrylicFolderRows: Int
        get() = prefs.getInt("acrylic_folder_rows", 4).coerceIn(3, 4)
        set(value) = prefs.edit().putInt("acrylic_folder_rows", value.coerceIn(3, 4)).apply()

    var folderCarousel5Card: Boolean
        get() = prefs.getBoolean("folder_carousel_5_card", false)
        set(value) = prefs.edit().putBoolean("folder_carousel_5_card", value).apply()

    // 0 = 3 Cards, 1 = 5 Cards, 2 = 5 Cards Pills (Hero Resume Pill + Progress + Mini Row)
    var folderCarouselStyle: Int
        get() = prefs.getInt("folder_carousel_style", if (folderCarousel5Card) 1 else 0).coerceIn(0, 2)
        set(value) {
            val v = value.coerceIn(0, 2)
            prefs.edit()
                .putInt("folder_carousel_style", v)
                .putBoolean("folder_carousel_5_card", v >= 1)
                .apply()
        }

    fun isFolderCollapsed(bucketId: String): Boolean {
        return prefs.getStringSet("collapsed_folders", emptySet())?.contains(bucketId) == true
    }

    fun setFolderCollapsed(bucketId: String, collapsed: Boolean) {
        val next = prefs.getStringSet("collapsed_folders", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (collapsed) next.add(bucketId) else next.remove(bucketId)
        prefs.edit().putStringSet("collapsed_folders", next).apply()
    }

    fun collapseAllFolders(bucketIds: Collection<String>) {
        prefs.edit().putStringSet("collapsed_folders", bucketIds.toSet()).apply()
    }

    fun expandAllFolders() {
        prefs.edit().putStringSet("collapsed_folders", emptySet()).apply()
    }

    fun isVideoCollapsed(uri: String): Boolean {
        return prefs.getStringSet("collapsed_videos", emptySet())?.contains(uri) == true
    }

    fun setVideoCollapsed(uri: String, collapsed: Boolean) {
        val next = prefs.getStringSet("collapsed_videos", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (collapsed) next.add(uri) else next.remove(uri)
        prefs.edit().putStringSet("collapsed_videos", next).apply()
    }

    fun collapseAllVideos(uris: Collection<String>) {
        prefs.edit().putStringSet("collapsed_videos", uris.toSet()).apply()
    }

    fun expandAllVideos() {
        prefs.edit().putStringSet("collapsed_videos", emptySet()).apply()
    }

    var playerTopBarWidthPct: Int
        get() = prefs.getInt(KEY_PLAYER_TOP_WIDTH_PCT, 100).coerceIn(50, 100)
        set(value) = prefs.edit().putInt(KEY_PLAYER_TOP_WIDTH_PCT, value.coerceIn(50, 100)).apply()

    var playerTopBarHeightDp: Int
        get() = prefs.getInt(KEY_PLAYER_TOP_HEIGHT_DP, 94).coerceIn(40, 120)
        set(value) = prefs.edit().putInt(KEY_PLAYER_TOP_HEIGHT_DP, value.coerceIn(40, 120)).apply()

    var playerBottomBarHeightDp: Int
        get() = prefs.getInt(KEY_PLAYER_BOTTOM_HEIGHT_DP, 94).coerceIn(40, 120)
        set(value) = prefs.edit().putInt(KEY_PLAYER_BOTTOM_HEIGHT_DP, value.coerceIn(40, 120)).apply()

    var playerTopBarOffsetDp: Int
        get() = prefs.getInt("player_top_offset_dp", 0).coerceIn(0, 120)
        set(value) = prefs.edit().putInt("player_top_offset_dp", value.coerceIn(0, 120)).apply()

    var playerBottomBarOffsetDp: Int
        get() = prefs.getInt("player_bottom_offset_dp", 0).coerceIn(0, 120)
        set(value) = prefs.edit().putInt("player_bottom_offset_dp", value.coerceIn(0, 120)).apply()

    var playerButtonSizeScalePct: Int
        get() = prefs.getInt("player_btn_size_pct", 100).coerceIn(70, 200)
        set(value) = prefs.edit().putInt("player_btn_size_pct", value.coerceIn(70, 200)).apply()

    /** Space between the play button and the buttons next to it. */
    var playerPlayGapDp: Int
        get() = prefs.getInt("player_play_gap_dp", 14).coerceIn(0, 60)
        set(value) = prefs.edit().putInt("player_play_gap_dp", value.coerceIn(0, 60)).apply()

    /** Space between the two buttons on each side of the play button. */
    var playerSideGapDp: Int
        get() = prefs.getInt("player_side_gap_dp", 10).coerceIn(0, 60)
        set(value) = prefs.edit().putInt("player_side_gap_dp", value.coerceIn(0, 60)).apply()

    var playerSideBtnSizeScalePct: Int
        get() = prefs.getInt("player_side_btn_size_pct", 100).coerceIn(70, 200)
        set(value) = prefs.edit().putInt("player_side_btn_size_pct", value.coerceIn(70, 200)).apply()

    var playerBarBlurPct: Int
        get() = prefs.getInt("player_bar_blur_pct", 70).coerceIn(0, 200)
        set(value) = prefs.edit().putInt("player_bar_blur_pct", value.coerceIn(0, 200)).apply()

    var playerBarCornerRadiusDp: Int
        get() = prefs.getInt("player_bar_corner_dp", 48).coerceIn(0, 48)
        set(value) = prefs.edit().putInt("player_bar_corner_dp", value.coerceIn(0, 48)).apply()

    var playerTitleIconSizeDp: Int
        get() = prefs.getInt("player_title_icon_dp", 38).coerceIn(28, 72)
        set(value) = prefs.edit().putInt("player_title_icon_dp", value.coerceIn(28, 72)).apply()

    var playerBarBorderAlpha: Int
        get() = prefs.getInt("player_bar_border_alpha", 55).coerceIn(0, 200)
        set(value) = prefs.edit().putInt("player_bar_border_alpha", value.coerceIn(0, 200)).apply()

    var playerBarEdgeBlendPct: Int
        get() = prefs.getInt("player_bar_edge_blend_pct", 0).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("player_bar_edge_blend_pct", value.coerceIn(0, 100)).apply()

    // Folder tab long-press profile customizations
    var folderCardBorderAlpha: Int
        get() = prefs.getInt("folder_card_border_alpha", 136).coerceIn(0, 220)
        set(value) = prefs.edit().putInt("folder_card_border_alpha", value.coerceIn(0, 220)).apply()

    var folderPillSizePct: Int
        get() = prefs.getInt("folder_pill_size_pct", 100).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("folder_pill_size_pct", value.coerceIn(70, 130)).apply()

    var folderPillRadiusDp: Int
        get() = prefs.getInt("folder_pill_radius_dp", 24).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("folder_pill_radius_dp", value.coerceIn(0, 32)).apply()

    var folderPillTarget: Int
        get() = prefs.getInt("folder_pill_target", 0).coerceIn(0, 6)
        set(value) = prefs.edit().putInt("folder_pill_target", value.coerceIn(0, 6)).apply()

    var folderFrostBlurPct: Int
        get() = prefs.getInt("folder_frost_blur_pct", 65).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("folder_frost_blur_pct", value.coerceIn(0, 100)).apply()

    var folderFrostHeightDp: Int
        get() = prefs.getInt("folder_frost_height_dp", 8).coerceIn(2, 32)
        set(value) = prefs.edit().putInt("folder_frost_height_dp", value.coerceIn(2, 32)).apply()

    var folderCardHeightDp: Int
        get() = prefs.getInt("folder_card_height_dp", 126).coerceIn(50, 200)
        set(value) = prefs.edit().putInt("folder_card_height_dp", value.coerceIn(50, 200)).apply()

    var folderVideoCardHeightDp: Int
        get() = prefs.getInt("folder_video_card_height_dp", 42).coerceIn(28, 96)
        set(value) = prefs.edit().putInt("folder_video_card_height_dp", value.coerceIn(28, 96)).apply()

    var folderChipSizePct: Int
        get() = prefs.getInt("folder_chip_size_pct", 100).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("folder_chip_size_pct", value.coerceIn(70, 130)).apply()

    var folderCarouselCardCount: Int
        get() = prefs.getInt("folder_carousel_count", 5).coerceIn(3, 5)
        set(value) = prefs.edit().putInt("folder_carousel_count", value.coerceIn(3, 5)).apply()

    var folderCarouselBorderAlpha: Int
        get() = prefs.getInt("folder_carousel_border_alpha", 136).coerceIn(0, 220)
        set(value) = prefs.edit().putInt("folder_carousel_border_alpha", value.coerceIn(0, 220)).apply()

    var folderBottomThumbRadiusDp: Int
        get() = prefs.getInt("folder_bottom_thumb_rad_dp", 10).coerceIn(0, 24)
        set(value) = prefs.edit().putInt("folder_bottom_thumb_rad_dp", value.coerceIn(0, 24)).apply()

    var folderPillBgStyle: Int
        get() = prefs.getInt("folder_pill_bg_style", 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt("folder_pill_bg_style", value.coerceIn(0, 3)).apply()

    var videoPillBgStyle: Int
        get() = prefs.getInt("video_pill_bg_style", 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt("video_pill_bg_style", value.coerceIn(0, 3)).apply()

    // Videos tab long-press profile customizations
    var videoCardBorderAlpha: Int
        get() = prefs.getInt("video_card_border_alpha", 112).coerceIn(0, 220)
        set(value) = prefs.edit().putInt("video_card_border_alpha", value.coerceIn(0, 220)).apply()

    var videoPillSizePct: Int
        get() = prefs.getInt("video_pill_size_pct", 100).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("video_pill_size_pct", value.coerceIn(70, 130)).apply()

    var videoPillRadiusDp: Int
        get() = prefs.getInt("video_pill_radius_dp", 24).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("video_pill_radius_dp", value.coerceIn(0, 32)).apply()

    var videoPillTarget: Int
        get() = prefs.getInt("video_pill_target", 0).coerceIn(0, 3)
        set(value) = prefs.edit().putInt("video_pill_target", value.coerceIn(0, 3)).apply()

    var videoFrostBlurPct: Int
        get() = prefs.getInt("video_frost_blur_pct", 65).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("video_frost_blur_pct", value.coerceIn(0, 100)).apply()

    var videoFrostHeightDp: Int
        get() = prefs.getInt("video_frost_height_dp", 6).coerceIn(2, 28)
        set(value) = prefs.edit().putInt("video_frost_height_dp", value.coerceIn(2, 28)).apply()

    var videoCardHeightPct: Int
        get() = prefs.getInt("video_card_height_pct", 100).coerceIn(60, 140)
        set(value) = prefs.edit().putInt("video_card_height_pct", value.coerceIn(60, 140)).apply()

    var resumePillSizePct: Int
        get() = prefs.getInt("resume_pill_size_pct", 100).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("resume_pill_size_pct", value.coerceIn(70, 130)).apply()

    var folderResumePillSizePct: Int
        get() = prefs.getInt("folder_resume_pill_pct", resumePillSizePct).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("folder_resume_pill_pct", value.coerceIn(70, 130)).apply()

    var folderFooterRadiusDp: Int
        get() = prefs.getInt("folder_footer_radius_dp", 15).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("folder_footer_radius_dp", value.coerceIn(0, 32)).apply()

    var folderResumePillRadiusDp: Int
        get() = prefs.getInt("folder_resume_pill_radius_dp", 24).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("folder_resume_pill_radius_dp", value.coerceIn(0, 32)).apply()

    var folderResumePillHeightDp: Int
        get() = prefs.getInt("folder_resume_pill_height_dp", 28).coerceIn(20, 48)
        set(value) = prefs.edit().putInt("folder_resume_pill_height_dp", value.coerceIn(20, 48)).apply()

    var videoResumePillSizePct: Int
        get() = prefs.getInt("video_resume_pill_pct", resumePillSizePct).coerceIn(70, 130)
        set(value) = prefs.edit().putInt("video_resume_pill_pct", value.coerceIn(70, 130)).apply()

    var videoFooterRadiusDp: Int
        get() = prefs.getInt("video_footer_radius_dp", 15).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("video_footer_radius_dp", value.coerceIn(0, 32)).apply()

    var videoResumePillRadiusDp: Int
        get() = prefs.getInt("video_resume_pill_radius_dp", 24).coerceIn(0, 32)
        set(value) = prefs.edit().putInt("video_resume_pill_radius_dp", value.coerceIn(0, 32)).apply()

    var playerIconPack: Int
        get() = prefs.getInt("player_icon_pack", 0).coerceIn(0, 4)
        set(value) = prefs.edit().putInt("player_icon_pack", value.coerceIn(0, 4)).apply()

    // Own pack for the icons to the right of the player title; -1 = same as playerIconPack.
    var playerTitleRightPack: Int
        get() = prefs.getInt("player_title_right_pack", -1).coerceIn(-1, 4)
        set(value) = prefs.edit().putInt("player_title_right_pack", value.coerceIn(-1, 4)).apply()

    var playerIconInnerScalePct: Int
        get() = prefs.getInt("player_icon_inner_scale_pct", 100).coerceIn(50, 200)
        set(value) = prefs.edit().putInt("player_icon_inner_scale_pct", value.coerceIn(50, 200)).apply()

    var playerCenterIconInnerScalePct: Int
        get() = prefs.getInt("player_center_icon_inner_scale_pct", 100).coerceIn(50, 200)
        set(value) = prefs.edit().putInt("player_center_icon_inner_scale_pct", value.coerceIn(50, 200)).apply()

    var playerSideIconInnerScalePct: Int
        get() = prefs.getInt("player_side_icon_inner_scale_pct", 100).coerceIn(50, 200)
        set(value) = prefs.edit().putInt("player_side_icon_inner_scale_pct", value.coerceIn(50, 200)).apply()

    var playerCustomizeTab: Int
        get() = prefs.getInt("player_customize_tab", 0).coerceIn(0, 6)
        set(value) = prefs.edit().putInt("player_customize_tab", value.coerceIn(0, 6)).apply()

    var playerPlayCoreEnabled: Boolean
        get() = prefs.getBoolean("player_play_core_enabled", false)
        set(value) = prefs.edit().putBoolean("player_play_core_enabled", value).apply()

    var playerPlayCoreInsetDp: Int
        get() = prefs.getInt("player_play_core_inset_dp", 11).coerceIn(2, 24)
        set(value) = prefs.edit().putInt("player_play_core_inset_dp", value.coerceIn(2, 24)).apply()

    var playerPlayCoreColorMode: Int
        get() = prefs.getInt("player_play_core_color_mode", 0).coerceIn(0, 6)
        set(value) = prefs.edit().putInt("player_play_core_color_mode", value.coerceIn(0, 6)).apply()

    var playerPlayCoreCustomColorHex: Int
        get() = prefs.getInt("player_play_core_custom_hex", Color.parseColor("#E11D48"))
        set(value) = prefs.edit().putInt("player_play_core_custom_hex", value).apply()

    var playerPlayBtnPaddingDp: Int
        get() = prefs.getInt("player_play_btn_padding_dp", 0).coerceIn(0, 24)
        set(value) = prefs.edit().putInt("player_play_btn_padding_dp", value.coerceIn(0, 24)).apply()

    var playerOsdSliderScalePct: Int
        get() = prefs.getInt("player_osd_slider_scale_pct", 100).coerceIn(70, 160)
        set(value) = prefs.edit().putInt("player_osd_slider_scale_pct", value.coerceIn(70, 160)).apply()

    var playerOsdIconSizeDp: Int
        get() = prefs.getInt("player_osd_icon_size_dp", 22).coerceIn(14, 36)
        set(value) = prefs.edit().putInt("player_osd_icon_size_dp", value.coerceIn(14, 36)).apply()

    fun getPlayerIconPackOverride(key: String): Int =
        prefs.getInt("player_icon_pack_ov_$key", -1).coerceIn(-1, 4)

    fun setPlayerIconPackOverride(key: String, pack: Int) {
        prefs.edit().putInt("player_icon_pack_ov_$key", pack.coerceIn(-1, 4)).apply()
    }

    fun getPlayerCustomIconUri(key: String): String? =
        prefs.getString("player_custom_icon_uri_$key", null)?.takeIf { it.isNotBlank() }

    fun setPlayerCustomIconUri(key: String, uri: String?) {
        val ed = prefs.edit()
        if (uri.isNullOrBlank()) ed.remove("player_custom_icon_uri_$key")
        else ed.putString("player_custom_icon_uri_$key", uri)
        ed.apply()
    }

    fun isTitleIconVisible(key: String): Boolean =
        prefs.getBoolean("player_title_icon_vis_$key", true)

    fun setTitleIconVisible(key: String, visible: Boolean) {
        prefs.edit().putBoolean("player_title_icon_vis_$key", visible).apply()
    }

    var groupSeriesPlaylists: Boolean
        get() = prefs.getBoolean("group_series_playlists", false)
        set(value) = prefs.edit().putBoolean("group_series_playlists", value).apply()

    fun getPinnedFolders(): Set<String> =
        prefs.getStringSet("pinned_folders", emptySet())?.toSet() ?: emptySet()

    fun isFolderPinned(bucketId: String): Boolean =
        getPinnedFolders().contains(bucketId)

    fun togglePinFolder(bucketId: String): Boolean {
        val next = getPinnedFolders().toMutableSet()
        val pinned = if (next.contains(bucketId)) {
            next.remove(bucketId); false
        } else {
            next.add(bucketId); true
        }
        prefs.edit().putStringSet("pinned_folders", next).apply()
        return pinned
    }

    var tabGradientBlurPct: Int
        get() = prefs.getInt("tab_gradient_blur_pct", 0).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("tab_gradient_blur_pct", value.coerceIn(0, 100)).apply()

    var liquidGlassEverywhere: Boolean
        get() = prefs.getBoolean("liquid_glass_everywhere", false)
        set(value) = prefs.edit().putBoolean("liquid_glass_everywhere", value).apply()

    // "Clear Lens" glass for the home tabs and the player. Off leaves every other glass setting in charge.
    var clearLensEnabled: Boolean
        get() = prefs.getBoolean("clear_lens_enabled", false)
        set(value) = prefs.edit().putBoolean("clear_lens_enabled", value).apply()

    // Page behind the home tabs and settings: 0 = Original, 1 = Plain, 2 = Glow, 3 = Photo, 4 = Blur. See PageBackground.
    var pageBgStyle: Int
        get() = prefs.getInt("page_bg_style", 0).coerceIn(0, 4)
        set(value) = prefs.edit().putInt("page_bg_style", value.coerceIn(0, 4)).apply()

    // 0 = accent colour, then the ready-made sets, then the custom colour.
    var pageBgColors: Int
        get() = prefs.getInt("page_bg_colors", 0).coerceAtLeast(0)
        set(value) = prefs.edit().putInt("page_bg_colors", value.coerceAtLeast(0)).apply()

    var pageBgCustomColor: Int
        get() = prefs.getInt("page_bg_custom_color", 0xFF7C5CFF.toInt())
        set(value) = prefs.edit().putInt("page_bg_custom_color", value).apply()

    var pageBgStrength: Int
        get() = prefs.getInt("page_bg_strength", 50).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("page_bg_strength", value.coerceIn(0, 100)).apply()

    // Colour in the Blur page; 0 is neutral frosted glass.
    var pageBgTint: Int
        get() = prefs.getInt("page_bg_tint", 0).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("page_bg_tint", value.coerceIn(0, 100)).apply()

    var pageBgBlur: Int
        get() = prefs.getInt("page_bg_blur", 40).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("page_bg_blur", value.coerceIn(0, 100)).apply()

    var pageBgFade: Int
        get() = prefs.getInt("page_bg_fade", 45).coerceIn(0, 90)
        set(value) = prefs.edit().putInt("page_bg_fade", value.coerceIn(0, 90)).apply()

    // When the photo was chosen; 0 without a photo.
    var pageBgPhotoStamp: Long
        get() = prefs.getLong("page_bg_photo_stamp", 0L)
        set(value) = prefs.edit().putLong("page_bg_photo_stamp", value).apply()

    // Clear Lens folder cards: 0 = Cinema, 1 = Stack, 2 = the original cards, 3 = 3 Cards, 4 = Folder Tab, 5 = Mini.
    // Used with one folder column.
    var clearFolderStyle: Int
        get() = prefs.getInt("clear_folder_style", 0).coerceIn(0, 5)
        set(value) = prefs.edit().putInt("clear_folder_style", value.coerceIn(0, 5)).apply()

    val clearFolderCardsActive: Boolean
        get() = clearLensEnabled && clearFolderStyle != 2 && homeGridColumns == 1

    /** The card style in use, numbered like [clearFolderStyle]. The original "3 Cards" option uses the same card as style 3. */
    val folderCardKind: Int
        get() = when {
            clearFolderCardsActive -> clearFolderStyle
            homeGridColumns == 1 && acrylicFolderCardsEnabled && folderCarouselStyle == 0 -> 3
            else -> 2
        }

    // Clear Lens video list. Off keeps the original video cards. Used with one video column.
    var clearVideoList: Boolean
        get() = prefs.getBoolean("clear_video_list", true)
        set(value) = prefs.edit().putBoolean("clear_video_list", value).apply()

    val clearVideoListActive: Boolean
        get() = clearLensEnabled && clearVideoList && videoGridColumns == 1

    /** Whether the player draws liquid glass, from either the original style or Clear Lens. */
    val playerLiquidGlassActive: Boolean
        get() = clearLensEnabled || playerLiquidGlassBlur

    var playerSeekThumbStyle: Int
        get() = prefs.getInt("player_seek_thumb_style", 0).coerceIn(0, 5)
        set(value) = prefs.edit().putInt("player_seek_thumb_style", value.coerceIn(0, 5)).apply()

    var playerPlayCoreBlurPct: Int
        get() = prefs.getInt("player_play_core_blur_pct", 80).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("player_play_core_blur_pct", value.coerceIn(0, 100)).apply()

    // 0 = Classic, 5 = Segments, 6 = Liquid, 7 = Color Glow. 1 to 4 were colour gradients that Color Glow replaced.
    var playerSeekBarStyle: Int
        get() = prefs.getInt("player_seek_bar_style", 0).coerceIn(0, 7).let { if (it in 1..4) 7 else it }
        set(value) = prefs.edit().putInt("player_seek_bar_style", value.coerceIn(0, 7)).apply()

    var playerTitleIconCircles: Boolean
        get() = prefs.getBoolean("player_title_icon_circles", true)
        set(value) = prefs.edit().putBoolean("player_title_icon_circles", value).apply()

    var playerShowChapters: Boolean
        get() = prefs.getBoolean("player_show_chapters", true)
        set(value) = prefs.edit().putBoolean("player_show_chapters", value).apply()

    var stripEmbeddedSubtitles: Boolean
        get() = prefs.getBoolean("strip_embedded_subtitles", false)
        set(value) = prefs.edit().putBoolean("strip_embedded_subtitles", value).apply()

    var playerSwapSkipSeek: Boolean
        get() = prefs.getBoolean("player_swap_skip_seek", false)
        set(value) = prefs.edit().putBoolean("player_swap_skip_seek", value).apply()

    var videoSizePillEnabled: Boolean
        get() = prefs.getBoolean("video_size_pill_enabled", false)
        set(value) = prefs.edit().putBoolean("video_size_pill_enabled", value).apply()

    var aboutAvatarSizeDp: Int
        get() = prefs.getInt("about_avatar_size_dp", 92).coerceIn(68, 120)
        set(value) = prefs.edit().putInt("about_avatar_size_dp", value.coerceIn(68, 120)).apply()

    var aboutBtnHeightDp: Int
        get() = prefs.getInt("about_btn_height_dp", 42).coerceIn(32, 56)
        set(value) = prefs.edit().putInt("about_btn_height_dp", value.coerceIn(32, 56)).apply()

    var aboutBtnWidthDp: Int
        get() = prefs.getInt("about_btn_width_dp", 0).coerceIn(0, 260)
        set(value) = prefs.edit().putInt("about_btn_width_dp", value.coerceIn(0, 260)).apply()

    var aboutBtnFontSp: Int
        get() = prefs.getInt("about_btn_font_sp", 14).coerceIn(10, 20)
        set(value) = prefs.edit().putInt("about_btn_font_sp", value.coerceIn(10, 20)).apply()

    var aboutCardRadiusDp: Int
        get() = prefs.getInt("about_card_radius_dp", 22).coerceIn(8, 32)
        set(value) = prefs.edit().putInt("about_card_radius_dp", value.coerceIn(8, 32)).apply()

    var playerUiOpacity: Int
        get() = prefs.getInt(KEY_PLAYER_UI_OPACITY, 88).coerceIn(10, 100)
        set(value) = prefs.edit().putInt(KEY_PLAYER_UI_OPACITY, value.coerceIn(10, 100)).apply()

    var popupMenuOpacity: Int
        get() = prefs.getInt(KEY_POPUP_MENU_OPACITY, 94).coerceIn(20, 100)
        set(value) = prefs.edit().putInt(KEY_POPUP_MENU_OPACITY, value.coerceIn(20, 100)).apply()

    var popupMenuBlur: Int
        get() = prefs.getInt(KEY_POPUP_MENU_BLUR, 75).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_POPUP_MENU_BLUR, value.coerceIn(0, 100)).apply()

    var playerLiquidGlassBlur: Boolean
        get() = prefs.getBoolean(KEY_PLAYER_LIQUID_GLASS_BLUR, true)
        set(value) = prefs.edit().putBoolean(KEY_PLAYER_LIQUID_GLASS_BLUR, value).apply()

    var playerLiquidGlassIntensityPct: Int
        get() = prefs.getInt("player_liquid_glass_intensity_pct", 75).coerceIn(0, 300)
        set(value) = prefs.edit().putInt("player_liquid_glass_intensity_pct", value.coerceIn(0, 300)).apply()

    var playerLiquidGlassBorderPct: Int
        get() = prefs.getInt("player_liquid_glass_border_pct", 60).coerceIn(0, 100)
        set(value) = prefs.edit().putInt("player_liquid_glass_border_pct", value.coerceIn(0, 100)).apply()

    var liquidGlassTabsEnabled: Boolean
        get() = prefs.getBoolean("liquid_glass_tabs_enabled", true)
        set(value) = prefs.edit().putBoolean("liquid_glass_tabs_enabled", value).apply()

    var playerTitleBarIconsHidden: Boolean
        get() = prefs.getBoolean("player_title_bar_icons_hidden", false)
        set(value) = prefs.edit().putBoolean("player_title_bar_icons_hidden", value).apply()

    // The Blur page always comes with glass cards and bars, so switching glass off also leaves that page.
    var aggressiveGlassBlur: Boolean
        get() = pageBgStyle == 4 || prefs.getBoolean(KEY_AGGRESSIVE_GLASS_BLUR, true)
        set(value) {
            if (!value && pageBgStyle == 4) pageBgStyle = 0
            prefs.edit().putBoolean(KEY_AGGRESSIVE_GLASS_BLUR, value).apply()
        }

    var showHiddenFolders: Boolean
        get() = prefs.getBoolean(KEY_SHOW_HIDDEN_FOLDERS, false)
        set(value) = prefs.edit().putBoolean(KEY_SHOW_HIDDEN_FOLDERS, value).apply()

    fun getHiddenFolderIds(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_FOLDERS, emptySet()) ?: emptySet()

    fun isFolderHidden(bucketId: String): Boolean = getHiddenFolderIds().contains(bucketId)

    fun setFolderHidden(bucketId: String, hidden: Boolean) {
        val next = getHiddenFolderIds().toMutableSet()
        if (hidden) next.add(bucketId) else next.remove(bucketId)
        prefs.edit().putStringSet(KEY_HIDDEN_FOLDERS, next).apply()
    }

    var lastPlayerBrightness: Float
        get() = prefs.getFloat(KEY_LAST_BRIGHTNESS, -1f)
        set(value) = prefs.edit().putFloat(KEY_LAST_BRIGHTNESS, value).apply()

    var lastPlayerVolumePct: Int
        get() = prefs.getInt(KEY_LAST_VOLUME_PCT, -1)
        set(value) = prefs.edit().putInt(KEY_LAST_VOLUME_PCT, value).apply()

    companion object {
        private const val KEY_DESIGN_STYLE = "design_style"
        private const val KEY_THEME_BRIGHTNESS = "theme_brightness"
        private const val KEY_ACCENT_PRESET = "accent_preset"
        private const val KEY_CUSTOM_ACCENT = "custom_accent_hex"
        private const val KEY_FOLDER_CARD_STYLE = "folder_card_style"
        private const val KEY_SHOW_VIDEO_PRO_META = "show_video_pro_meta"
        private const val KEY_PROFILE_NAME = "user_profile_name"
        private const val KEY_AVATAR_INDEX = "user_avatar_index"
        private const val KEY_AVATAR_URI = "user_avatar_uri"
        private const val KEY_FOLDER_SHAPE = "folder_shape"
        private const val KEY_FOLDER_SURFACE = "folder_surface_style"
        private const val KEY_FOLDER_BORDER = "folder_border_enabled"
        private const val KEY_BOTTOM_BAR_STYLE = "bottom_bar_style"
        private const val KEY_BOTTOM_BAR_BLUR = "bottom_bar_blur"
        private const val KEY_HOME_GRID_COLS = "home_grid_cols"
        private const val KEY_VIDEO_GRID_COLS = "video_grid_cols"
        private const val KEY_PROGRESS_THICKNESS = "progress_thickness_dp"
        private const val KEY_PLAYER_SEEK_WIDTH_PCT = "player_seek_width_pct"
        private const val KEY_PLAYER_TOP_WIDTH_PCT = "player_top_width_pct"
        private const val KEY_PLAYER_TOP_HEIGHT_DP = "player_top_height_dp"
        private const val KEY_PLAYER_BOTTOM_HEIGHT_DP = "player_bottom_height_dp"
        private const val KEY_PLAYER_UI_OPACITY = "player_ui_opacity"
        private const val KEY_POPUP_MENU_OPACITY = "popup_menu_opacity"
        private const val KEY_POPUP_MENU_BLUR = "popup_menu_blur"
        private const val KEY_PLAYER_LIQUID_GLASS_BLUR = "player_liquid_glass_blur"
        private const val KEY_AGGRESSIVE_GLASS_BLUR = "aggressive_glass_blur"
        private const val KEY_APP_FONT = "app_font_style"
        private const val KEY_APP_DPI_SCALE = "app_dpi_scale"
        private const val KEY_APP_DISPLAY_DENSITY_SCALE = "app_display_density_scale"
        private const val KEY_ICON_PACK = "icon_pack_style"
        private const val KEY_SYS_DARK_PITCH_BLACK = "sys_dark_pitch_black"
        private const val KEY_BOTTOM_BAR_BLUR_INTENSITY = "bottom_bar_blur_intensity"
        private const val KEY_BOTTOM_BAR_LIQUID_INTENSITY = "bottom_bar_liquid_intensity"
        private const val KEY_BOTTOM_BAR_CORNER_DP = "bottom_bar_corner_dp"
        private const val KEY_LOGO_PILL_STYLE = "logo_pill_style"
        private const val KEY_GLASS_3D_ENABLED = "glass_3d_enabled"
        private const val KEY_CINEMATIC_UI_ENABLED = "cinematic_ui_enabled"
        private const val KEY_BOTTOM_BAR_SURFACE = "bottom_bar_surface_style"
        private const val KEY_HIDDEN_FOLDERS = "hidden_folder_ids"
        private const val KEY_SHOW_HIDDEN_FOLDERS = "show_hidden_folders"
        private const val KEY_LAST_BRIGHTNESS = "last_player_brightness"
        private const val KEY_LAST_VOLUME_PCT = "last_player_volume_pct"
        private const val KEY_GRID_VIEW = "grid_view"
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_DECODER_MODE = "decoder_mode"
        private const val KEY_DOUBLE_TAP_SEC = "double_tap_sec"
        private const val KEY_AUTO_RESUME = "auto_resume"
        private const val KEY_BACKGROUND_PLAY = "background_play"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_GESTURES_ENABLED = "gestures_enabled"
        private const val KEY_SCREEN_MOVE_ENABLED = "screen_move_enabled"
        private const val KEY_FORCE_60FPS = "force_60fps_enabled"
        private const val KEY_SAVED_ASPECT_MODE = "saved_aspect_mode"
        private const val KEY_SAVED_VIDEO_ZOOM = "saved_video_zoom"
        private const val KEY_AUTO_CHECK_OTA = "auto_check_ota"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_LOUDNESS_BOOST = "loudness_boost"
        private const val KEY_DEFAULT_FILTER = "default_filter"
        private const val KEY_SUB_SIZE = "sub_size"
        private const val KEY_SUB_BOTTOM = "sub_bottom"
        private const val KEY_SUB_BG_ALPHA = "sub_bg_alpha"
        private const val KEY_SUB_COLOR = "sub_color"
        private const val KEY_SUB_BOLD = "sub_bold"
        private const val KEY_WATCHED_SET = "watched_uris"
        private const val KEY_LAST_URI = "last_uri"
        private const val KEY_LAST_TITLE = "last_title"
        private const val KEY_FAVORITES = "favorite_uris"
        private const val KEY_STREAMS = "recent_streams"
    }
}
