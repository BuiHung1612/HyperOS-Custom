package com.slowbuild.hyperoscustom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** Alerts once per confirmed bad transition, and silently repairs an existing notification when its list shrinks. */
internal object AutostartAlert {
    private const val CHANNEL_ID = "hyperos_custom_alert"
    private const val NOTIFICATION_ID = 427
    // The older key marked attempts as delivered. Do not migrate it as proof of delivery.
    private const val PREF_REPORTED = "autostart_reported"
    private const val PREF_SHOWN = "autostart_notification_packages"

    internal enum class Action { KEEP, ALERT, UPDATE_SILENTLY, CLEAR }
    internal data class Plan(val action: Action, val bad: Set<String>, val stillReported: Set<String>)

    internal fun plan(reported: Set<String>, shown: Set<String>,
        statuses: Map<String, AutostartStatusReader.Status>): Plan {
        val bad = statuses.filterValues { it.isOff }.keys
        // UNKNOWN is neither off nor proof that a previously reported app recovered.
        val stillReported = reported.filterTo(linkedSetOf()) { pkg ->
            statuses[pkg]?.let { it != AutostartStatusReader.Status.ENABLED } == true
        }
        val action = when {
            bad.isEmpty() -> if (shown.isEmpty()) Action.KEEP else Action.CLEAR
            (bad - stillReported).isNotEmpty() -> Action.ALERT
            shown.isNotEmpty() && bad != shown -> Action.UPDATE_SILENTLY
            else -> Action.KEEP
        }
        return Plan(action, bad, stillReported)
    }

    fun update(context: Context, statuses: Map<String, AutostartStatusReader.Status>) {
        val prefs = SettingsGuard.prefs(context)
        val reported = SettingsGuard.parseItems(prefs.getString(PREF_REPORTED, null))
        val shown = SettingsGuard.parseItems(prefs.getString(PREF_SHOWN, null))
        val plan = plan(reported, shown, statuses)
        var reportedNow = plan.stillReported
        var shownNow = shown
        if (plan.action != Action.KEEP) {
            val manager = context.getSystemService(NotificationManager::class.java)
            try {
                if (plan.action == Action.CLEAR) {
                    manager?.cancel(NOTIFICATION_ID)
                    shownNow = emptySet()
                } else if (manager != null && canPost(context, manager)) {
                    val audible = plan.action == Action.ALERT
                    manager.notify(NOTIFICATION_ID, build(context, plan.bad, audible))
                    reportedNow = plan.stillReported + plan.bad
                    shownNow = plan.bad
                }
            } catch (_: RuntimeException) { /* Retry on the next check; not reported yet. */ }
        }
        if (reportedNow != reported || shownNow != shown) {
            prefs.edit().putString(PREF_REPORTED, reportedNow.joinToString(","))
                .putString(PREF_SHOWN, shownNow.joinToString(",")).apply()
        }
    }

    fun clear(context: Context) = update(context, emptyMap())

    private fun canPost(context: Context, manager: NotificationManager): Boolean {
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
            context.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_HIGH))
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return false
        return Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL_ID)?.let { it.importance != NotificationManager.IMPORTANCE_NONE } == true
    }

    private fun label(context: Context, pkg: String) = if (pkg == context.packageName) context.getString(R.string.app_name) else try {
        val pm = context.packageManager; pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    @Suppress("DEPRECATION")
    private fun build(context: Context, bad: Set<String>, audible: Boolean): Notification {
        val text = context.getString(R.string.autostart_alert_text, bad.joinToString { label(context, it) })
        val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_target_settings", bad.first()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID)
            else Notification.Builder(context).setPriority(if (audible) Notification.PRIORITY_HIGH else Notification.PRIORITY_LOW)
                .setDefaults(if (audible) Notification.DEFAULT_ALL else 0)
        return builder.setSmallIcon(R.drawable.ic_guard_notification).setContentTitle(context.getString(R.string.app_name))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
            .setOnlyAlertOnce(!audible).setCategory(Notification.CATEGORY_ERROR).setAutoCancel(true).build()
    }
}
