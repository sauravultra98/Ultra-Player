package com.sauravultra.ultramx.theme

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.sauravultra.ultramx.data.AccentPreset
import com.sauravultra.ultramx.data.AppFontStyle
import com.sauravultra.ultramx.data.BottomBarStyle
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.FolderShape
import com.sauravultra.ultramx.data.FolderSurfaceStyle
import com.sauravultra.ultramx.data.IconPackStyle
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.ThemeBrightness

data class ThemePalette(
    val designStyle: DesignStyle,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val accent: AccentPreset,
    val background: Int,
    val backgroundAccentTop: Int,
    val surface: Int,
    val surfaceElevated: Int,
    val surfaceGlass: Int,
    val strokeColor: Int,
    val primary: Int,
    val secondary: Int,
    val primaryContainer: Int,
    val onPrimary: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val cornerRadiusDp: Float
) {
    val isFluid: Boolean get() = designStyle == DesignStyle.COLOROS_17_FLUID
}

object ThemeEngine {

    fun resolvePalette(context: Context, prefs: PreferencesManager): ThemePalette {
        val style = prefs.designStyle
        val brightness = prefs.themeBrightness
        val accent = prefs.accentPreset
        val customHex = prefs.customAccentHex

        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val isDark = when (brightness) {
            ThemeBrightness.SYSTEM -> systemDark
            ThemeBrightness.LIGHT -> false
            ThemeBrightness.DARK, ThemeBrightness.AMOLED -> true
        }
        val isAmoled = brightness == ThemeBrightness.AMOLED ||
            (brightness == ThemeBrightness.SYSTEM && isDark && prefs.systemDarkPitchBlack)

        val primary = if (customHex != 0) customHex else accent.primaryHex
        val secondary = if (customHex != 0) {
            ColorUtils.blendARGB(customHex, Color.WHITE, 0.28f)
        } else {
            accent.secondaryHex
        }
        val primaryContainer = if (customHex != 0) {
            if (isDark) ColorUtils.blendARGB(customHex, Color.BLACK, 0.65f)
            else ColorUtils.blendARGB(customHex, Color.WHITE, 0.80f)
        } else {
            if (isDark) accent.containerDarkHex else accent.containerLightHex
        }

        val bg = when {
            isAmoled -> Color.BLACK
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#0D1017")
            isDark -> Color.parseColor("#121214")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#F4F6FA")
            else -> Color.parseColor("#F5F5F7")
        }

        val bgTop = if (style == DesignStyle.COLOROS_17_FLUID) {
            ColorUtils.blendARGB(bg, primary, if (isDark) 0.16f else 0.10f)
        } else {
            bg
        }

        val surface = when {
            isAmoled -> Color.parseColor("#0D1017")
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#181D26")
            isDark -> Color.parseColor("#1C1C1F")
            else -> Color.parseColor("#FFFFFF")
        }

        val surfaceElevated = when {
            isAmoled -> Color.parseColor("#151A24")
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#202734")
            isDark -> Color.parseColor("#26262A")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#F8FAFC")
            else -> Color.parseColor("#EEEEF2")
        }

        val surfaceGlass = if (isDark) {
            ColorUtils.setAlphaComponent(surfaceElevated, if (style == DesignStyle.COLOROS_17_FLUID) 214 else 206)
        } else {
            ColorUtils.setAlphaComponent(Color.WHITE, if (style == DesignStyle.COLOROS_17_FLUID) 226 else 218)
        }

        val strokeColor = if (style == DesignStyle.COLOROS_17_FLUID) {
            if (isDark) Color.parseColor("#45FFFFFF") else Color.parseColor("#380F172A")
        } else {
            if (isDark) Color.parseColor("#30FFFFFF") else Color.parseColor("#280F172A")
        }

        val textPrimary = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val textSecondary = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val cornerDp = if (style == DesignStyle.COLOROS_17_FLUID) 24f else 16f

        return ThemePalette(
            designStyle = style,
            isDark = isDark,
            isAmoled = isAmoled,
            accent = accent,
            background = bg,
            backgroundAccentTop = bgTop,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceGlass = surfaceGlass,
            strokeColor = strokeColor,
            primary = primary,
            secondary = secondary,
            primaryContainer = primaryContainer,
            onPrimary = Color.WHITE,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            cornerRadiusDp = cornerDp
        )
    }

