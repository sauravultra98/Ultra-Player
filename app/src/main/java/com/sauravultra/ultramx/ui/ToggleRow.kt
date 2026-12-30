package com.sauravultra.ultramx.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.widget.LinearLayout
import com.google.android.material.materialswitch.MaterialSwitch
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette

/** One on/off setting: its name with a switch at the end. A tap anywhere on the row flips it. */
@SuppressLint("ViewConstructor")
internal class ToggleRow(
    context: Context,
    label: String,
    palette: ThemePalette,
    textSp: Float = 13f,
    textColor: Int = palette.textPrimary,
    private val read: () -> Boolean,
    private val onToggle: (Boolean) -> Unit
) : LinearLayout(context) {

    private var refreshing = false
    private val toggle = MaterialSwitch(context).apply {
        contentDescription = label
        minHeight = 0
        minimumHeight = 0
        isChecked = read()
        ThemeEngine.styleSwitch(this, palette)
        setOnCheckedChangeListener { _, on -> if (!refreshing) onToggle(on) }
    }

    init {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = ClearLensKit.px(context, 42f)
        addView(ClearLensKit.label(context, textSp, textColor, bold = true).apply {
            text = label
            maxLines = 2
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(toggle, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            marginStart = ClearLensKit.px(context, 10f)
        })
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnClickListener { toggle.toggle() }
    }

    /** Shows the stored value again, for example after a reset. */
    fun refresh() {
        refreshing = true
        toggle.isChecked = read()
        refreshing = false
    }
}
