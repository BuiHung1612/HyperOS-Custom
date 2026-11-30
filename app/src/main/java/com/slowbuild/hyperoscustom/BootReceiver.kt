package com.slowbuild.hyperoscustom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!SettingsGuard.isProtectionEnabled(context)) return
        try {
            val service = Intent(context, GuardService::class.java)
            if (Build.VERSION.SDK_INT >= 26 && SettingsGuard.usePersistentNotification(context))
                context.startForegroundService(service) else context.startService(service)
        } catch (e: RuntimeException) {
            SettingsGuard.prefs(context).edit().putString(SettingsGuard.LAST_ERROR,
                context.getString(R.string.service_start_failed, e.javaClass.simpleName))
                .putLong(SettingsGuard.LAST_ERROR_TIME, System.currentTimeMillis())
                .putBoolean(SettingsGuard.LAST_CHECK_OK, false).apply()
        }
    }
}
