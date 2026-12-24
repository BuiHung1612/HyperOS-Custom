package com.slowbuild.hyperoscustom

/** A separate, opt-in Xiaomi freezer filter. Only the examined ROM may create/write this key. */
internal object GameAllowlistGuard {
    const val KEY = "com.miui.game.allowlist"
    fun supported(device: String, incremental: String) =
        device == "manet" && incremental == "OS3.0.307.0.WNMCNXM"

    private fun validPackage(pkg: String) = '_' !in pkg && WhitelistGuard.isValidPackage(pkg)
    private fun parse(value: String?): List<String>? {
        if (value.isNullOrEmpty()) return emptyList()
        // Firmware splits on "_" without trimming. Reject ambiguous tokens; never normalize OEM entries.
        return value.split('_').takeIf { it.all(::validPackage) }
    }
    fun containsAll(value: String?, required: Set<String>): Boolean? {
        if (required.isEmpty() || !required.all(::validPackage)) return null
        return parse(value)?.containsAll(required)
    }

    fun repair(store: WhitelistGuard.Store, required: Set<String>, supported: Boolean,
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
        if (missing.isEmpty()) return outcome(WhitelistGuard.State.PRESENT, initial)
        // Only this verified key may be initialized when absent/empty, after an explicit opt-in.
        val next = (old + missing).joinToString("_")
        try {
            if (!store.canWrite()) return outcome(WhitelistGuard.State.PERMISSION_DENIED, initial)
        } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.WRITE_FAILED, initial)
        }
        val beforeWrite = try { store.read() } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.READ_FAILED, initial)
        }
        if (beforeWrite != initial) return outcome(WhitelistGuard.State.CHANGED_EXTERNALLY, beforeWrite)
        if (!allowWrite()) return outcome(WhitelistGuard.State.WRITE_DEFERRED, beforeWrite)
        try {
            if (!store.write(next)) return outcome(WhitelistGuard.State.WRITE_REJECTED, initial)
        } catch (_: RuntimeException) {
            return outcome(WhitelistGuard.State.WRITE_FAILED, initial)
        }
        return try {
            val verified = store.read()
            outcome(if (parse(verified)?.containsAll(old + missing) == true)
                WhitelistGuard.State.REPAIRED else WhitelistGuard.State.VERIFY_FAILED, verified)
        } catch (_: RuntimeException) {
            outcome(WhitelistGuard.State.READ_FAILED, null)
        }
    }
}
