package com.slowbuild.hyperoscustom

import android.content.Context
import android.net.Uri

/** Storage Access Framework import/export of the Protected apps list; blocking, call off the main thread. */
internal object ProtectedAppsBackup {
    fun export(context: Context, uri: Uri): String = try {
        val apps = SettingsGuard.config(context).protectedApps
        context.contentResolver.openOutputStream(uri)!!.use { it.write(ProtectedAppsJson.export(apps).toByteArray()) }
        context.getString(R.string.ui_export_done, apps.size)
    } catch (e: Exception) { context.getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    /** Merges the backup into the current list; never removes anything. */
    fun import(context: Context, uri: Uri): String = try {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(ProtectedAppsJson.MAX_BYTES + 1) }
        val apps = if (bytes.size > ProtectedAppsJson.MAX_BYTES) null else ProtectedAppsJson.parse(String(bytes))
        if (apps == null) context.getString(R.string.ui_import_invalid) else {
            var added = 0
            val saved = SettingsGuard.updateConfig(context) { current ->
                val others = apps.toSet() - current.pushProviders - context.packageName
                added = (others - current.protectedApps).size
                current.copy(protectedApps = current.protectedApps + others)
            }
            if (saved) context.getString(R.string.ui_import_done, added) else context.getString(R.string.ui_import_invalid)
        }
    } catch (e: Exception) { context.getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (out.size() < max) { val n = read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) }
        return out.toByteArray()
    }
}
