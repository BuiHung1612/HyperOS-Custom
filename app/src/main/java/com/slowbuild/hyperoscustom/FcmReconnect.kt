package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.Intent

internal object FcmReconnect {
    /** No verified reconnect contract for ReVanced microG; never silently target Google instead. */
    fun kick(context: Context): Boolean {
        if (SettingsGuard.GMS !in SettingsGuard.config(context).pushProviders) return false
        // Restoring an exemption does not thaw a frozen GMS; this Xiaomi system receiver does, and option -1
        // changes no MiPush membership. Best effort: it is not proof that GMS thawed or reconnected.
        send(context, Intent("com.xiaomi.mipush.REFRESH_WHITE_LIST_ACTION").setPackage("android")
            .putExtra("pkgName", SettingsGuard.GMS).putExtra("option", -1))
        var requested = send(context, Intent("com.google.android.intent.action.GCM_RECONNECT").setPackage(SettingsGuard.GMS))
        for (target in listOf(SettingsGuard.GMS, "com.google.android.gsf")) {
            if (send(context, Intent("com.google.android.intent.action.GTALK_HEARTBEAT").setPackage(target)) &&
                send(context, Intent("com.google.android.intent.action.MCS_HEARTBEAT").setPackage(target))) requested = true
        }
        return requested
    }
    private fun send(context: Context, intent: Intent): Boolean = try {
        context.sendBroadcast(intent)
        true
    } catch (_: RuntimeException) { false /* ROM may block these non-public signals. */ }
}
