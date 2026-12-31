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
    private const val PREF_GAME_ALLOWLIST = "game_allowlist_opt_in"
    const val GMS = "com.google.android.gms"
    const val MICROG = "app.revanced.android.gms"
    val KNOWN_PROVIDERS = setOf(GMS, MICROG)
    const val LAST_CHECK = "last_check"
    const val LAST_SUCCESS = "last_success"
    const val LAST_REPAIR = "last_repair"
    const val LAST_ERROR = "last_error"
    const val LAST_ERROR_TIME = "last_error_time"
    const val LAST_CHECK_OK = "last_check_ok"
    private const val KEY = "settings_key"
    private const val ITEMS = "required_item"
    private const val PUSH_PROVIDERS = "push_provider_items"

    /** In memory on purpose: a system_server restart also kills this process, so each boot starts pending. */
    private var gameReloadPending = true

    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun getConfiguredKey(context: Context) = prefs(context).getString(KEY, null) ?: context.getString(R.string.default_key)
    fun parseItems(value: String?): Set<String> = value.orEmpty().split(',').map(String::trim)
        .filter(String::isNotEmpty).toCollection(linkedSetOf())
    fun config(context: Context): GuardConfig {
        val entries = prefs(context).all
        val key = entries[KEY] as? String ?: context.getString(R.string.default_key)
        return GuardConfig.fromStored(key, entries[ITEMS] as? String, entries[PUSH_PROVIDERS] as? String)
    }
    fun getConfiguredRequiredItems(context: Context): Set<String> = config(context).packages
    fun isProtectionEnabled(context: Context) = prefs(context).getBoolean(PREF_ENABLED, false)
    fun gameAllowlistEnabled(context: Context) = prefs(context).getBoolean(PREF_GAME_ALLOWLIST, false)
    fun gameAllowlistSupported(context: Context) =
        GameAllowlistGuard.supported(Build.DEVICE, Build.VERSION.INCREMENTAL) &&
            getConfiguredKey(context) != GameAllowlistGuard.KEY
    @Synchronized fun setGameAllowlistEnabled(context: Context, enabled: Boolean): Boolean {
        if (enabled && !gameAllowlistSupported(context)) return false
        if (enabled) gameReloadPending = true
        prefs(context).edit().putBoolean(PREF_GAME_ALLOWLIST, enabled)
            .remove(LAST_CHECK).remove(LAST_CHECK_OK).remove(LAST_ERROR).remove(LAST_ERROR_TIME).apply()
        return true
    }
    fun gameAllowlistPresent(context: Context, providers: Set<String>): Boolean? = try {
        if (!gameAllowlistSupported(context)) null else GameAllowlistGuard.containsAll(
            Settings.System.getString(context.contentResolver, GameAllowlistGuard.KEY), providers)
    } catch (_: RuntimeException) { null }
    fun watchedKeys(context: Context): Set<String> = setOf(getConfiguredKey(context)) +
        if (gameAllowlistEnabled(context) && gameAllowlistSupported(context)) setOf(GameAllowlistGuard.KEY) else emptySet()
    fun usePersistentNotification(context: Context) = prefs(context).getBoolean(PREF_PERSISTENT_NOTIFICATION, true)
    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREF_ENABLED, enabled).apply()
    }
    fun setPersistentNotification(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PREF_PERSISTENT_NOTIFICATION, enabled).apply()
    }
    /** Serialize config changes with repairs and never infer that an arbitrary app is a push provider. */
    @Synchronized fun updateConfig(context: Context, transform: (GuardConfig) -> GuardConfig): Boolean {
        val current = config(context)
        val proposed = transform(current)
        val next = proposed.copy(key = proposed.key.trim().ifEmpty { context.getString(R.string.default_key) },
            protectedApps = proposed.protectedApps - proposed.pushProviders)
        if (next.key == GameAllowlistGuard.KEY || next.packages.any { !WhitelistGuard.isValidPackage(it) || it == context.packageName }) return false
        if (next == current) return true
        prefs(context).edit().remove(LAST_CHECK).remove(LAST_SUCCESS).remove(LAST_REPAIR)
            .remove(LAST_ERROR).remove(LAST_ERROR_TIME).remove(LAST_CHECK_OK)
            .putString(KEY, next.key).putString(ITEMS, next.packages.joinToString(","))
            .putString(PUSH_PROVIDERS, next.pushProviders.joinToString(",")).apply()
        return true
    }

    fun recordServiceFailure(context: Context, failure: RuntimeException): String {
        val message = context.getString(R.string.service_start_failed, failure.javaClass.simpleName)
        prefs(context).edit().putString(LAST_ERROR, message).putLong(LAST_ERROR_TIME, System.currentTimeMillis())
            .putBoolean(LAST_CHECK_OK, false).apply()
        return message
    }
    fun recordCheckFailure(context: Context, message: String) {
        val now = System.currentTimeMillis()
        prefs(context).edit().putLong(LAST_CHECK, now).putBoolean(LAST_CHECK_OK, false)
            .putString(LAST_ERROR, message).putLong(LAST_ERROR_TIME, now).apply()
    }
    fun canWrite(context: Context) = if (Build.VERSION.SDK_INT < 23) {
        context.checkCallingOrSelfPermission(Manifest.permission.WRITE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    } else Settings.System.canWrite(context)

    data class ReadResult(val value: String?, val error: String? = null)
    fun readState(context: Context, key: String = getConfiguredKey(context)): ReadResult = try {
        val value = Settings.System.getString(context.contentResolver, key)
        val error = when {
            value == null -> R.string.whitelist_missing
            value.replace(",", "").isBlank() -> R.string.whitelist_empty
            !WhitelistGuard.hasValidFormat(value) -> R.string.whitelist_unsupported
            else -> null
        }
        ReadResult(value, error?.let(context::getString))
    } catch (_: RuntimeException) { ReadResult(null, context.getString(R.string.whitelist_read_failed)) }

    fun containsPackage(value: String?, packageName: String) = WhitelistGuard.contains(value, packageName)
    data class Result(val success: Boolean, val changed: Boolean, val value: String?, val message: String,
        val driftObserved: Boolean, val reconnectNeeded: Boolean, val deferred: Boolean)

    @Synchronized fun repair(context: Context, allowWrite: (String) -> Boolean = { true },
        stillRequested: () -> Boolean): Result {
        val config = config(context)
        val key = config.key
        val outcome = if (key == GameAllowlistGuard.KEY)
            WhitelistGuard.Outcome(WhitelistGuard.State.UNSUPPORTED_FORMAT, null)
        else WhitelistGuard.repair(object : WhitelistGuard.Store {
            override fun read() = Settings.System.getString(context.contentResolver, key)
            override fun canWrite() = SettingsGuard.canWrite(context)
            override fun write(value: String) = stillRequested() && Settings.System.putString(context.contentResolver, key, value)
        }, config.packages + context.packageName) { stillRequested() && allowWrite(key) }
        val message = when (outcome.state) {
            WhitelistGuard.State.PRESENT, WhitelistGuard.State.RELOADED -> R.string.already_protected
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
            WhitelistGuard.State.CHANGED_EXTERNALLY -> R.string.whitelist_changed_externally
            WhitelistGuard.State.WRITE_DEFERRED -> R.string.whitelist_write_deferred
        }
        val game = if (gameAllowlistEnabled(context)) GameAllowlistGuard.repair(object : WhitelistGuard.Store {
            override fun read() = Settings.System.getString(context.contentResolver, GameAllowlistGuard.KEY)
            override fun canWrite() = SettingsGuard.canWrite(context)
            override fun write(value: String) = stillRequested() && gameAllowlistEnabled(context) &&
                gameAllowlistSupported(context) && Settings.System.putString(context.contentResolver, GameAllowlistGuard.KEY, value)
        }, config.pushProviders, gameAllowlistSupported(context), gameReloadPending) {
            stillRequested() && allowWrite(GameAllowlistGuard.KEY)
        } else null
        if (game?.state == WhitelistGuard.State.REPAIRED || game?.state == WhitelistGuard.State.RELOADED)
            gameReloadPending = false
        val combinedMessage = if (game == null) context.getString(message) else
            context.getString(R.string.game_allowlist_check_result, context.getString(message),
                context.getString(if (game.success) R.string.game_allowlist_present else R.string.game_allowlist_not_verified),
                game.state.name)
        val result = Result(outcome.success && (game?.success ?: true),
            outcome.changed || game?.changed == true, outcome.value, combinedMessage,
            outcome.state != WhitelistGuard.State.PRESENT || (game != null && game.state != WhitelistGuard.State.PRESENT),
            outcome.changed || game?.changed == true || game?.state == WhitelistGuard.State.RELOADED,
            WhitelistGuard.State.WRITE_DEFERRED in listOf(outcome.state, game?.state))
        val now = System.currentTimeMillis()
        if (stillRequested()) prefs(context).edit().apply {
            putLong(LAST_CHECK, now)
            putBoolean(LAST_CHECK_OK, result.success)
            if (result.success) putLong(LAST_SUCCESS, now)
            else { putString(LAST_ERROR, result.message); putLong(LAST_ERROR_TIME, now) }
            if (result.changed) putLong(LAST_REPAIR, now)
        }.apply()
        return result
    }
}
