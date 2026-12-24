package com.slowbuild.hyperoscustom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Exactly one independently routed alert per confirmed bad package. */
internal object AutostartAlert {
    private const val CHANNEL_ID = "hyperos_custom_alert"
    private const val NOTIFICATION_ID = 427
    private const val PREF_REPORTED = "autostart_reported"
    private const val LEGACY_SHOWN = "autostart_notification_packages"
    private const val PREF_SHOWN = "autostart_notification_packages_v2"
    private const val PREF_HIDDEN = "autostart_temporarily_hidden_packages"

    internal data class Plan(
        val alert: Set<String>, val recoverSilently: Set<String>,
        val clear: Set<String>, val stillReported: Set<String>
    )

    internal fun plan(reported: Set<String>, shown: Set<String>,
        statuses: Map<String, AutostartStatusReader.Status>, hiddenOrLegacy: Set<String> = emptySet()): Plan {
        val bad = statuses.filterValues { it.isOff }.keys
        // UNKNOWN is neither off nor proof that a previously reported app recovered.
        val stillReported = reported.filterTo(linkedSetOf()) {
            pkg -> statuses[pkg]?.let { it != AutostartStatusReader.Status.ENABLED } == true
        }
        val alert = bad - stillReported
        return Plan(alert, (hiddenOrLegacy intersect bad) - alert - shown, shown - bad, stillReported)
    }

    internal fun tag(pkg: String) = "autostart:$pkg"

    fun update(context: Context, statuses: Map<String, AutostartStatusReader.Status>) {
        val prefs = SettingsGuard.prefs(context)
        val reported = SettingsGuard.parseItems(prefs.getString(PREF_REPORTED, null))
        val shown = SettingsGuard.parseItems(prefs.getString(PREF_SHOWN, null))
        val legacyShown = SettingsGuard.parseItems(prefs.getString(LEGACY_SHOWN, null))
        val hidden = SettingsGuard.parseItems(prefs.getString(PREF_HIDDEN, null))
        val hiddenNow = hidden.filterTo(linkedSetOf()) { statuses[it]?.let { status ->
            status != AutostartStatusReader.Status.ENABLED
        } == true }
        val manager = context.getSystemService(NotificationManager::class.java)
        // activeNotifications is restricted to this app. A user-dismissed alert must not
        // be restored when an unrelated AppOps query temporarily becomes UNKNOWN.
        val active = try { manager?.activeNotifications?.filter { it.id == NOTIFICATION_ID } }
            catch (_: RuntimeException) { null }
        var migrated = false
        if (manager != null && prefs.contains(LEGACY_SHOWN)) try {
            if (active?.any { it.tag == null } == true) {
                hiddenNow.addAll(legacyShown.filter { statuses[it]?.let { status ->
                    status != AutostartStatusReader.Status.ENABLED
                } == true })
            }
            manager.cancel(NOTIFICATION_ID)
            migrated = true
        } catch (_: RuntimeException) { /* try again on the next check */ }

        val plan = plan(reported, shown, statuses, hiddenNow)
        val reportedNow = plan.stillReported.toMutableSet()
        val shownNow = shown.toMutableSet()
        if (manager != null) {
            plan.clear.forEach { pkg ->
                try {
                    val restore = statuses[pkg] == AutostartStatusReader.Status.UNKNOWN &&
                        active?.any { it.tag == tag(pkg) } == true
                    manager.cancel(tag(pkg), NOTIFICATION_ID)
                    shownNow.remove(pkg)
                    if (restore) hiddenNow.add(pkg)
                } catch (_: RuntimeException) { /* retry */ }
            }
            val pending = plan.alert + plan.recoverSilently
            pending.forEach { pkg ->
                val audible = pkg in plan.alert
                try {
                    if (canPost(context, manager, audible)) {
                        manager.notify(tag(pkg), NOTIFICATION_ID, build(context, pkg, audible))
                        reportedNow.add(pkg)
                        shownNow.add(pkg)
                        hiddenNow.remove(pkg)
                    }
                } catch (_: RuntimeException) { /* Retry for this package only; not reported yet. */ }
            }
        }
        if (reportedNow != reported || shownNow != shown || hiddenNow != hidden || migrated) {
            prefs.edit().putString(PREF_REPORTED, reportedNow.joinToString(","))
                .putString(PREF_SHOWN, shownNow.joinToString(","))
                .putString(PREF_HIDDEN, hiddenNow.joinToString(",")).apply {
                    if (migrated) remove(LEGACY_SHOWN)
                }.apply()
        }
    }

    fun clear(context: Context) = update(context, emptyMap())

    private fun canPost(context: Context, manager: NotificationManager, audible: Boolean): Boolean {
        val channel = if (Build.VERSION.SDK_INT >= 26) {
            if (audible) {
                manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
                    context.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_HIGH))
                CHANNEL_ID
            } else silentChannel(context)
        } else CHANNEL_ID
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return false
        return Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(channel)?.let { it.importance != NotificationManager.IMPORTANCE_NONE } == true
    }

    @androidx.annotation.RequiresApi(26)
    private fun silentChannel(context: Context): String {
        val id = "hyperos_custom_alert_silent"
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(id, context.getString(R.string.alert_channel_name), NotificationManager.IMPORTANCE_LOW))
        return id
    }

    private fun label(context: Context, pkg: String) = if (pkg == context.packageName) context.getString(R.string.app_name) else try {
        val pm = context.packageManager; pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: Exception) { pkg }

    @Suppress("DEPRECATION")
    internal fun build(context: Context, pkg: String, audible: Boolean): Notification {
        val name = label(context, pkg)
        val text = context.getString(R.string.autostart_alert_text, if (name == pkg) pkg else "$name ($pkg)")
        val open = NotificationRouting.pending(context, pkg)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL_ID)
            else Notification.Builder(context).setPriority(if (audible) Notification.PRIORITY_HIGH else Notification.PRIORITY_LOW)
                .setDefaults(if (audible) Notification.DEFAULT_ALL else 0)
        if (Build.VERSION.SDK_INT >= 26 && !audible) {
            // A newly tagged legacy replacement must not use the high-importance alert channel.
            builder.setChannelId(silentChannel(context))
        }
        return builder.setSmallIcon(R.drawable.ic_guard_notification).setContentTitle(context.getString(R.string.app_name))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
            .setOnlyAlertOnce(!audible).setCategory(Notification.CATEGORY_ERROR).setAutoCancel(true).build()
    }
}
