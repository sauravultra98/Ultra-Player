package com.sauravultra.ultramx.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.lifecycleScope
import com.sauravultra.ultramx.BuildConfig
import com.sauravultra.ultramx.R
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.AccentPreset
import com.sauravultra.ultramx.data.AppFontStyle
import com.sauravultra.ultramx.data.BottomBarStyle
import com.sauravultra.ultramx.data.DecoderMode
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.FolderShape
import com.sauravultra.ultramx.data.FolderSurfaceStyle
import com.sauravultra.ultramx.data.IconPackStyle
import com.sauravultra.ultramx.data.ThemeBrightness
import com.sauravultra.ultramx.databinding.ActivitySettingsBinding
import com.sauravultra.ultramx.theme.ColorPickerDialogHelper
import com.sauravultra.ultramx.theme.PageBackground
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private val prefs get() = UltraMxApp.instance.prefs
    private var activeTabIsTheming = true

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnSettingsBack.setOnClickListener { finish() }

        b.tabTheming.setOnClickListener {
            activeTabIsTheming = true
            refreshThemeUi()
        }
        b.tabPlaybackOta.setOnClickListener {
            activeTabIsTheming = false
            refreshThemeUi()
        }

        b.optMaterialDesign.setOnClickListener {
            prefs.designStyle = DesignStyle.MATERIAL_3
            refreshThemeUi()
        }
        b.optFluidDesign.setOnClickListener {
            prefs.designStyle = DesignStyle.COLOROS_17_FLUID
            refreshThemeUi()
        }
        b.optColorfulDesign.setOnClickListener {
            prefs.designStyle = DesignStyle.COLORFUL
            refreshThemeUi()
        }

        b.btnCustomColor.setOnClickListener {
            ColorPickerDialogHelper.showThemeColorDialog(this, prefs) {
                refreshThemeUi()
            }
        }

        b.switchSysDarkPitchBlack.isChecked = prefs.systemDarkPitchBlack
        b.switchSysDarkPitchBlack.setOnCheckedChangeListener { _, checked ->
            prefs.systemDarkPitchBlack = checked
            refreshThemeUi()
        }

        b.switchFolderBorder.isChecked = prefs.folderBorderEnabled
        b.switchFolderBorder.setOnCheckedChangeListener { _, checked ->
            prefs.folderBorderEnabled = checked
            updateLivePreview()
        }

        b.switchBottomBarBlur.isChecked = prefs.bottomBarBlurEnabled
        b.switchBottomBarBlur.setOnCheckedChangeListener { _, checked ->
            prefs.bottomBarBlurEnabled = checked
            updateLivePreview()
        }

        b.switchShowProMeta.isChecked = prefs.showVideoProMeta
        b.switchShowProMeta.setOnCheckedChangeListener { _, checked ->
            prefs.showVideoProMeta = checked
            updateLivePreview()
        }

        b.switchAutoResume.isChecked = prefs.autoResume
        b.switchAutoResume.setOnCheckedChangeListener { _, checked -> prefs.autoResume = checked }

        b.switchAutoPlayNext.isChecked = prefs.autoPlayNext
        b.switchAutoPlayNext.setOnCheckedChangeListener { _, checked -> prefs.autoPlayNext = checked }

        b.switchGestures.isChecked = prefs.gesturesEnabled
        b.switchGestures.setOnCheckedChangeListener { _, checked -> prefs.gesturesEnabled = checked }

        b.switchBackgroundPlay.isChecked = prefs.backgroundPlay
        b.switchBackgroundPlay.setOnCheckedChangeListener { _, checked -> prefs.backgroundPlay = checked }

        b.switchAutoOta.isChecked = prefs.autoCheckOta
        b.switchAutoOta.setOnCheckedChangeListener { _, checked -> prefs.autoCheckOta = checked }

        b.tvCurrentVersion.text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
        b.btnCheckOtaNow.setOnClickListener {
            OtaBottomSheet(this).show()
        }

        refreshThemeUi()
    }

    private fun refreshThemeUi() {
        val palette = ThemeEngine.resolvePalette(this, prefs)
        ThemeEngine.applyRootBackground(b.settingsRoot, palette)
        PageBackground.create(palette, prefs)?.let { b.settingsRoot.background = it }
        if (PageBackground.needsPhoto(prefs)) lifecycleScope.launch {
            if (PageBackground.loadPhoto(this@SettingsActivity, prefs)) refreshThemeUi()
        }

        b.btnSettingsBack.setColorFilter(palette.textPrimary)
        b.tvSettingsTitle.setTextColor(palette.textPrimary)

        b.themingTabContainer.visibility = if (activeTabIsTheming) View.VISIBLE else View.GONE
        b.playbackTabContainer.visibility = if (activeTabIsTheming) View.GONE else View.VISIBLE

        ThemeEngine.applyPillSurface(b.settingsTabBar, palette.surfaceElevated, palette.strokeColor, 999f)
        styleTabPill(b.tabTheming, activeTabIsTheming, palette)
        styleTabPill(b.tabPlaybackOta, !activeTabIsTheming, palette)

        listOf(
            b.cardLivePreview,
            b.cardThemeStudio,
            b.cardLayoutStudio,
            b.cardTypographyStudio,
            b.cardPlaybackPrefs,
            b.cardOta
        ).forEach {
            ThemeEngine.applyCardSurface(it, palette, clickableRipple = false)
        }

        listOf(
            b.tvPreviewHeader,
            b.tvThemeSectionTitle,
            b.tvBrightnessLabel,
            b.tvAccentLabel,
            b.tvFolderStyleLabel,
            b.tvFolderSurfaceLabel,
            b.tvHomeColumnsLabel,
            b.tvVideoColumnsLabel,
            b.tvIconPackLabel,
            b.tvBottomBarLabel,
            b.tvBottomBarSurfaceLabel,
            b.tvFontStyleLabel,
            b.tvDpiScaleLabel,
            b.tvPlaybackSectionTitle,
            b.tvDecoderLabel,
            b.tvDoubleTapLabel,
            b.tvOtaSectionTitle
        ).forEach { it.setTextColor(palette.textPrimary) }

        listOf(b.tvThemeSectionSub, b.tvCurrentVersion).forEach {
            it.setTextColor(palette.textSecondary)
        }
        b.btnCustomColor.setTextColor(palette.primary)

        listOf(
            b.switchSysDarkPitchBlack,
            b.switchFolderBorder,
            b.switchBottomBarBlur,
            b.switchShowProMeta,
            b.switchAutoResume,
            b.switchAutoPlayNext,
            b.switchGestures,
            b.switchBackgroundPlay,
            b.switchAutoOta
        ).forEach {
            it.setTextColor(palette.textPrimary)
            ThemeEngine.styleSwitch(it, palette)
        }

        b.switchSysDarkPitchBlack.isChecked = prefs.systemDarkPitchBlack
        b.switchFolderBorder.isChecked = prefs.folderBorderEnabled
        b.switchBottomBarBlur.isChecked = prefs.bottomBarBlurEnabled
        b.switchShowProMeta.isChecked = prefs.showVideoProMeta
        b.btnCheckOtaNow.setBackgroundColor(palette.primary)

        val style = prefs.designStyle
        styleDesignOption(b.optMaterialDesign, b.tvOptMaterialTitle, b.tvOptMaterialSub, style == DesignStyle.MATERIAL_3, palette)
        styleDesignOption(b.optFluidDesign, b.tvOptFluidTitle, b.tvOptFluidSub, style == DesignStyle.COLOROS_17_FLUID, palette)
        styleDesignOption(b.optColorfulDesign, b.tvOptColorfulTitle, b.tvOptColorfulSub, style == DesignStyle.COLORFUL, palette)

        buildBrightnessChips(palette)
        buildAccentChips(palette)
        buildFolderShapeChips(palette)
        buildFolderSurfaceChips(palette)
        buildHomeColumnChips(palette)
        buildVideoColumnChips(palette)
        buildIconPackChips(palette)
        buildBottomBarStyleChips(palette)
        buildBottomBarSurfaceChips(palette)
        buildBarIntensitiesSliders(palette)
        buildProgressAndPlayerSliders(palette)
        buildFontStyleChips(palette)
        buildDpiScaleChips(palette)
        buildDecoderChips(palette)
        buildDoubleTapChips(palette)

        updateLivePreview()
        ThemeEngine.applyFontRecursively(b.settingsRoot, prefs.appFontStyle)
    }

    private val previews by lazy {
        SettingPreviews(
            this, prefs,
            palette = { ThemeEngine.resolvePalette(this, prefs) },
            pageBackground = { PageBackground.create(ThemeEngine.resolvePalette(this, prefs), prefs) ?: b.settingsRoot.background?.constantState?.newDrawable(resources) },
            folders = { PreviewLibrary.folders },
            videos = { PreviewLibrary.videos }
        )
    }

    /** Fills each section's preview once, then redraws them after a change. */
    private fun updateLivePreview() {
        val max = (300 * resources.displayMetrics.density).toInt()
        val builders = listOf<Pair<android.widget.FrameLayout, () -> View>>(
            b.previewHome to { previews.home() },
            b.previewFolders to { previews.cards(forFolders = true, maxHeightPx = max) },
            b.previewVideos to { previews.cards(forFolders = false, maxHeightPx = max) },
            b.previewBar to { previews.home() },
            b.previewPlayer to { previews.player() },
            b.previewFont to { previews.FontPreview() }
        )
        builders.forEach { (box, build) ->
            if (box.childCount == 0) box.addView(LazyPreview(this, build), ClearLensKit.MATCH, ClearLensKit.WRAP)
            else (box.getChildAt(0) as LazyPreview).refresh()
        }
    }

    private fun styleTabPill(tab: TextView, selected: Boolean, palette: ThemePalette) {
        if (selected) {
            ThemeEngine.applyPillSurface(tab, palette.primary, palette.primary, 999f)
            tab.setTextColor(Color.WHITE)
        } else {
            tab.background = null
            tab.setTextColor(palette.textSecondary)
        }
    }

    private fun styleDesignOption(
        box: LinearLayout,
        title: TextView,
        sub: TextView,
        selected: Boolean,
        palette: ThemePalette
    ) {
        val fill = if (selected) palette.primaryContainer else palette.surfaceElevated
        val stroke = if (selected) palette.primary else palette.strokeColor
        ThemeEngine.applyPillSurface(box, fill, stroke, cornerDp = 18f, rippleTint = palette.primary)
        ThemeEngine.attachSpringTouch(box, palette.isFluid)
        title.setTextColor(if (selected) palette.primary else palette.textPrimary)
        sub.setTextColor(palette.textSecondary)
    }

    private fun buildBrightnessChips(palette: ThemePalette) {
        b.brightnessRow.removeAllViews()
        ThemeBrightness.entries.forEach { mode ->
            val selected = prefs.themeBrightness == mode
            val chip = makeOptionChip(mode.label, selected, palette) {
                prefs.themeBrightness = mode
                UltraMxApp.instance.applyNightMode(mode)
                refreshThemeUi()
            }
            b.brightnessRow.addView(chip)
        }
    }

    private fun buildAccentChips(palette: ThemePalette) {
        b.accentRow.removeAllViews()
        val d = resources.displayMetrics.density
        AccentPreset.entries.forEach { preset ->
            val selected = prefs.customAccentHex == 0 && prefs.accentPreset == preset
            val dot = TextView(this).apply {
                val size = (38 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (10 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = if (selected) "✓" else ""
                textSize = 14f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.primaryHex)
                    if (selected) {
                        setStroke((2.5f * d).toInt(), palette.textPrimary)
                    } else {
                        setStroke((1f * d).toInt(), ColorUtils.setAlphaComponent(Color.WHITE, 90))
                    }
                }
                setOnClickListener {
                    prefs.accentPreset = preset
                    prefs.customAccentHex = 0
                    refreshThemeUi()
                }
            }
            b.accentRow.addView(dot)
        }
    }

    private fun buildFolderShapeChips(palette: ThemePalette) {
        b.folderShapeRow.removeAllViews()
        FolderShape.entries.forEach { shape ->
            val selected = prefs.folderShape == shape
            val chip = makeOptionChip(shape.label, selected, palette, matchWeight = true) {
                prefs.folderShape = shape
                refreshThemeUi()
            }
            b.folderShapeRow.addView(chip)
        }
    }

    private fun buildFolderSurfaceChips(palette: ThemePalette) {
        b.folderSurfaceRow.removeAllViews()
        FolderSurfaceStyle.entries.forEach { surface ->
            val selected = prefs.folderSurfaceStyle == surface
            val chip = makeOptionChip(surface.label, selected, palette, matchWeight = true) {
                prefs.folderSurfaceStyle = surface
                refreshThemeUi()
            }
            b.folderSurfaceRow.addView(chip)
        }
    }

    private fun buildHomeColumnChips(palette: ThemePalette) {
        b.homeColumnsRow.removeAllViews()
        listOf(1 to "1 Col", 2 to "2 Col", 3 to "3 Col").forEach { (cols, label) ->
            val selected = prefs.homeGridColumns == cols
            val chip = makeOptionChip(label, selected, palette, matchWeight = true) {
                prefs.homeGridColumns = cols
                buildHomeColumnChips(palette)
                updateLivePreview()
            }
            b.homeColumnsRow.addView(chip)
        }
    }

    private fun buildVideoColumnChips(palette: ThemePalette) {
        b.videoColumnsRow.removeAllViews()
        listOf(1 to "1 Col", 2 to "2 Col", 3 to "3 Col").forEach { (cols, label) ->
            val selected = prefs.videoGridColumns == cols
            val chip = makeOptionChip(label, selected, palette, matchWeight = true) {
                prefs.videoGridColumns = cols
                prefs.isGridView = cols > 1
                buildVideoColumnChips(palette)
                updateLivePreview()
            }
            b.videoColumnsRow.addView(chip)
        }
    }

    private fun buildIconPackChips(palette: ThemePalette) {
        b.iconPackRow.removeAllViews()
        IconPackStyle.entries.forEach { pack ->
            val selected = prefs.iconPackStyle == pack
            val chip = makeOptionChip(pack.label, selected, palette) {
                prefs.iconPackStyle = pack
                refreshThemeUi()
            }
            b.iconPackRow.addView(chip)
        }
    }

    private fun buildBottomBarStyleChips(palette: ThemePalette) {
        b.bottomBarStyleRow.removeAllViews()
        BottomBarStyle.entries.forEach { style ->
            val selected = prefs.bottomBarStyle == style
            val chip = makeOptionChip(style.label, selected, palette, matchWeight = true) {
                prefs.bottomBarStyle = style
                buildBottomBarStyleChips(palette)
                updateLivePreview()
            }
            b.bottomBarStyleRow.addView(chip)
        }
    }

    private fun buildBottomBarSurfaceChips(palette: ThemePalette) {
        b.bottomBarSurfaceRow.removeAllViews()
        FolderSurfaceStyle.entries.forEach { surface ->
            val selected = prefs.bottomBarSurfaceStyle == surface
            val chip = makeOptionChip(surface.label, selected, palette, matchWeight = true) {
                prefs.bottomBarSurfaceStyle = surface
                buildBottomBarSurfaceChips(palette)
                updateLivePreview()
            }
            b.bottomBarSurfaceRow.addView(chip)
        }
    }

    private fun buildBarIntensitiesSliders(palette: ThemePalette) {
        // The Clear Lens bar has one glass surface of its own, so these only apply to the original look.
        val original = if (prefs.clearLensEnabled) View.GONE else View.VISIBLE
        listOf(b.tvBottomBarSurfaceLabel, b.bottomBarSurfaceRow, b.switchBottomBarBlur, b.barIntensitiesContainer)
            .forEach { it.visibility = original }
        b.barIntensitiesContainer.removeAllViews()
        addSeekSlider(b.barIntensitiesContainer, palette, "Bottom Bar Blur Intensity", 0, 100, prefs.bottomBarBlurIntensity, "%") {
            prefs.bottomBarBlurIntensity = it
            updateLivePreview()
        }
        addSeekSlider(b.barIntensitiesContainer, palette, "Bottom Bar Liquid Intensity", 0, 100, prefs.bottomBarLiquidIntensity, "%") {
            prefs.bottomBarLiquidIntensity = it
            updateLivePreview()
        }
    }

    private fun buildProgressAndPlayerSliders(palette: ThemePalette) {
        b.progressAndPlayerSlidersContainer.removeAllViews()
        addSeekSlider(b.progressAndPlayerSlidersContainer, palette, "Global Progress Bar Thickness", 4, 14, prefs.progressThicknessDp, "dp") {
            prefs.progressThicknessDp = it
            updateLivePreview()
        }
        // The player keeps its title and seek bars the same size, as its own bar popup does.
        addSeekSlider(b.progressAndPlayerSlidersContainer, palette, "Player Bars Width", 50, 100, prefs.playerSeekWidthPct, "%") {
            prefs.playerSeekWidthPct = it
            prefs.playerTopBarWidthPct = it
            updateLivePreview()
        }
        addSeekSlider(b.progressAndPlayerSlidersContainer, palette, "Player Bars Height", 56, 120, prefs.playerBottomBarHeightDp, "dp") {
            prefs.playerBottomBarHeightDp = it
            prefs.playerTopBarHeightDp = it
            updateLivePreview()
        }
    }

    private fun addSeekSlider(
        parent: LinearLayout,
        palette: ThemePalette,
        label: String,
        minVal: Int,
        maxVal: Int,
        currentVal: Int,
        unit: String,
        onPreview: ((Int) -> Unit)? = null,
        onCommit: (Int) -> Unit
    ) {
        val d = resources.displayMetrics.density
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * d).toInt(), 0, (2 * d).toInt())
        }
        val tvLabel = TextView(this).apply {
            text = label
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvVal = TextView(this).apply {
            text = "$currentVal$unit"
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.primary)
        }
        headerRow.addView(tvLabel)
        headerRow.addView(tvVal)
        parent.addView(headerRow)

        parent.addView(SeekBar(this).apply {
            max = (maxVal - minVal).coerceAtLeast(1)
            progress = (currentVal - minVal).coerceIn(0, max)
            ThemeEngine.styleThemedSeekBar(this, palette)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    tvVal.text = "${minVal + p}$unit"
                    if (fromUser) (onPreview ?: onCommit)(minVal + p)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    onCommit(minVal + (s?.progress ?: 0))
                }
            })
        })
    }

    private fun buildFontStyleChips(palette: ThemePalette) {
        b.fontStyleRow.removeAllViews()
        AppFontStyle.entries.forEach { font ->
            val selected = prefs.appFontStyle == font
            val chip = makeOptionChip(font.label, selected, palette) {
                prefs.appFontStyle = font
                refreshThemeUi()
            }
            b.fontStyleRow.addView(chip)
        }
    }

    private fun fontPreview() = (b.previewFont.getChildAt(0) as? LazyPreview)?.content as? SettingPreviews.FontPreview

    private fun buildDpiScaleChips(palette: ThemePalette) {
        b.dpiScaleRow.removeAllViews()
        b.dpiScaleRow.orientation = LinearLayout.VERTICAL
        val currentFontPct = (prefs.appDpiScale * 100).toInt().coerceIn(30, 130)
        addSeekSlider(b.dpiScaleRow, palette, "Font Size Scale (30% – 130%)", 30, 130, currentFontPct, "%", onPreview = { fontPreview()?.show(font = it) }) { pct ->
            prefs.appDpiScale = pct / 100f
            recreate()
        }
        val currentDisplayPct = (prefs.appDisplayDensityScale * 100).toInt().coerceIn(50, 130)
        addSeekSlider(b.dpiScaleRow, palette, "Display Size / Element DPI (50% – 130%)", 50, 130, currentDisplayPct, "%", onPreview = { fontPreview()?.show(display = it) }) { pct ->
            prefs.appDisplayDensityScale = pct / 100f
            recreate()
        }
    }

    private fun buildDecoderChips(palette: ThemePalette) {
        b.decoderRow.removeAllViews()
        DecoderMode.entries.forEach { mode ->
            val selected = prefs.decoderMode == mode
            val chip = makeOptionChip(mode.badge, selected, palette, matchWeight = true) {
                prefs.decoderMode = mode
                buildDecoderChips(palette)
            }
            b.decoderRow.addView(chip)
        }
    }

    private fun buildDoubleTapChips(palette: ThemePalette) {
        b.doubleTapRow.removeAllViews()
        listOf(5, 10, 15, 20, 30, 60).forEach { sec ->
            val selected = prefs.doubleTapSeekSec == sec
            val chip = makeOptionChip("${sec}s", selected, palette, matchWeight = true) {
                prefs.doubleTapSeekSec = sec
                buildDoubleTapChips(palette)
            }
            b.doubleTapRow.addView(chip)
        }
    }

    private fun makeOptionChip(
        label: String,
        selected: Boolean,
        palette: ThemePalette,
        customColor: Int? = null,
        matchWeight: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding((12 * d).toInt(), (8 * d).toInt(), (12 * d).toInt(), (8 * d).toInt())
            val params = if (matchWeight) {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            params.marginEnd = (8 * d).toInt()
            layoutParams = params

            val activeColor = customColor ?: palette.primary
            val fill = if (selected) activeColor else ColorUtils.setAlphaComponent(palette.surfaceElevated, 230)
            val stroke = if (selected) activeColor else palette.strokeColor
            ThemeEngine.applyPillSurface(this, fill, stroke, cornerDp = 999f, rippleTint = activeColor)
            ThemeEngine.attachSpringTouch(this, palette.isFluid)
            setTextColor(if (selected) Color.WHITE else palette.textPrimary)
            setOnClickListener { onClick() }
        }
    }
}
