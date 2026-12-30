package com.sauravultra.ultramx.theme

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.sauravultra.ultramx.data.AccentPreset
import com.sauravultra.ultramx.data.PreferencesManager

object ColorPickerDialogHelper {

    fun showThemeColorDialog(
        context: Context,
        prefs: PreferencesManager,
        onChanged: () -> Unit
    ) {
        showDialog(
            context, prefs, "Multi-Color Theme Studio", ThemeEngine.resolvePalette(context, prefs).primary,
            onPreset = {
                prefs.accentPreset = it
                prefs.customAccentHex = 0
            },
            onCustom = { prefs.customAccentHex = it },
            onApply = { onChanged() }
        )
    }

    /** Picks any colour. Nothing changes until Apply. */
    fun showColorDialog(context: Context, prefs: PreferencesManager, title: String, initial: Int, onApply: (Int) -> Unit) =
        showDialog(context, prefs, title, initial, onPreset = {}, onCustom = {}, onApply = onApply)

    private fun showDialog(
        context: Context,
        prefs: PreferencesManager,
        title: String,
        initial: Int,
        onPreset: (AccentPreset) -> Unit,
        onCustom: (Int) -> Unit,
        onApply: (Int) -> Unit
    ) {
        val d = context.resources.displayMetrics.density
        val palette = ThemeEngine.resolvePalette(context, prefs)
        var selectedColor = initial

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (14 * d).toInt(), (20 * d).toInt(), (8 * d).toInt())
        }

        // Preview bar
        val preview = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42 * d).toInt()
            )
            background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(selectedColor)
            }
        }
        root.addView(preview)

        // Curated Swatches Row
        val swatchLabel = TextView(context).apply {
            text = "Preset Colors"
            textSize = 12f
            setPadding(0, (12 * d).toInt(), 0, (6 * d).toInt())
        }
        root.addView(swatchLabel)

        val swatchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val hsv = FloatArray(3)
        Color.colorToHSV(selectedColor, hsv)

        lateinit var seekHue: SeekBar
        lateinit var seekSat: SeekBar
        lateinit var seekVal: SeekBar

        fun updatePreviewColor(c: Int) {
            selectedColor = c
            preview.background = GradientDrawable().apply {
                cornerRadius = 14f * d
                setColor(c)
            }
        }

        AccentPreset.entries.forEach { preset ->
            val dot = View(context).apply {
                val size = (30 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (8 * d).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.primaryHex)
                    setStroke((2 * d).toInt(), Color.WHITE)
                }
                setOnClickListener {
                    onPreset(preset)
                    Color.colorToHSV(preset.primaryHex, hsv)
                    seekHue.progress = hsv[0].toInt()
                    seekSat.progress = (hsv[1] * 100).toInt()
                    seekVal.progress = (hsv[2] * 100).toInt()
                    updatePreviewColor(preset.primaryHex)
                }
            }
            swatchRow.addView(dot)
        }
        root.addView(swatchRow)

        fun addHsvSlider(label: String, maxVal: Int, initial: Int, onSeek: (Int) -> Unit): SeekBar {
            val tv = TextView(context).apply {
                text = label
                textSize = 12f
                setPadding(0, (10 * d).toInt(), 0, (2 * d).toInt())
            }
            val sb = SeekBar(context).apply {
                max = maxVal
                progress = initial.coerceIn(0, maxVal)
                progressDrawable = androidx.core.content.ContextCompat.getDrawable(context, com.sauravultra.ultramx.R.drawable.seekbar_thick_pill)
                thumb = androidx.core.content.ContextCompat.getDrawable(context, com.sauravultra.ultramx.R.drawable.seekbar_thumb_pill)
                splitTrack = false
                progressTintList = android.content.res.ColorStateList.valueOf(palette.primary)
                thumbTintList = android.content.res.ColorStateList.valueOf(palette.secondary)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) onSeek(p)
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            tv.setTextColor(palette.textPrimary)
            root.addView(tv)
            root.addView(sb)
            return sb
        }

        seekHue = addHsvSlider("Custom Hue", 360, hsv[0].toInt()) { h ->
            hsv[0] = h.toFloat()
            val c = Color.HSVToColor(hsv)
            onCustom(c)
            updatePreviewColor(c)
        }
        seekSat = addHsvSlider("Color Intensity", 100, (hsv[1] * 100).toInt()) { s ->
            hsv[1] = (s / 100f).coerceIn(0.25f, 1f)
            val c = Color.HSVToColor(hsv)
            onCustom(c)
            updatePreviewColor(c)
        }
        seekVal = addHsvSlider("Brightness", 100, (hsv[2] * 100).toInt()) { v ->
            hsv[2] = (v / 100f).coerceIn(0.35f, 1f)
            val c = Color.HSVToColor(hsv)
            onCustom(c)
            updatePreviewColor(c)
        }

        swatchLabel.setTextColor(palette.textSecondary)

        ThemeEngine.showStyledDialog(
            context = context,
            palette = palette,
            title = title,
            bodyView = root,
            positiveText = "Apply",
            onPositive = { onApply(selectedColor) },
            negativeText = "Cancel"
        )
    }
}
