package com.slowbuild.hyperoscustom

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

internal object LocaleHelper {
    private const val KEY = "ui_language"
    fun apply(context: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return context
        val code = getLanguage(context)
        if (code == "system") return context
        val locale = Locale.forLanguageTag(code)
        return context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
    }
    fun getLanguage(context: Context): String = if (Build.VERSION.SDK_INT >= 33) {
        val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
        if (locales == null || locales.isEmpty) "system" else locales[0].toLanguageTag()
    } else SettingsGuard.prefs(context).getString(KEY, "system") ?: "system"
    fun setLanguage(context: Context, code: String) {
        if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java)?.applicationLocales =
            if (code == "system") LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(code)
        else SettingsGuard.prefs(context).edit().putString(KEY, code).apply()
    }
}