    fun applyRootBackground(view: View, palette: ThemePalette) {
        if (palette.isFluid) {
            view.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.backgroundAccentTop, palette.background, palette.background)
            )
        } else {
            view.setBackgroundColor(palette.background)
        }
    }

    fun applyDualToneGlassHeader(
        view: View,
        palette: ThemePalette,
        enabled: Boolean,
        window: android.view.Window? = null,
        topInsetPx: Int = 0,
        blurIntensity: Int = 60,
        liquidIntensity: Int = 55
    ) {
        val d = view.resources.displayMetrics.density
        if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !palette.isDark
        }

        val hPad = (16 * d).toInt()
        if (!enabled) {
            view.background = null
            view.setPadding(hPad, topInsetPx + (8 * d).toInt(), hPad, (8 * d).toInt())
            view.elevation = 0f
            @Suppress("DEPRECATION")
            window?.statusBarColor = palette.background
            return
        }

        val liq = (liquidIntensity.coerceIn(0, 100) / 100f)
        val blurAlpha = (232 - (blurIntensity.coerceIn(0, 100) * 0.90f)).toInt().coerceIn(135, 236)

        val baseToneA: Int
        val baseToneB: Int
        val stroke: Int
        if (palette.isDark) {
            val blendA = when (palette.designStyle) {
                DesignStyle.COLORFUL -> 0.44f + (0.22f * liq)
                DesignStyle.COLOROS_17_FLUID -> 0.34f + (0.18f * liq)
                DesignStyle.MATERIAL_3 -> 0.24f + (0.14f * liq)
            }
            val blendB = when (palette.designStyle) {
                DesignStyle.COLORFUL -> 0.36f + (0.18f * liq)
                DesignStyle.COLOROS_17_FLUID -> 0.24f + (0.14f * liq)
                DesignStyle.MATERIAL_3 -> 0.16f + (0.10f * liq)
            }
            baseToneA = ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, blendA.coerceIn(0.1f, 0.75f))
            baseToneB = ColorUtils.blendARGB(palette.surface, palette.secondary, blendB.coerceIn(0.1f, 0.65f))
            stroke = ColorUtils.setAlphaComponent(palette.secondary, (70 + (110 * liq)).toInt().coerceIn(40, 210))
        } else {
            val blendA = when (palette.designStyle) {
                DesignStyle.COLORFUL -> 0.40f + (0.20f * liq)
                DesignStyle.COLOROS_17_FLUID -> 0.28f + (0.16f * liq)
                DesignStyle.MATERIAL_3 -> 0.20f + (0.12f * liq)
            }
            val blendB = when (palette.designStyle) {
                DesignStyle.COLORFUL -> 0.34f + (0.18f * liq)
                DesignStyle.COLOROS_17_FLUID -> 0.24f + (0.14f * liq)
                DesignStyle.MATERIAL_3 -> 0.14f + (0.10f * liq)
            }
            baseToneA = ColorUtils.blendARGB(palette.primaryContainer, palette.primary, blendA.coerceIn(0.1f, 0.7f))
            baseToneB = ColorUtils.blendARGB(Color.parseColor("#E2E8F0"), palette.secondary, blendB.coerceIn(0.1f, 0.6f))
            stroke = ColorUtils.setAlphaComponent(palette.primary, (65 + (100 * liq)).toInt().coerceIn(40, 200))
        }

        val toneA = ColorUtils.setAlphaComponent(baseToneA, blurAlpha)
        val toneB = ColorUtils.setAlphaComponent(baseToneB, blurAlpha)

        @Suppress("DEPRECATION")
        window?.statusBarColor = Color.TRANSPARENT

        val radiusPx = (if (palette.isFluid || palette.designStyle == DesignStyle.COLORFUL) 26f else 20f) * d
        val gradient = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(toneA, toneB)
        ).apply {
            cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, radiusPx, radiusPx, radiusPx, radiusPx)
            setStroke(((1.0f + liq * 0.8f) * d).toInt().coerceAtLeast(1), stroke)
        }
        view.background = gradient
        view.setPadding(hPad, topInsetPx + (10 * d).toInt(), hPad, (12 * d).toInt())
        view.elevation = if (palette.isFluid) 0f else 4f * d
    }

    fun frostedGradientDrawable(
        context: Context,
        palette: ThemePalette,
        cornerDp: Float,
        elevated: Boolean = false,
        showBorder: Boolean = true,
        opacityPct: Int? = null,
        forceGlass: Boolean = false
    ): GradientDrawable {
        val density = context.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val aggressive = forceGlass || runCatching { com.sauravultra.ultramx.UltraMxApp.instance.prefs.aggressiveGlassBlur }.getOrDefault(false)
        val topAlpha = if (opacityPct != null) {
            (225f * opacityPct.coerceIn(10, 100) / 100f).toInt().coerceIn(40, 225)
        } else if (aggressive) {
            if (palette.isDark) (if (elevated) 84 else 68) else (if (elevated) 118 else 96)
        } else if (palette.isDark) {
            if (elevated) 190 else 155
        } else {
            if (elevated) 216 else 192
        }
        val botAlpha = if (opacityPct != null) {
            (topAlpha - 18).coerceAtLeast(30)
        } else if (aggressive) {
            (topAlpha - 22).coerceAtLeast(44)
        } else if (palette.isDark) {
            if (elevated) 165 else 132
        } else {
            if (elevated) 194 else 170
        }
        val topColor = if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.parseColor(if (aggressive) "#242632" else "#18181C"), topAlpha)
        } else {
            ColorUtils.setAlphaComponent(Color.parseColor("#FFFFFF"), topAlpha)
        }
        val bottomColor = if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.parseColor(if (aggressive) "#12131A" else "#101014"), botAlpha)
        } else {
            ColorUtils.setAlphaComponent(Color.parseColor("#EEF2F8"), botAlpha)
        }
        val borderStrokeColor = if (palette.isDark) {
            ColorUtils.setAlphaComponent(Color.WHITE, if (aggressive) 58 else 72)
        } else {
            ColorUtils.setAlphaComponent(Color.WHITE, if (aggressive) 145 else 185)
        }
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topColor, bottomColor)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            if (showBorder) {
                setStroke(1, borderStrokeColor)
            }
        }
    }

    fun applyCardSurface(
        view: View,
        palette: ThemePalette,
        cornerDp: Float = palette.cornerRadiusDp,
        elevated: Boolean = false,
        clickableRipple: Boolean = true,
        showBorder: Boolean = true,
        forceGlass: Boolean = false
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val aggressive = forceGlass || runCatching { com.sauravultra.ultramx.UltraMxApp.instance.prefs.aggressiveGlassBlur }.getOrDefault(false)
        val clearLens = runCatching { com.sauravultra.ultramx.UltraMxApp.instance.prefs.clearLensEnabled }.getOrDefault(false)
        val bgDrawable = if (clearLens) {
            ClearLensCardDrawable(radiusPx, density, palette.isDark)
        } else if (palette.isFluid || aggressive) {
            frostedGradientDrawable(view.context, palette, cornerDp, elevated, showBorder, forceGlass = forceGlass)
        } else {
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(if (elevated) palette.surfaceElevated else palette.surface)
                if (showBorder) {
                    val strokePx = (1.0f * density).toInt().coerceAtLeast(1)
                    setStroke(strokePx, palette.strokeColor)
                }
            }
        }

        if (clickableRipple) {
            val rippleColor = ColorUtils.setAlphaComponent(palette.primary, 40)
            val mask = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.WHITE)
            }
            view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), bgDrawable, mask)
        } else {
            view.background = bgDrawable
        }

        view.elevation = if (aggressive || clearLens) {
            0f
        } else if (palette.isDark) {
            if (elevated) 8f * density else 3f * density
        } else {
            if (elevated) 2f * density else 1f * density
        }
    }

    fun applyPillSurface(
        view: View,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Float = 999f,
        rippleTint: Int = Color.WHITE
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val alpha = Color.alpha(fillColor)
        val isTranslucent = alpha < 120
        val isLightFill = !isTranslucent && ColorUtils.calculateLuminance(fillColor) > 0.45
        val bgDrawable = if (isTranslucent) {
            val topAlpha = (alpha + 24).coerceAtMost(255)
            val botAlpha = (alpha - 10).coerceAtLeast(8)
            GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(fillColor, topAlpha),
                    ColorUtils.setAlphaComponent(fillColor, botAlpha)
                )
            )
        } else {
            val topColor = if (isLightFill) {
                ColorUtils.blendARGB(fillColor, Color.WHITE, 0.72f)
            } else {
                ColorUtils.blendARGB(fillColor, Color.WHITE, 0.14f)
            }
            val botColor = if (isLightFill) {
                ColorUtils.blendARGB(fillColor, Color.parseColor("#E8EEF6"), 0.25f)
            } else {
                ColorUtils.blendARGB(fillColor, Color.BLACK, 0.16f)
            }
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(topColor, fillColor, botColor)
            )
        }.apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setStroke((1.1f * density).toInt().coerceAtLeast(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }
        view.background = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(rippleTint, 50)),
            bgDrawable,
            mask
        )
        view.elevation = if (isTranslucent) 0f else if (isLightFill) 1.5f * density else 5f * density
        view.clipToOutline = true
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringTouch(view: View, enabled: Boolean) {
        if (!enabled) {
            view.setOnTouchListener(null)
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        val baseElevation = view.elevation
        val glowBoost = 8f * view.resources.displayMetrics.density
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val glowColor = ColorUtils.setAlphaComponent(
                resolvePalette(view.context, com.sauravultra.ultramx.data.PreferencesManager(view.context)).primary, 180
            )
            view.outlineAmbientShadowColor = glowColor
            view.outlineSpotShadowColor = glowColor
        }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.elevation = baseElevation + glowBoost
                    v.alpha = 0.92f
                    animateScale(v, 0.96f, SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_NO_BOUNCY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.elevation = baseElevation
                    v.alpha = 1.0f
                    animateScale(v, 1.0f, SpringForce.STIFFNESS_LOW, SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
                }
            }
            false
        }
    }

    private fun animateScale(view: View, target: Float, stiffness: Float, damping: Float) {
        SpringAnimation(view, DynamicAnimation.SCALE_X, target).apply {
            spring.stiffness = stiffness
            spring.dampingRatio = damping
            start()
        }
        SpringAnimation(view, DynamicAnimation.SCALE_Y, target).apply {
            spring.stiffness = stiffness
            spring.dampingRatio = damping
            start()
        }
    }

    fun showStyledDialog(
        context: Context,
        palette: ThemePalette,
        title: String,
        bodyView: View,
        positiveText: String = "Done",
        onPositive: (() -> Unit)? = null,
        neutralText: String? = null,
        onNeutral: (() -> Unit)? = null,
        negativeText: String? = null
    ): androidx.appcompat.app.AlertDialog {
        val d = context.resources.displayMetrics.density
        val container = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
        }
        val prefs = com.sauravultra.ultramx.data.PreferencesManager(context)
        if (palette.isFluid) {
            container.background = frostedGradientDrawable(context, palette, 24f, elevated = true, opacityPct = prefs.popupMenuOpacity)
            container.clipToOutline = true
        } else {
            applyCardSurface(container, palette, cornerDp = 24f, elevated = true, clickableRipple = false)
        }

        val titleTv = android.widget.TextView(context).apply {
            text = title
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        container.addView(titleTv)

        val scroll = android.widget.ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { weight = 1f }
            addView(bodyView)
        }
        container.addView(scroll)

        val btnRow = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, (14 * d).toInt(), 0, 0)
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
            .setView(container)
            .create()

        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val lp = attributes
            lp.dimAmount = if (palette.isDark) 0.48f else 0.34f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && prefs.popupMenuBlur > 0) {
                addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                lp.blurBehindRadius = (prefs.popupMenuBlur * 0.64f).toInt().coerceIn(28, 64)
            }
            attributes = lp
        }

        fun addActionBtn(label: String, isPrimary: Boolean, onClick: () -> Unit) {
            val btn = android.widget.TextView(context).apply {
                text = label
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = android.view.Gravity.CENTER
                setPadding((16 * d).toInt(), (9 * d).toInt(), (16 * d).toInt(), (9 * d).toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * d).toInt() }
                if (isPrimary) {
                    setTextColor(Color.WHITE)
                    applyPillSurface(this, palette.primary, palette.primary, 999f)
                } else {
                    setTextColor(palette.primary)
                    applyPillSurface(
                        this,
                        ColorUtils.setAlphaComponent(palette.primary, 28),
                        ColorUtils.setAlphaComponent(palette.primary, 70),
                        999f,
                        palette.primary
                    )
                }
                setOnClickListener { onClick() }
            }
            btnRow.addView(btn)
        }

        if (negativeText != null) {
            addActionBtn(negativeText, false) { dialog.dismiss() }
        }
        if (neutralText != null) {
            addActionBtn(neutralText, false) {
                dialog.dismiss()
                onNeutral?.invoke()
            }
        }
        addActionBtn(positiveText, true) {
            onPositive?.invoke()
            dialog.dismiss()
        }

        container.addView(btnRow)
        dialog.show()
        return dialog
    }

    fun applyFolderCardAppearance(
        view: View,
        palette: ThemePalette,
        shape: FolderShape,
        surface: FolderSurfaceStyle,
        showBorder: Boolean,
        customTint: Int? = null,
        clickableRipple: Boolean = true
    ) {
        val d = view.resources.displayMetrics.density
        val cornerDp = when (shape) {
            FolderShape.SQUIRCLE -> 18f
            FolderShape.ROUND -> 36f
            FolderShape.SQUARE -> 2f
        }
        val radiusPx = cornerDp * d
        val baseColor = customTint ?: palette.surface

        val bgDrawable = when (surface) {
            FolderSurfaceStyle.SOLID -> GradientDrawable().apply {
                this.shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(
                    if (customTint != null) {
                        ColorUtils.blendARGB(palette.surface, customTint, if (palette.isDark) 0.24f else 0.16f)
                    } else {
                        baseColor
                    }
                )
                if (showBorder) {
                    val strokeColor = customTint?.let { ColorUtils.setAlphaComponent(it, 130) } ?: palette.strokeColor
                    setStroke((1.1f * d).toInt().coerceAtLeast(1), strokeColor)
                }
            }
            FolderSurfaceStyle.GLASS -> {
                val top = ColorUtils.setAlphaComponent(
                    customTint?.let { ColorUtils.blendARGB(palette.surfaceElevated, it, 0.24f) }
                        ?: if (palette.isDark) palette.surfaceElevated else Color.WHITE,
                    224
                )
                val bottom = ColorUtils.setAlphaComponent(
                    customTint?.let { ColorUtils.blendARGB(palette.surface, it, 0.14f) }
                        ?: if (palette.isDark) palette.surface else Color.parseColor("#EFF4FA"),
                    196
                )
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
                    cornerRadius = radiusPx
                    if (showBorder) {
                        val stroke = customTint?.let { ColorUtils.setAlphaComponent(it, 150) } ?: palette.strokeColor
                        setStroke((1.1f * d).toInt().coerceAtLeast(1), stroke)
                    }
                }
            }
            FolderSurfaceStyle.NEUMORPH -> {
                val hi = if (palette.isDark) {
                    ColorUtils.blendARGB(palette.surfaceElevated, customTint ?: Color.WHITE, 0.10f)
                } else {
                    ColorUtils.blendARGB(Color.WHITE, customTint ?: palette.primaryContainer, 0.14f)
                }
                val lo = if (palette.isDark) {
                    ColorUtils.blendARGB(palette.background, customTint ?: palette.surface, 0.25f)
                } else {
                    ColorUtils.blendARGB(Color.parseColor("#DDE4EE"), customTint ?: palette.surface, 0.35f)
                }
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hi, lo)).apply {
                    cornerRadius = radiusPx
                    if (showBorder) {
                        val stroke = if (palette.isDark) ColorUtils.setAlphaComponent(Color.WHITE, 38)
                        else ColorUtils.setAlphaComponent(Color.WHITE, 190)
                        setStroke((1.4f * d).toInt().coerceAtLeast(1), stroke)
                    }
                }
            }
        }

        if (clickableRipple) {
            val rippleColor = ColorUtils.setAlphaComponent(customTint ?: palette.primary, 42)
            val mask = GradientDrawable().apply {
                this.shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.WHITE)
            }
            view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), bgDrawable, mask)
        } else {
            view.background = bgDrawable
        }

        view.elevation = when (surface) {
            FolderSurfaceStyle.NEUMORPH -> 7f * d
            FolderSurfaceStyle.GLASS -> 1f * d
            FolderSurfaceStyle.SOLID -> if (palette.isFluid) 0f else 2f * d
        }
    }

    fun applyBottomBarStyle(
        bar: View,
        palette: ThemePalette,
        style: BottomBarStyle,
        blurEnabled: Boolean,
        bottomInsetPx: Int = 0,
        surfaceStyle: FolderSurfaceStyle = FolderSurfaceStyle.GLASS,
        blurIntensity: Int = 70,
        liquidIntensity: Int = 50,
        cornerDp: Int = 30
    ) {
        val d = bar.resources.displayMetrics.density
        val lp = bar.layoutParams as? ViewGroup.MarginLayoutParams
        val liq = (liquidIntensity.coerceIn(0, 100) / 100f)
        val alpha = if (blurEnabled) {
            (226 - (blurIntensity.coerceIn(0, 100) * 1.05f)).toInt().coerceIn(115, 226)
        } else {
            255
        }
        val radiusPx = if (style == BottomBarStyle.FLOATING_PILL) cornerDp * d else (cornerDp * 0.5f) * d

        if (style == BottomBarStyle.FLOATING_PILL) {
            lp?.setMargins((14 * d).toInt(), 0, (14 * d).toInt(), (10 * d).toInt() + bottomInsetPx)
            bar.layoutParams = lp
            bar.setPadding((6 * d).toInt(), (4 * d).toInt(), (6 * d).toInt(), (4 * d).toInt())
        } else {
            lp?.setMargins(0, 0, 0, 0)
            bar.layoutParams = lp
            bar.setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt() + bottomInsetPx)
        }

        bar.background = when (surfaceStyle) {
            FolderSurfaceStyle.SOLID -> GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(ColorUtils.setAlphaComponent(palette.surfaceElevated, alpha))
                setStroke((1.0f * d).toInt().coerceAtLeast(1), palette.strokeColor)
            }
            FolderSurfaceStyle.GLASS -> {
                val top = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, 0.08f + 0.16f * liq),
                    alpha
                )
                val bottom = ColorUtils.setAlphaComponent(
                    ColorUtils.blendARGB(palette.surface, palette.secondary, 0.04f + 0.10f * liq),
                    alpha
                )
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
                    cornerRadius = radiusPx
                    val stroke = ColorUtils.setAlphaComponent(
                        if (palette.isDark) Color.WHITE else palette.primary,
                        (48 + 90 * liq).toInt().coerceIn(30, 180)
                    )
                    setStroke(((1.0f + 0.6f * liq) * d).toInt().coerceAtLeast(1), stroke)
                }
            }
            FolderSurfaceStyle.NEUMORPH -> {
                val hi = ColorUtils.setAlphaComponent(
                    if (palette.isDark) ColorUtils.blendARGB(palette.surfaceElevated, Color.WHITE, 0.08f)
                    else Color.WHITE,
                    alpha
                )
                val lo = ColorUtils.setAlphaComponent(
                    if (palette.isDark) palette.background else Color.parseColor("#DDE4EE"),
                    alpha
                )
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(hi, lo)).apply {
                    cornerRadius = radiusPx
                    setStroke((1.3f * d).toInt().coerceAtLeast(1), palette.strokeColor)
                }
            }
        }

        bar.elevation = when (surfaceStyle) {
            FolderSurfaceStyle.NEUMORPH -> 10f * d
            FolderSurfaceStyle.GLASS -> 6f * d
            FolderSurfaceStyle.SOLID -> 8f * d
        }
    }

    fun applyIconBadgeShape(
        badge: View,
        icon: ImageView,
        shape: FolderShape,
        pack: IconPackStyle,
        accentColor: Int,
        showBorder: Boolean
    ) {
        val d = badge.resources.displayMetrics.density
        val cornerPx = when (shape) {
            FolderShape.SQUARE -> 4f * d
            FolderShape.SQUIRCLE -> 14f * d
            FolderShape.ROUND -> 999f * d
        }
        val fillAlpha = when (pack) {
            IconPackStyle.MATERIAL -> 38
            IconPackStyle.PLUMPY -> 74
            IconPackStyle.PUI -> 26
            IconPackStyle.OUTLINED -> 0
        }
        val strokeAlpha = when (pack) {
            IconPackStyle.MATERIAL -> 95
            IconPackStyle.PLUMPY -> 150
            IconPackStyle.PUI -> 185
            IconPackStyle.OUTLINED -> 210
        }
        val strokeDp = when (pack) {
            IconPackStyle.MATERIAL -> 1.0f
            IconPackStyle.PLUMPY -> 1.5f
            IconPackStyle.PUI -> 1.2f
            IconPackStyle.OUTLINED -> 1.8f
        }
        badge.background = GradientDrawable().apply {
            this.shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerPx
            setColor(ColorUtils.setAlphaComponent(accentColor, fillAlpha))
            if (showBorder || pack == IconPackStyle.OUTLINED || pack == IconPackStyle.PUI) {
                setStroke((strokeDp * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(accentColor, strokeAlpha))
            }
        }
        applyIconPackToBarIcon(icon, pack)
    }

    fun applyIconPackToBarIcon(icon: ImageView, pack: IconPackStyle) {
        val scale = when (pack) {
            IconPackStyle.MATERIAL -> 1.0f
            IconPackStyle.PLUMPY -> 1.15f
            IconPackStyle.PUI -> 0.92f
            IconPackStyle.OUTLINED -> 0.96f
        }
        icon.scaleX = scale
        icon.scaleY = scale
        icon.alpha = if (pack == IconPackStyle.OUTLINED) 0.86f else 1.0f
    }

    fun applyFontRecursively(root: View, fontStyle: AppFontStyle) {
        val baseTypeface = when (fontStyle) {
            AppFontStyle.DEFAULT -> Typeface.DEFAULT
            AppFontStyle.SANS_MEDIUM -> Typeface.SANS_SERIF
            AppFontStyle.SERIF -> Typeface.SERIF
            AppFontStyle.MONOSPACE -> Typeface.MONOSPACE
        }
        fun walk(v: View) {
            if (v is TextView) {
                val style = v.typeface?.style ?: Typeface.NORMAL
                v.setTypeface(baseTypeface, style)
            } else if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    walk(v.getChildAt(i))
                }
            }
        }
        walk(root)
    }

    fun createProgressDrawable(
        density: Float,
        thicknessDp: Int,
        primaryColor: Int,
        trackColor: Int
    ): LayerDrawable {
        val radiusPx = (thicknessDp * density) / 2f
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(trackColor)
        }
        val fg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(primaryColor)
        }
        val scaledFg = android.graphics.drawable.ScaleDrawable(fg, Gravity.START, 1f, -1f)
        val heightPx = (thicknessDp.coerceIn(2, 16) * density).toInt().coerceAtLeast(3)
        return LayerDrawable(arrayOf(bg, scaledFg)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
            setLayerHeight(0, heightPx)
            setLayerHeight(1, heightPx)
            setLayerGravity(0, Gravity.CENTER_VERTICAL)
            setLayerGravity(1, Gravity.CENTER_VERTICAL)
        }
    }

    fun styleThemedSeekBar(sb: android.widget.SeekBar, palette: ThemePalette, thicknessDp: Int = 6) {
        val d = sb.resources.displayMetrics.density
        val trackHeightPx = (thicknessDp.coerceIn(4, 14) * d).toInt().coerceAtLeast(4)
        val layer = createProgressDrawable(
            d,
            thicknessDp.coerceIn(4, 14),
            palette.primary,
            ColorUtils.setAlphaComponent(palette.textPrimary, 46)
        )
        layer.setLayerHeight(0, trackHeightPx)
        layer.setLayerHeight(1, trackHeightPx)
        layer.setLayerGravity(0, Gravity.CENTER_VERTICAL)
        layer.setLayerGravity(1, Gravity.CENTER_VERTICAL)

        val thumbSize = (15 * d).toInt()
        val thumbDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(thumbSize, thumbSize)
            setColor(palette.primary)
            setStroke((1.5f * d).toInt().coerceAtLeast(1), ColorUtils.setAlphaComponent(Color.WHITE, 210))
        }
        sb.splitTrack = false
        sb.progressDrawable = layer
        sb.thumb = thumbDrawable
        sb.progressTintList = null
        sb.thumbTintList = null
        sb.setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
    }
}
