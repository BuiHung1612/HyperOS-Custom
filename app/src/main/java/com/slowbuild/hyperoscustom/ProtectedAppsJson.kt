package com.slowbuild.hyperoscustom

import org.json.JSONArray
import org.json.JSONObject

/** Backup format for the Protected apps list: {"version":1,"protected":["pkg",...]}. */
internal object ProtectedAppsJson {
    const val MAX_BYTES = 64 * 1024

    fun export(packages: Collection<String>): String =
        JSONObject().put("version", 1).put("protected", JSONArray(packages.toList())).toString(2)

    /** Valid package names from [json], or null when it is not a backup file. Invalid entries are dropped. */
    fun parse(json: String): List<String>? = try {
        val array = JSONObject(json).getJSONArray("protected")
        (0 until array.length()).mapNotNull { array.optString(it).trim().takeIf(WhitelistGuard::isValidPackage) }.distinct()
    } catch (_: Exception) { null }
}
