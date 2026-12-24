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
    val gameAllowlistEnabled: Boolean = false,
    val gameAllowlistSupported: Boolean = false,
    val gameAllowlistPresent: Boolean? = null,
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
        observerError == null && lastCheck > 0 && lastCheckSucceeded &&
        (!gameAllowlistEnabled || (gameAllowlistSupported && gameAllowlistPresent == true))
}
internal data class GuardedApp(val packageName: String, val name: String, val installed: Boolean,
    val autostart: AutostartStatusReader.Status, val present: Boolean, val dozeExempt: Boolean? = null)
internal data class ScannedApp(val packageName: String, val label: String, val status: AutostartStatusReader.Status)


/** A typed, time-scoped check result. Never converted into the transient UI toast queue. */
internal enum class CheckFeedbackKind { SUCCESS, NEUTRAL, ERROR }
internal data class InlineCheckFeedback(
    val message: String,
    val kind: CheckFeedbackKind,
    val at: Long = System.currentTimeMillis(),
)

/** New observations supersede a manual result. An old success must not hide current missing entries. */
internal fun currentCheckFeedback(state: GuardUiState, manual: InlineCheckFeedback?): InlineCheckFeedback? {
    val currentError = state.lastError?.takeIf {
        !state.lastCheckSucceeded && state.lastErrorTime > 0 && state.lastErrorTime >= state.lastCheck
    }
    val latest = maxOf(state.lastCheck, state.lastErrorTime)
    val livePresent = state.whitelist != null && state.readError == null && state.observerError == null &&
        state.requiredPresent && state.selfWhitelisted &&
        (!state.gameAllowlistEnabled || state.gameAllowlistPresent == true)
    if (manual != null && manual.at >= latest &&
        (manual.kind != CheckFeedbackKind.SUCCESS || (state.lastCheckSucceeded && livePresent))) return manual
    return currentError?.let { InlineCheckFeedback(it, CheckFeedbackKind.ERROR, state.lastErrorTime) }
        ?: state.readError?.takeIf { state.enabled }?.let { InlineCheckFeedback(it, CheckFeedbackKind.ERROR, latest) }
        ?: state.observerError?.takeIf { state.enabled }?.let { InlineCheckFeedback(it, CheckFeedbackKind.ERROR, latest) }
}
