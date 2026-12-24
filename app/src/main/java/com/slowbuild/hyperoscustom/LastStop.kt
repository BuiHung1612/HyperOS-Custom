package com.slowbuild.hyperoscustom

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.text.DateFormat
import java.util.Date

/** The reasons this app's process ended, from Android itself (API 30+); the system keeps the history. */
@android.annotation.SuppressLint("NewApi") // every ApplicationExitInfo comes from recent(), which returns empty below API 30
internal object LastStop {
    private const val HISTORY = 10
    private val NAMES = mapOf(1 to "exited itself", 2 to "killed by a signal", 3 to "low memory", 4 to "crash", 5 to "native crash",
        6 to "not responding", 9 to "too many resources", 10 to "stopped by the user or system cleaner", 11 to "Android user/profile stopped",
        13 to "killed by the system", 14 to "killed by the App Freezer", 16 to "app updated")
    /** Not worth telling the user about: our own exit, an update, or a permission change. */
    private val EXPECTED = setOf(1, 8, 12, 15, 16)

    internal fun label(reason: Int) = NAMES[reason] ?: "reason $reason"

    private fun recent(context: Context, count: Int): List<ApplicationExitInfo> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return try { am.getHistoricalProcessExitReasons(context.packageName, 0, count) } catch (_: RuntimeException) { emptyList() }
    }
    private fun text(info: ApplicationExitInfo) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(info.timestamp)) + " · " + label(info.reason)

    fun describe(context: Context): String? = recent(context, 1).firstOrNull()?.let(::text)
    /** Newest first, up to the last 10 stops. */
    fun history(context: Context): List<String> = recent(context, HISTORY).map(::text)

    /** Text for an unexpected stop we have not shown yet, then remembers it. */
    fun unseenAbnormal(context: Context): String? {
        val info = recent(context, 1).firstOrNull() ?: return null
        val prefs = SettingsGuard.prefs(context)
        if (info.timestamp <= prefs.getLong("last_stop_seen", 0)) return null
        prefs.edit().putLong("last_stop_seen", info.timestamp).apply()
        return if (info.reason in EXPECTED) null else text(info)
    }
}
