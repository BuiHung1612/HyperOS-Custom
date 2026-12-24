package com.slowbuild.hyperoscustom

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

/** PendingIntent identity includes action AND data, not merely mutable Intent extras. */
internal object NotificationRouting {
    private const val OPEN_DASHBOARD = "com.slowbuild.hyperoscustom.OPEN_DASHBOARD"
    private const val OPEN_AUTOSTART = "com.slowbuild.hyperoscustom.OPEN_AUTOSTART"
    private const val LEGACY_TARGET = "open_target_settings"

    fun settingsIntent(context: Context, target: String) =
        Intent(context, MainActivity::class.java).setAction(OPEN_AUTOSTART)
            .setData(Uri.fromParts("package", target, null))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun pending(context: Context, target: String?): PendingIntent {
        val intent = if (target != null) settingsIntent(context, target) else dashboardIntent(context)
        return PendingIntent.getActivity(context, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun consumeDashboard(intent: Intent): Boolean {
        if (intent.action != OPEN_DASHBOARD) return false
        intent.action = null
        intent.data = null
        intent.removeExtra(LEGACY_TARGET)
        return true
    }
    fun dashboardIntent(context: Context) =
        Intent(context, MainActivity::class.java).setAction(OPEN_DASHBOARD)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun consumeTarget(intent: Intent): String? {
        val target = when (intent.action) {
            OPEN_AUTOSTART -> intent.data?.takeIf { it.scheme == "package" }?.schemeSpecificPart
            OPEN_DASHBOARD -> null
            else -> intent.getStringExtra(LEGACY_TARGET)
        }
        intent.removeExtra(LEGACY_TARGET)
        if (intent.action == OPEN_AUTOSTART) { intent.action = null; intent.data = null }
        return target?.takeIf(WhitelistGuard::isValidPackage)
    }

    fun allowed(target: String, self: String, configured: Set<String>): Boolean =
        WhitelistGuard.isValidPackage(target) && (target == self || target in configured)
}
