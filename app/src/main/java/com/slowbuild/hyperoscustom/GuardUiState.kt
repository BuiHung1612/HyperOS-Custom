package com.slowbuild.hyperoscustom

internal data class GuardUiState(
    val enabled: Boolean = false,
    val persistent: Boolean = true,
    val canWrite: Boolean = false,
    val running: Boolean = false,
    val foreground: Boolean = false,
    val required: String = SettingsGuard.GMS,
    val providers: List<Provider> = emptyList(),
    val providerInstalled: Boolean = false,
    val key: String = "MILLET_NO_RESTRICT_APP",
    val whitelist: String? = null,
    val requiredPresent: Boolean = false,
    val selfWhitelisted: Boolean = false,
    val selfAutostart: AutostartStatusReader.Status = AutostartStatusReader.Status.UNKNOWN,
    val targetAutostart: AutostartStatusReader.Status = AutostartStatusReader.Status.UNKNOWN,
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
        fun off(s: AutostartStatusReader.Status) = s == AutostartStatusReader.Status.DISABLED || s == AutostartStatusReader.Status.PARTIAL
        return buildList {
            if (off(selfAutostart)) add(BuildConfig.APPLICATION_ID to selfName)
            providers.filter { it.installed && off(it.autostart) }.forEach { add(it.packageName to it.name) }
        }
    }
    val monitoringVerified get() = enabled && running && canWrite && requiredPresent && selfWhitelisted &&
        providerInstalled && selfAutostart == AutostartStatusReader.Status.ENABLED &&
        targetAutostart == AutostartStatusReader.Status.ENABLED && readError == null && observerError == null &&
        lastCheck > 0 && lastCheckSucceeded
}
internal data class Provider(val packageName: String, val name: String, val installed: Boolean,
    val autostart: AutostartStatusReader.Status, val present: Boolean)
internal data class ScannedApp(val packageName: String, val label: String, val status: AutostartStatusReader.Status)
