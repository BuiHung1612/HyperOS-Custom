package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.Intent

internal object FcmReconnect {
    /** No verified reconnect contract for ReVanced microG; never silently target Google instead. */
    fun kick(context: Context): Boolean {
        if (SettingsGuard.GMS !in SettingsGuard.getConfiguredRequiredItems(context)) return false
        var requested = false
        for (target in listOf(SettingsGuard.GMS, "com.google.android.gsf")) {
            try {
                context.sendBroadcast(Intent("com.google.android.intent.action.GTALK_HEARTBEAT").setPackage(target))
                context.sendBroadcast(Intent("com.google.android.intent.action.MCS_HEARTBEAT").setPackage(target))
                requested = true
            } catch (_: RuntimeException) { /* ROM may block these non-public signals. */ }
        }
        return requested
    }
}
