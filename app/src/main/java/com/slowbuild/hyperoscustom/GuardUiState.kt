package com.slowbuild.hyperoscustom

internal data class GuardUiState(
    val enabled: Boolean = false,
    val persistent: Boolean = true,
    val canWrite: Boolean = false,
    val running: Boolean = false,
    val foreground: Boolean = false,
    val providers: List<GuardedApp> = emptyList(),
    val protectedApps: List<GuardedApp> = emptyList(),
    val key: String = "MILLET_NO_RESTRICT_APP",
    val whitelist: String? = null,
    val selfWhitelisted: Boolean = false,
    val selfAutostart: AutostartStatusReader.Status = AutostartStatusReader.Status.UNKNOWN,
    val readError: String? = null,
    val observerError: String? = null,
    val lastCheck: Long = 0,
    val lastCheckSucceeded: Boolean = false,
    val lastErrorTime: Long = 0,
    val lastSuccess: Long = 0,
    val lastRepair: Long = 0,
    val lastError: String? = null,
    val lastStop: String? = null,
    val stopHistory: List<String> = emptyList(),
) {
    /** Apps (package to display name) whose Autostart is known to be off; Unknown is never treated as off. */
    fun autostartOff(selfName: String): List<Pair<String, String>> {
        return buildList {
            if (selfAutostart.isOff) add(BuildConfig.APPLICATION_ID to selfName)
            (providers + protectedApps).filter { it.installed && it.autostart.isOff }.forEach { add(it.packageName to it.name) }
        }
    }
    val requiredPresent get() = (providers + protectedApps).all { it.present }
    val providersHealthy get() = providers.isNotEmpty() && providers.all {
        it.present && it.installed && it.autostart == AutostartStatusReader.Status.ENABLED
    }
    val monitoringVerified get() = enabled && running && canWrite && requiredPresent && selfWhitelisted &&
        providersHealthy && selfAutostart == AutostartStatusReader.Status.ENABLED && readError == null &&
        observerError == null && lastCheck > 0 && lastCheckSucceeded
}
internal data class GuardedApp(val packageName: String, val name: String, val installed: Boolean,
    val autostart: AutostartStatusReader.Status, val present: Boolean)
internal data class ScannedApp(val packageName: String, val label: String, val status: AutostartStatusReader.Status)
