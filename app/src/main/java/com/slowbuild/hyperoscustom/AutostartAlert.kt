package com.slowbuild.hyperoscustom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** High-priority alert for apps whose Autostart just turned off. Fires once per bad transition, not on every check. */
internal object AutostartAlert {
    private const val CHANNEL_ID = "hyperos_custom_alert"
    private const val NOTIFICATION_ID = 427
    private const val PREF_ALERTED = "autostart_alerted"

    /** Packages that went bad since [previous]; already-reported ones stay quiet until they recover. */
    fun newlyBad(previous: Set<String>, current: Set<String>): Set<String> = current - previous

    fun update(context: Context, bad: Set<String>) {
        val prefs = SettingsGuard.prefs(context)
        val previous = SettingsGuard.parseItems(prefs.getString(PREF_ALERTED, null))
        if (bad == previous) return
        prefs.edit().putString(PREF_ALERTED, bad.joinToString(",")).apply()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (bad.isEmpty()) { manager.cancel(NOTIFICATION_ID); return }
        if (newlyBad(previous, bad).isEmpty()) return
        try { manager.notify(NOTIFICATION_ID, build(context, manager, bad)) } catch (_: RuntimeException) {}
    }

    private fun label(context: Context, pkg: String) = if (pkg == context.packageName) context.getString(R.string.app_name) else try {
        val pm = context.packageManager; pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    @Suppress("DEPRECATION")
    private fun build(context: Context, manager: NotificationManager, bad: Set<String>): Notification {
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
            context.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_HIGH))
        val text = context.getString(R.string.autostart_alert_text, bad.joinToString { label(context, it) })
        // Same extra the persistent notification uses; MainActivity opens App info for that package.
        val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_target_settings", bad.first()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID)
            else Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL)
        return builder.setSmallIcon(R.drawable.ic_guard_notification).setContentTitle(context.getString(R.string.app_name))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
            .setCategory(Notification.CATEGORY_ERROR).setAutoCancel(true).build()
    }
}
