package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.pm.PackageManager
import android.os.PowerManager

/** Builds the dashboard state from system and preference reads; blocking, call off the main thread. */
internal object GuardStateLoader {
    fun load(context: Context): GuardUiState {
        val config = SettingsGuard.config(context)
        val read = SettingsGuard.readState(context, config.key)
        val pm = context.packageManager
        val packages = SettingsGuard.parseItems(read.value)
        fun loadApp(pkg: String): GuardedApp {
            val app = try { pm.getApplicationInfo(pkg, 0) } catch (_: PackageManager.NameNotFoundException) { null }
            val status = if (app?.enabled == true) AutostartStatusReader.check(context, pkg, app.uid)
                else AutostartStatusReader.Status.UNKNOWN
            return GuardedApp(pkg, app?.let { pm.getApplicationLabel(it).toString() } ?: pkg, app?.enabled == true,
                status, pkg in packages, if (app?.enabled == true) try {
                    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(pkg)
                } catch (_: RuntimeException) { null } else null)
        }
        val prefs = SettingsGuard.prefs(context)
        val stopHistory = LastStop.history(context)
        return GuardUiState(
            enabled = SettingsGuard.isProtectionEnabled(context),
            persistent = SettingsGuard.usePersistentNotification(context),
            canWrite = SettingsGuard.canWrite(context),
            running = GuardService.isRunning,
            foreground = GuardService.isForegroundRunning && GuardService.canShowPersistentNotification(context),
            providers = config.pushProviders.map(::loadApp), protectedApps = config.protectedApps.map(::loadApp),
            key = config.key, whitelist = read.value,
            selfWhitelisted = context.packageName in packages,
            selfAutostart = AutostartStatusReader.check(context, context.packageName, context.applicationInfo.uid),
            readError = read.error, observerError = GuardService.observerError,
            lastCheck = prefs.getLong(SettingsGuard.LAST_CHECK, 0),
            lastCheckSucceeded = prefs.getBoolean(SettingsGuard.LAST_CHECK_OK, false),
            lastErrorTime = prefs.getLong(SettingsGuard.LAST_ERROR_TIME, 0),
            lastSuccess = prefs.getLong(SettingsGuard.LAST_SUCCESS, 0),
            lastRepair = prefs.getLong(SettingsGuard.LAST_REPAIR, 0),
            lastError = prefs.getString(SettingsGuard.LAST_ERROR, null),
            lastStop = stopHistory.firstOrNull(),
            stopHistory = stopHistory,
            gameAllowlistEnabled = SettingsGuard.gameAllowlistEnabled(context),
            gameAllowlistSupported = SettingsGuard.gameAllowlistSupported(context),
            gameAllowlistPresent = if (SettingsGuard.gameAllowlistEnabled(context))
                SettingsGuard.gameAllowlistPresent(context, config.pushProviders) else null,
        )
    }
}
