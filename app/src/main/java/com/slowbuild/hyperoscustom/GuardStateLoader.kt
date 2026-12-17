package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.pm.PackageManager

/** Builds the dashboard state from system and preference reads; blocking, call off the main thread. */
internal object GuardStateLoader {
    fun load(context: Context): GuardUiState {
        val read = SettingsGuard.readState(context)
        val items = SettingsGuard.getConfiguredRequiredItems(context)
        val providers = items.map { pkg ->
            val app = try { context.packageManager.getApplicationInfo(pkg, 0) } catch (_: PackageManager.NameNotFoundException) { null }
            Provider(pkg, app?.let { context.packageManager.getApplicationLabel(it).toString() } ?: pkg, app?.enabled == true,
                AutostartStatusReader.check(context, pkg), SettingsGuard.containsPackage(read.value, pkg))
        }
        fun worst() = listOf(AutostartStatusReader.Status.DISABLED, AutostartStatusReader.Status.PARTIAL,
            AutostartStatusReader.Status.UNKNOWN).firstOrNull { s -> providers.any { it.autostart == s } }
            ?: AutostartStatusReader.Status.ENABLED
        val prefs = SettingsGuard.prefs(context)
        return GuardUiState(
            enabled = SettingsGuard.isProtectionEnabled(context),
            persistent = SettingsGuard.usePersistentNotification(context),
            canWrite = SettingsGuard.canWrite(context),
            running = GuardService.isRunning,
            foreground = GuardService.isForegroundRunning && GuardService.canShowPersistentNotification(context),
            required = items.joinToString(","), providers = providers,
            providerInstalled = providers.all { it.installed },
            key = SettingsGuard.getConfiguredKey(context), whitelist = read.value,
            requiredPresent = providers.all { it.present },
            selfWhitelisted = SettingsGuard.containsPackage(read.value, context.packageName),
            selfAutostart = AutostartStatusReader.check(context, context.packageName),
            targetAutostart = worst(),
            readError = read.error, observerError = GuardService.observerError,
            lastCheck = prefs.getLong(SettingsGuard.LAST_CHECK, 0),
            lastCheckSucceeded = prefs.getBoolean(SettingsGuard.LAST_CHECK_OK, false),
            lastErrorTime = prefs.getLong(SettingsGuard.LAST_ERROR_TIME, 0),
            lastSuccess = prefs.getLong(SettingsGuard.LAST_SUCCESS, 0),
            lastRepair = prefs.getLong(SettingsGuard.LAST_REPAIR, 0),
            lastError = prefs.getString(SettingsGuard.LAST_ERROR, null),
            lastStop = LastStop.describe(context),
            stopHistory = LastStop.history(context),
        )
    }
}
