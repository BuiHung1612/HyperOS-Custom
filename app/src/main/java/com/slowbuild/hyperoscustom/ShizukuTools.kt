package com.slowbuild.hyperoscustom

import android.content.Context

/** Optional extras that only run while Shizuku is READY; every function returns null/0 otherwise. */
internal object ShizukuTools {
    private val BUCKETS = mapOf(5 to "exempted", 10 to "active", 20 to "working set", 30 to "frequent", 40 to "rare", 45 to "restricted")

    /** Packages worth keeping alive: the push providers, the protected apps and this app. */
    fun targets(context: Context): List<String> =
        (SettingsGuard.getConfiguredRequiredItems(context) + context.packageName).filter(ShizukuHelper::isPackage)

    /** Pure; null for anything that is not a plain package name. */
    fun grantCommand(pkg: String, self: Boolean): String? {
        if (!ShizukuHelper.isPackage(pkg)) return null
        return buildList {
            add("appops set $pkg RUN_IN_BACKGROUND allow"); add("appops set $pkg RUN_ANY_IN_BACKGROUND allow")
            add("dumpsys deviceidle whitelist +$pkg"); add("am set-standby-bucket $pkg active")
            if (self) add("appops set $pkg WRITE_SETTINGS allow")
        }.joinToString("; ")
    }

    /** Background access, battery whitelist and active standby bucket. Returns how many packages were touched. */
    fun grant(context: Context): Int {
        val cmd = targets(context).mapNotNull { grantCommand(it, it == context.packageName) }.joinToString("; ")
        return if (cmd.isEmpty() || ShizukuHelper.shell(context, cmd) == null) 0 else targets(context).size
    }

    private val EXIT = Regex("timestamp=(\\S+ \\S+).*?reason=\\d+ \\(([^)]*)\\).*?description=(.*?) state=", RegexOption.DOT_MATCHES_ALL)

    /** Pure: the newest [max] exits from `dumpsys activity exit-info`, newest first, one line each. */
    fun parseExits(dump: String, max: Int = 3): List<String> =
        dump.split("ApplicationExitInfo #").drop(1).mapNotNull { block ->
            EXIT.find(block)?.let { m -> "${m.groupValues[1].substringBefore('.')}  ${m.groupValues[2].lowercase()}" +
                m.groupValues[3].trim().takeIf { it.isNotEmpty() && it != "null" }?.let { " ($it)" }.orEmpty() }
        }.sortedDescending().take(max) // timestamps are yyyy-MM-dd HH:mm:ss, so text order is time order

    fun bucketName(raw: String?): String {
        val n = raw?.trim()?.toIntOrNull() ?: return "unknown"
        return BUCKETS[n] ?: n.toString()
    }

    /** Why each protected app last stopped, and its standby bucket. Blocking. */
    fun report(context: Context): String = targets(context).joinToString("\n\n") { pkg ->
        val bucket = bucketName(ShizukuHelper.shell(context, "am get-standby-bucket $pkg"))
        val exits = ShizukuHelper.shell(context, "dumpsys activity exit-info $pkg")?.let { parseExits(it) }.orEmpty()
        "$pkg\nStandby: $bucket\n" + exits.ifEmpty { listOf("No recorded exits") }.joinToString("\n")
    }

    /** Heartbeat broadcasts sent as shell, which a normal app cannot send. */
    fun wakeFcm(context: Context): Boolean {
        if (SettingsGuard.GMS !in SettingsGuard.getConfiguredRequiredItems(context)) return false
        val cmd = listOf("com.google.android.gms", "com.google.android.gsf").flatMap { pkg ->
            listOf("GTALK_HEARTBEAT", "MCS_HEARTBEAT").map { "am broadcast -a com.google.android.intent.action.$it -p $pkg" } }.joinToString("; ")
        return ShizukuHelper.shell(context, cmd) != null
    }
}
