package com.sauravultra.ultramx.player

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi

/** Tells when Android reports that the phone is getting hot, and when it has cooled down again. */
@RequiresApi(Build.VERSION_CODES.Q)
internal class PhoneHeat(context: Context, private val onChange: (Boolean) -> Unit) {

    private val power = context.getSystemService(PowerManager::class.java)
    private val listener = PowerManager.OnThermalStatusChangedListener { status ->
        onChange(status >= PowerManager.THERMAL_STATUS_MODERATE)
    }

    fun start() {
        runCatching { power?.addThermalStatusListener(listener) }
    }

    fun stop() {
        runCatching { power?.removeThermalStatusListener(listener) }
    }
}
