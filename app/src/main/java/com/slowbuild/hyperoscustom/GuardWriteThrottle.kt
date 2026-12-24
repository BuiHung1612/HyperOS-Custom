package com.slowbuild.hyperoscustom

/** Single service worker: limit actual automatic writes per key, never healthy checks.
 * A failed write still consumes the slot. A user-requested check bypasses the delay.
 */
internal class GuardWriteThrottle(private val intervalMs: Long) {
    private val attemptedAt = mutableMapOf<String, Long>()

    fun acquire(key: String, elapsedMs: Long, manual: Boolean): Boolean {
        val previous = attemptedAt[key]
        if (!manual && previous != null && elapsedMs - previous < intervalMs) return false
        attemptedAt[key] = elapsedMs
        return true
    }
}
