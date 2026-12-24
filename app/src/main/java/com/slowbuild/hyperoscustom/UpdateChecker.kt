package com.slowbuild.hyperoscustom

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONObject

/**
 * Finds a newer published GitHub release and installs it. Trust model: HTTPS from github.com only,
 * the APK must match the SHA-256 GitHub publishes for the asset, and Android itself refuses an
 * update signed with a different key than the installed app.
 */
internal object UpdateChecker {
    const val REPO = "BuiHung1612/HyperOS-Custom"
    /** Android 14+ refuses this app's targetSdk 22 unless ADB passes --bypass-low-target-sdk-block. */
    val canInstallInApp get() = Build.VERSION.SDK_INT < 34
    const val ACTION_INSTALL_RESULT = "com.slowbuild.hyperoscustom.UPDATE_INSTALL_RESULT"
    private const val PREF_INSTALL_FAILURE = "update_install_failure_message"
    fun recordInstallFailure(context: Context, message: String) {
        SettingsGuard.prefs(context).edit().putString(PREF_INSTALL_FAILURE, message).apply()
    }
    fun takeInstallFailure(context: Context): String? {
        val prefs = SettingsGuard.prefs(context)
        val message = prefs.getString(PREF_INSTALL_FAILURE, null) ?: return null
        prefs.edit().remove(PREF_INSTALL_FAILURE).apply()
        return message
    }
    data class Release(val version: String, val url: String, val apkUrl: String? = null, val sha256: String? = null, val size: Long = 0)
    enum class Failure { NO_APK, NO_CHECKSUM, NETWORK, MISMATCH }
    sealed class Download { class Ok(val file: File) : Download(); class Fail(val reason: Failure) : Download() }

    private val SHA256 = Regex("^[0-9a-f]{64}$")

    fun parse(json: String): Release? = try {
        val o = JSONObject(json)
        val url = o.getString("html_url")
        val tag = o.getString("tag_name")
        if (tag.isBlank() || !url.startsWith("https://github.com/")) null else {
            var apk: String? = null; var sha: String? = null; var size = 0L
            val assets = o.optJSONArray("assets")
            for (i in 0 until (assets?.length() ?: 0)) {
                val a = assets!!.getJSONObject(i)
                val dl = a.optString("browser_download_url")
                if (a.optString("name").endsWith(".apk") && dl.startsWith("https://github.com/")) {
                    apk = dl; size = a.optLong("size")
                    sha = a.optString("digest").removePrefix("sha256:").lowercase().takeIf { SHA256.matches(it) }
                    break
                }
            }
            Release(tag.removePrefix("v"), url, apk, sha, size)
        }
    } catch (_: Exception) { null }

    /** Numeric dotted compare ("1.10.0" > "1.9.0"); anything after a '-' (pre-release tag) is ignored. */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(latest); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Blocking; call off the main thread. Returns null when the check itself failed. */
    fun fetchLatest(): Release? {
        val conn = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "HyperOS-Custom-update-check")
            if (conn.responseCode == 200) parse(conn.inputStream.bufferedReader().use { it.readText() }) else null
        } catch (_: Exception) { null } finally { conn.disconnect() }
    }

    /** Blocking. Downloads the release APK into [dir] and checks its SHA-256 before returning it. */
    fun download(release: Release, dir: File, onProgress: (Int) -> Unit): Download {
        val apk = release.apkUrl ?: return Download.Fail(Failure.NO_APK)
        val expected = release.sha256 ?: return Download.Fail(Failure.NO_CHECKSUM)
        dir.mkdirs(); dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "HyperOS-Custom-${release.version}.apk")
        val conn = URL(apk).openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 10000; conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", "HyperOS-Custom-update-check")
            if (conn.responseCode != 200) return Download.Fail(Failure.NETWORK)
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L; var last = -1
            conn.inputStream.use { input -> out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    o.write(buf, 0, n); md.update(buf, 0, n); done += n
                    val pct = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                    if (pct != last) { last = pct; onProgress(pct) }
                }
            } }
            if (md.digest().joinToString("") { "%02x".format(it) } == expected) Download.Ok(out)
            else { out.delete(); Download.Fail(Failure.MISMATCH) }
        } catch (_: Exception) { out.delete(); Download.Fail(Failure.NETWORK) } finally { conn.disconnect() }
    }

    /** Hands the verified APK to the system installer; the user confirms in the system dialog. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            apk.inputStream().use { input -> s.openWrite("update.apk", 0, apk.length()).use { o -> input.copyTo(o); s.fsync(o) } }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(context, id, Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName), flags)
            s.commit(pi.intentSender)
        }
    }
}

/** Receives the installer's status: surfaces the system confirmation screen, or why the install failed. */
internal class UpdateInstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> Unit
            else -> UpdateChecker.recordInstallFailure(context, context.getString(R.string.ui_update_install_failed,
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()))
        }
    }
}
