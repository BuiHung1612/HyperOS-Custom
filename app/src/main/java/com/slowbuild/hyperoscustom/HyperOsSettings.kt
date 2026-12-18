package com.slowbuild.hyperoscustom

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

internal object HyperOsSettings {
    fun openAppPermissionEditor(context: Context, packageName: String): Boolean {
        if (SettingsGuard.isProtectionEnabled(context) &&
            (packageName == context.packageName || packageName in SettingsGuard.getConfiguredRequiredItems(context))) {
            GuardService.watchAutostartSettings()
        }
        // HyperOS 3 exposes the per-app Autostart switch on App info, not Permissions.
        if (openDetails(context, packageName)) return true
        for (activity in listOf("com.miui.permcenter.permissions.PermissionsEditorActivity",
            "com.miui.permcenter.permissions.AppPermissionsEditorActivity")) {
            val intent = Intent().setComponent(ComponentName("com.miui.securitycenter", activity))
                .putExtra("extra_pkgname", packageName).putExtra("package_name", packageName)
            if (launch(context, intent)) return true
        }
        return openDetails(context, packageName)
    }
    fun openBatterySettings(context: Context, packageName: String, label: CharSequence): Boolean {
        val hidden = Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .putExtra("package_name", packageName).putExtra("package_label", label)
        if (launch(context, hidden)) return true
        val explicit = Intent().setComponent(ComponentName("com.miui.powerkeeper",
            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", packageName).putExtra("package_label", label)
        return launch(context, explicit) || openDetails(context, packageName)
    }
    fun openDetails(context: Context, packageName: String) = launch(context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    private fun launch(context: Context, intent: Intent): Boolean = try {
        if (intent.resolveActivity(context.packageManager) == null) false
        else { context.startActivity(intent); true }
    } catch (_: RuntimeException) { false }
}
