package com.slowbuild.hyperoscustom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

internal object SettingsGuard {
    const val PREFS = "guard_state"
    const val PREF_ENABLED = "enabled"
    const val PREF_PERSISTENT_NOTIFICATION = "persistent_notification"
    const val GMS = "com.google.android.gms"
    const val MICROG = "app.revanced.android.gms"
    const val LAST_CHECK = "last_check"
    const val LAST_SUCCESS = "last_success"
    const val LAST_REPAIR = "last_repair"
    const val LAST_ERROR = "last_error"
    const val LAST_ERROR_TIME = "last_error_time"
    const val LAST_CHECK_OK = "last_check_ok"

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun getConfiguredKey(context: Context) = prefs(context).getString("settings_key", null)
        ?: context.getString(R.string.default_key)
    /** `required_item` holds a comma-separated package list; a legacy single package is a valid list. */
    fun parseItems(value: String?): Set<String> = value.orEmpty().split(',').map(String::trim)
        .filter(String::isNotEmpty).toCollection(linkedSetOf())
    fun getConfiguredRequiredItems(context: Context): Set<String> =
        parseItems(prefs(context).getString("required_item", null)).ifEmpty { linkedSetOf(GMS) }
    fun getConfiguredRequiredItem(context: Context) = getConfiguredRequiredItems(context).joinToString(",")
    fun isProtectionEnabled(context: Context) = prefs(context).getBoolean(PREF_ENABLED, false)
    fun usePersistentNotification(context: Context) = prefs(context).getBoolean(PREF_PERSISTENT_NOTIFICATION, true)
    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREF_ENABLED, enabled).apply()
    }
    fun setPersistentNotification(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREF_PERSISTENT_NOTIFICATION, enabled).apply()
    }
    @Synchronized fun saveConfig(context: Context, key: String, requiredItem: String) {
        val nextKey = key.trim().ifEmpty { context.getString(R.string.default_key) }
        val nextItem = parseItems(requiredItem).ifEmpty { linkedSetOf(GMS) }.joinToString(",")
        val edit = prefs(context).edit()
        if (nextKey != getConfiguredKey(context) || nextItem != getConfiguredRequiredItem(context)) {
            edit.remove(LAST_CHECK).remove(LAST_SUCCESS).remove(LAST_REPAIR).remove(LAST_ERROR).remove(LAST_ERROR_TIME).remove(LAST_CHECK_OK)
        }
        edit.putString("settings_key", nextKey).putString("required_item", nextItem).apply()
    }
    fun canWrite(context: Context) = if (Build.VERSION.SDK_INT < 23) {
        context.checkCallingOrSelfPermission(Manifest.permission.WRITE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    } else Settings.System.canWrite(context)

    data class ReadResult(val value: String?, val error: String? = null)
    fun readState(context: Context): ReadResult = try {
        val value = Settings.System.getString(context.contentResolver, getConfiguredKey(context))
        val error = when {
            value == null -> R.string.whitelist_missing
            value.replace(",", "").isBlank() -> R.string.whitelist_empty
            !WhitelistGuard.hasValidFormat(value) -> R.string.whitelist_unsupported
            else -> null
        }
        ReadResult(value, error?.let(context::getString))
    } catch (_: RuntimeException) { ReadResult(null, context.getString(R.string.whitelist_read_failed)) }

    fun containsPackage(value: String?, packageName: String) = WhitelistGuard.contains(value, packageName)
    data class Result(val success: Boolean, val changed: Boolean, val value: String?, val message: String)

    @Synchronized fun repair(context: Context): Result {
        val key = getConfiguredKey(context)
        val outcome = WhitelistGuard.repair(object : WhitelistGuard.Store {
            override fun read() = Settings.System.getString(context.contentResolver, key)
            override fun canWrite() = SettingsGuard.canWrite(context)
            override fun write(value: String) = Settings.System.putString(context.contentResolver, key, value)
        }, getConfiguredRequiredItems(context) + context.packageName)
        val message = when (outcome.state) {
            WhitelistGuard.State.PRESENT -> R.string.already_protected
            WhitelistGuard.State.REPAIRED -> R.string.repaired
            WhitelistGuard.State.MISSING -> R.string.whitelist_missing
            WhitelistGuard.State.EMPTY -> R.string.whitelist_empty
            WhitelistGuard.State.UNSUPPORTED_FORMAT -> R.string.whitelist_unsupported
            WhitelistGuard.State.READ_FAILED -> R.string.whitelist_read_failed
            WhitelistGuard.State.PERMISSION_DENIED -> R.string.permission_missing
            WhitelistGuard.State.WRITE_REJECTED -> R.string.write_rejected
            WhitelistGuard.State.WRITE_FAILED -> R.string.whitelist_write_failed
            WhitelistGuard.State.INVALID_PACKAGE -> R.string.invalid_package
            WhitelistGuard.State.VERIFY_FAILED -> R.string.whitelist_verify_failed
        }
        if (outcome.success) {
            ShizukuHelper.fixAutostart(context, getConfiguredRequiredItems(context) + context.packageName)
            ShizukuTools.autoGrant(context)
        }
        val result = Result(outcome.success, outcome.changed, outcome.value, context.getString(message))
        val now = System.currentTimeMillis()
        prefs(context).edit().apply {
            putLong(LAST_CHECK, now)
            putBoolean(LAST_CHECK_OK, result.success)
            if (result.success) putLong(LAST_SUCCESS, now)
            else { putString(LAST_ERROR, result.message); putLong(LAST_ERROR_TIME, now) }
            if (result.changed) putLong(LAST_REPAIR, now)
        }.apply()
        return result
    }
}
