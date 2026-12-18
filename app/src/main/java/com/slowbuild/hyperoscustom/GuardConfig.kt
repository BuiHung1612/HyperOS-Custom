package com.slowbuild.hyperoscustom

/** The whitelist still covers both groups, but only explicitly selected providers count as push services. */
internal data class GuardConfig(val key: String, val pushProviders: Set<String>, val protectedApps: Set<String>) {
    val packages: Set<String> get() = pushProviders + protectedApps

    companion object {
        fun fromStored(key: String, itemsValue: String?, providersValue: String?): GuardConfig {
            val parsed = SettingsGuard.parseItems(itemsValue)
            val items = if (parsed.isEmpty() && providersValue == null) setOf(SettingsGuard.GMS) else parsed
            // In old data, a custom provider and an ordinary app were indistinguishable. Keep both
            // protected, and let the user explicitly identify any custom provider in Advanced options.
            val providers = if (providersValue == null) items.filterTo(linkedSetOf()) { it in SettingsGuard.KNOWN_PROVIDERS }
                else SettingsGuard.parseItems(providersValue)
            return GuardConfig(key, providers, items - providers)
        }
    }
}
