package com.slowbuild.hyperoscustom

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Shareable plain-text diagnostics. Only technical state: no package names beyond the push providers, no whitelist contents. */
internal object DiagnosticReport {
    data class Device(val appVersion: String, val androidRelease: String, val sdk: Int, val model: String, val rom: String)

    fun build(state: GuardUiState, device: Device, selfName: String): String {
        fun time(value: Long) = if (value == 0L) "never" else SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(value))
        fun yes(value: Boolean) = if (value) "yes" else "no"
        val whitelist = state.whitelist
        val format = when {
            whitelist == null -> "missing or unreadable"
            whitelist.replace(",", "").isBlank() -> "empty"
            WhitelistGuard.hasValidFormat(whitelist) -> "comma-separated package list (${whitelist.split(',').count { it.isNotBlank() }} entries)"
            else -> "unrecognized format"
        }
        val known = state.providers.filter { it.packageName in SettingsGuard.KNOWN_PROVIDERS }
        val customCount = state.providers.size - known.size
        return buildString {
            appendLine("$selfName ${device.appVersion}")
            appendLine("Android ${device.androidRelease} (API ${device.sdk}) · ${device.model}")
            appendLine("ROM build: ${device.rom}")
            appendLine()
            appendLine("Whitelist key: ${state.key}")
            appendLine("Key readable: ${yes(whitelist != null)}")
            appendLine("Whitelist format: $format")
            appendLine("Read problem: ${state.readError ?: "none"}")
            appendLine("Can modify system settings: ${yes(state.canWrite)}")
            appendLine("Guard whitelisted: ${yes(state.selfWhitelisted)} · Autostart: ${state.selfAutostart}")
            appendLine()
            if (state.providers.isEmpty()) appendLine("Push providers: none selected")
            known.forEach { appendLine("Provider ${it.packageName}: installed=${yes(it.installed)} autostart=${it.autostart} in whitelist=${yes(it.present)}") }
            if (customCount > 0) appendLine("Custom push services: $customCount")
            appendLine("Other protected apps: ${state.protectedApps.size}")
            appendLine()
            appendLine("Protection enabled: ${yes(state.enabled)} · service running: ${yes(state.running)} · foreground: ${yes(state.foreground)}")
            appendLine("Game allowlist opt-in: ${yes(state.gameAllowlistEnabled)} · verified ROM: ${yes(state.gameAllowlistSupported)}")
            appendLine("Game allowlist membership: ${state.gameAllowlistPresent?.let(::yes) ?: "unverified"}")
            known.forEach { appendLine("Provider ${it.packageName}: Android Doze exemption=${it.dozeExempt?.let(::yes) ?: "unverified"}") }
            appendLine("Observer problem: ${state.observerError ?: "none"}")
            appendLine("Monitoring verified: ${yes(state.monitoringVerified)}")
            appendLine("Last check: ${time(state.lastCheck)} (ok=${yes(state.lastCheckSucceeded)})")
            appendLine("Last success: ${time(state.lastSuccess)} · last repair: ${time(state.lastRepair)}")
            appendLine("Last error: ${state.lastError ?: "none"}${if (state.lastErrorTime > 0) " at ${time(state.lastErrorTime)}" else ""}")
            appendLine("Stop history: ${if (state.stopHistory.isEmpty()) "none recorded" else ""}")
            state.stopHistory.forEach { appendLine("  $it") }
        }
    }
}
