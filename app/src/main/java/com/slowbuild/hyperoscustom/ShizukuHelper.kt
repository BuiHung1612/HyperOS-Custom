package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/** Optional: with Shizuku running, re-enable the two Autostart AppOps (10008, 10053) as the shell user. */
internal object ShizukuHelper {
    const val PACKAGE = "moe.shizuku.privileged.api"
    enum class State { NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, READY }
    private const val PREF = "shizuku_auto_autostart"
    private val validPackage = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    fun state(context: Context): State = try {
        when {
            !Shizuku.pingBinder() -> if (isInstalled(context)) State.NOT_RUNNING else State.NOT_INSTALLED
            Shizuku.isPreV11() -> State.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> State.NEEDS_PERMISSION
            else -> State.READY
        }
    } catch (_: Exception) { if (isInstalled(context)) State.NOT_RUNNING else State.NOT_INSTALLED }

    private fun isInstalled(context: Context) = try { context.packageManager.getPackageInfo(PACKAGE, 0); true }
        catch (_: PackageManager.NameNotFoundException) { false }

    fun isEnabled(context: Context) = SettingsGuard.prefs(context).getBoolean(PREF, false)
    fun setEnabled(context: Context, on: Boolean) { SettingsGuard.prefs(context).edit().putBoolean(PREF, on).apply() }

    /** Pure so it can be unit tested; refuses anything that is not a plain package name. */
    fun command(packages: Collection<String>): String? {
        val valid = packages.filter(validPackage::matches)
        if (valid.isEmpty()) return null
        return valid.joinToString("; ") { pkg -> listOf(10008, 10053).joinToString("; ") { "appops set $pkg $it allow" } }
    }

    // Shizuku.newProcess is private API in v13; reflection is the documented workaround.
    private val newProcess by lazy {
        Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java,
            String::class.java).apply { isAccessible = true }
    }

    fun isPackage(name: String) = validPackage.matches(name)

    /** Runs [cmd] as the shell user and returns stdout+stderr, or null when Shizuku is not READY. Blocking. */
    fun shell(context: Context, cmd: String): String? {
        if (state(context) != State.READY) return null
        return try {
            val p = newProcess.invoke(null, arrayOf("sh", "-c", "$cmd 2>&1"), null, null) as Process
            p.inputStream.bufferedReader().readText().also { p.waitFor() }
        } catch (_: Exception) { null }
    }

    /** Returns how many packages were not ENABLED and got a fix attempt. Never throws. */
    fun fixAutostart(context: Context, packages: Collection<String>): Int {
        if (!isEnabled(context) || state(context) != State.READY) return 0
        val broken = packages.filter { AutostartStatusReader.check(context, it) != AutostartStatusReader.Status.ENABLED }
        val cmd = command(broken) ?: return 0
        return try {
            (newProcess.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process).waitFor()
            broken.size
        } catch (_: Exception) { 0 }
    }
}
