package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.util.Locale

internal object FcmAppScanner {
    data class AppEntry(val packageName: String, val label: String, val uid: Int)
    /** Package declarations are discovery signals, not evidence of working push delivery. */
    fun scan(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 23) PackageManager.MATCH_ALL else 0
        val packages = linkedSetOf<String>()
        try { pm.queryIntentServices(Intent("com.google.firebase.MESSAGING_EVENT"), flags)
            .mapNotNullTo(packages) { it.serviceInfo?.packageName } } catch (_: RuntimeException) {}
        try { pm.queryBroadcastReceivers(Intent("com.google.android.c2dm.intent.RECEIVE"), flags)
            .mapNotNullTo(packages) { it.activityInfo?.packageName } } catch (_: RuntimeException) {}
        return packages.filter { it !in setOf(context.packageName, SettingsGuard.GMS, "com.android.vending") }
            .mapNotNull { pkg -> try {
                val app = pm.getApplicationInfo(pkg, 0)
                if (!app.enabled || pm.getLaunchIntentForPackage(pkg) == null) null
                else AppEntry(pkg, pm.getApplicationLabel(app).toString().trim().ifEmpty { pkg }, app.uid)
            } catch (_: Exception) { null } }
            .sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.packageName }))
    }
    /** Every launchable app, for protecting apps that do not use FCM (Shizuku, CarWith, ...). */
    fun scanAll(context: Context): List<AppEntry> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }.filter { it.packageName != context.packageName }
            .map { AppEntry(it.packageName, pm.getApplicationLabel(it).toString().trim().ifEmpty { it.packageName }, it.uid) }
            .sortedWith(compareBy({ it.label.lowercase(Locale.ROOT) }, { it.packageName }))
    }
}
