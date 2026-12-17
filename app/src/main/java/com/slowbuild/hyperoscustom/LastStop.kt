package com.slowbuild.hyperoscustom

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.text.DateFormat
import java.util.Date

/** The reason this app's process last ended, from Android itself (API 30+). */
@android.annotation.SuppressLint("NewApi") // every ApplicationExitInfo comes from latest(), which returns null below API 30
internal object LastStop {
    private val NAMES = mapOf(1 to "exited itself", 2 to "killed by a signal", 3 to "low memory", 4 to "crash", 5 to "native crash",
        6 to "not responding", 9 to "too many resources", 10 to "stopped by the user or system cleaner", 11 to "force-stopped",
        13 to "killed by the system", 14 to "frozen by the system", 16 to "app updated")
    /** Not worth telling the user about: our own exit, an update, or a permission change. */
    private val EXPECTED = setOf(1, 8, 12, 15, 16)

    private fun latest(context: Context): ApplicationExitInfo? {
        if (Build.VERSION.SDK_INT < 30) return null
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return try { am.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() } catch (_: RuntimeException) { null }
    }
    private fun text(info: ApplicationExitInfo) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(info.timestamp)) + " · " + (NAMES[info.reason] ?: "reason ${info.reason}")

    fun describe(context: Context): String? = latest(context)?.let(::text)

    /** Text for an unexpected stop we have not shown yet, then remembers it. */
    fun unseenAbnormal(context: Context): String? {
        val info = latest(context) ?: return null
        val prefs = SettingsGuard.prefs(context)
        if (info.timestamp <= prefs.getLong("last_stop_seen", 0)) return null
        prefs.edit().putLong("last_stop_seen", info.timestamp).apply()
        return if (info.reason in EXPECTED) null else text(info)
    }
}
