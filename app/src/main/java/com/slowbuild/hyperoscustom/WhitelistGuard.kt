package com.slowbuild.hyperoscustom

/** Pure repair policy. Missing or empty values never become an invented whitelist. */
internal object WhitelistGuard {
    interface Store {
        fun read(): String?
        fun canWrite(): Boolean
        fun write(value: String): Boolean
    }
    enum class State {
        PRESENT, REPAIRED, MISSING, EMPTY, UNSUPPORTED_FORMAT, READ_FAILED, PERMISSION_DENIED,
        WRITE_REJECTED, WRITE_FAILED, VERIFY_FAILED, INVALID_PACKAGE, CHANGED_EXTERNALLY, WRITE_DEFERRED,
        /** Entries were already present; the value was only touched so the framework loads it. */
        RELOADED
    }
    data class Outcome(val state: State, val value: String?) {
        val success get() = state == State.PRESENT || state == State.REPAIRED || state == State.RELOADED
        val changed get() = state == State.REPAIRED
    }
    private val packagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    fun repair(store: Store, required: Set<String>, allowWrite: () -> Boolean = { true }): Outcome {
        val current = try { store.read() } catch (_: RuntimeException) {
            return Outcome(State.READ_FAILED, null)
        } ?: return Outcome(State.MISSING, null)
        val packages = parse(current)
        if (packages.isEmpty()) return Outcome(State.EMPTY, current)
        if (!hasValidFormat(current)) return Outcome(State.UNSUPPORTED_FORMAT, current)
        if (required.isEmpty() || required.any { !packagePattern.matches(it) }) return Outcome(State.INVALID_PACKAGE, current)
        if (packages.containsAll(required)) return Outcome(State.PRESENT, current)
        try {
            if (!store.canWrite()) return Outcome(State.PERMISSION_DENIED, current)
        } catch (_: RuntimeException) { return Outcome(State.WRITE_FAILED, current) }
        val beforeWrite = try { store.read() } catch (_: RuntimeException) {
            return Outcome(State.READ_FAILED, null)
        }
        // Settings.System has no atomic compare-and-set for this key. Narrow the race window
        // and let the observer (or the next check) retry instead of writing a known-stale list.
        if (beforeWrite != current) {
            return if (hasValidFormat(beforeWrite) && parse(beforeWrite).containsAll(required))
                Outcome(State.PRESENT, beforeWrite) else Outcome(State.CHANGED_EXTERNALLY, beforeWrite)
        }
        if (!allowWrite()) return Outcome(State.WRITE_DEFERRED, beforeWrite)
        packages.addAll(required)
        try {
            if (!store.write(packages.joinToString(","))) return Outcome(State.WRITE_REJECTED, current)
        } catch (_: RuntimeException) { return Outcome(State.WRITE_FAILED, current) }
        return try {
            val verified = store.read()
            // Verify original entries too: another writer may have replaced our update.
            Outcome(if (hasValidFormat(verified) && parse(verified).containsAll(packages)) State.REPAIRED else State.VERIFY_FAILED, verified)
        } catch (_: RuntimeException) { Outcome(State.READ_FAILED, null) }
    }

    fun isValidPackage(value: String) = packagePattern.matches(value)
    fun hasValidFormat(value: String?) = parse(value).all(packagePattern::matches)
    fun contains(value: String?, packageName: String) = packageName.trim() in parse(value)
    private fun parse(value: String?) = value.orEmpty().split(',').map(String::trim)
        .filter(String::isNotEmpty).toCollection(linkedSetOf())
}
