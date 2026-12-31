package com.slowbuild.hyperoscustom

/** A separate, opt-in Xiaomi freezer filter. Only the examined ROM may create/write this key. */
internal object GameAllowlistGuard {
    const val KEY = "com.miui.game.allowlist"
    fun supported(device: String, incremental: String) =
        device == "manet" && incremental == "OS3.0.307.0.WNMCNXM"

    private fun validPackage(pkg: String) = '_' !in pkg && WhitelistGuard.isValidPackage(pkg)
    private fun parse(value: String?): List<String>? {
        if (value.isNullOrEmpty()) return emptyList()
        // Firmware splits on "_" without trimming, and Java's split drops trailing empty tokens.
        // Reject every other ambiguous token; never normalize OEM entries.
        val entries = value.trimEnd('_')
        if (entries.isEmpty()) return emptyList()
        return entries.split('_').takeIf { it.all(::validPackage) }
    }
    fun containsAll(value: String?, required: Set<String>): Boolean? {
        if (required.isEmpty() || !required.all(::validPackage)) return null
        return parse(value)?.containsAll(required)
    }

    /**
     * The framework loads this key only from its observer, not at boot, and an unchanged PUT does not notify.
     * [reload] therefore toggles one trailing "_": the stored string changes, the membership does not.
     */
    fun repair(store: WhitelistGuard.Store, required: Set<String>, supported: Boolean, reload: Boolean = false,
        allowWrite: () -> Boolean = { true }): WhitelistGuard.Outcome {
        fun outcome(state: WhitelistGuard.State, value: String?) = WhitelistGuard.Outcome(state, value)
        if (!supported) return outcome(WhitelistGuard.State.UNSUPPORTED_FORMAT, null)
        if (required.isEmpty() || !required.all(::validPackage))
            return outcome(WhitelistGuard.State.INVALID_PACKAGE, null)
        val initial = try { store.read() } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.READ_FAILED, null)
        }
        val old = parse(initial) ?: return outcome(WhitelistGuard.State.UNSUPPORTED_FORMAT, initial)
        val missing = required - old.toSet()
        if (missing.isEmpty() && !reload) return outcome(WhitelistGuard.State.PRESENT, initial)
        // Only this verified key may be initialized when absent/empty, after an explicit opt-in.
        val next = if (missing.isNotEmpty()) (old + missing).joinToString("_")
            else if (initial.orEmpty().endsWith('_')) initial.orEmpty().dropLast(1) else initial + "_"
        try {
            if (!store.canWrite()) return outcome(WhitelistGuard.State.PERMISSION_DENIED, initial)
        } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.WRITE_FAILED, initial)
        }
        val beforeWrite = try { store.read() } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.READ_FAILED, initial)
        }
        if (beforeWrite != initial) return outcome(WhitelistGuard.State.CHANGED_EXTERNALLY, beforeWrite)
        // A throttled reload is retried by the next check; the entries themselves are present.
        if (!allowWrite()) return outcome(if (missing.isEmpty()) WhitelistGuard.State.PRESENT
            else WhitelistGuard.State.WRITE_DEFERRED, beforeWrite)
        try {
            if (!store.write(next)) return outcome(WhitelistGuard.State.WRITE_REJECTED, initial)
        } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.WRITE_FAILED, initial)
        }
        return try {
            val verified = store.read()
            outcome(if (parse(verified)?.containsAll(old + missing) != true) WhitelistGuard.State.VERIFY_FAILED
                else if (missing.isEmpty()) WhitelistGuard.State.RELOADED else WhitelistGuard.State.REPAIRED, verified)
        } catch (_: RuntimeException) {
            outcome(WhitelistGuard.State.READ_FAILED, null)
        }
    }
}
