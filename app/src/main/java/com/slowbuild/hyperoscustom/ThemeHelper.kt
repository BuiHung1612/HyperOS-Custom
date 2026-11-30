package com.slowbuild.hyperoscustom

import android.content.Context

internal object ThemeHelper {
    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    fun getMode(context: Context) = SettingsGuard.prefs(context).getString("appearance_mode", MODE_SYSTEM) ?: MODE_SYSTEM
    fun setMode(context: Context, mode: String) {
        SettingsGuard.prefs(context).edit().putString("appearance_mode", mode).apply()
    }
}
