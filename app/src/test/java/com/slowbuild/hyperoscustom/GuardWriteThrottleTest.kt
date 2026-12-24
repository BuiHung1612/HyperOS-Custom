package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class GuardWriteThrottleTest {
    private val key = "MILLET_NO_RESTRICT_APP"
    private val providers = setOf("com.google.android.gms", "app.revanced.android.gms")
    private val other = "com.other.app"
    private class Store(var value: String?) : WhitelistGuard.Store {
        var writes = 0
        var reads = 0
        var writable = true
        var reject = false
        var beforeSecondRead: (() -> Unit)? = null
        override fun read(): String? {
            reads++
            if (reads == 2) beforeSecondRead?.invoke()
            return value
        }
        override fun canWrite() = writable
        override fun write(value: String): Boolean {
            writes++
            if (reject) return false
            this.value = value
            return true
        }
    }

    @Test fun screenPollRestoresDriftWithoutAnObserverAndBoundsRepeatedWrites() {
        val throttle = GuardWriteThrottle(30_000)
        val store = Store(other)
        fun poll(t: Long) = WhitelistGuard.repair(store, providers) { throttle.acquire(key, t, false) }
        assertTrue(poll(0).changed)
        assertEquals(1, store.writes)
        store.value = "$other,com.new.app" // OEM rebuild, without delivering a ContentObserver event
        for (t in listOf(1L, 400L, 5_000L, 29_999L)) {
            val result = poll(t)
            assertEquals(WhitelistGuard.State.WRITE_DEFERRED, result.state)
            assertFalse(result.success)
            assertFalse(result.changed)
            assertEquals("$other,com.new.app", store.value)
            assertEquals(1, store.writes)
        }
        assertTrue(poll(30_000).changed)
        assertEquals(2, store.writes)
        assertTrue(WhitelistGuard.contains(store.value, other))
        assertTrue(WhitelistGuard.contains(store.value, "com.new.app"))
        assertTrue(providers.all { WhitelistGuard.contains(store.value, it) })
        assertEquals(WhitelistGuard.State.PRESENT, poll(30_001).state)
        assertEquals(2, store.writes)
    }

    @Test fun healthyPollUsesOneReadAndNeverConsumesAWriteSlot() {
        val throttle = GuardWriteThrottle(30_000)
        val store = Store((providers + other).joinToString(","))
        assertEquals(WhitelistGuard.State.PRESENT, WhitelistGuard.repair(store, providers) {
            throttle.acquire(key, 0, false)
        }.state)
        assertEquals(1, store.reads)
        assertEquals(0, store.writes)
        store.value = other
        assertTrue(WhitelistGuard.repair(store, providers) { throttle.acquire(key, 1, false) }.changed)
    }

    @Test fun manualCheckBypassesCooldownButNextAutomaticWriteIsStillBounded() {
        val throttle = GuardWriteThrottle(30_000)
        assertTrue(throttle.acquire(key, 1000, false))
        assertFalse(throttle.acquire(key, 2000, false))
        assertTrue(throttle.acquire(key, 3000, true))
        assertFalse(throttle.acquire(key, 32000, false))
        assertTrue(throttle.acquire(key, 33000, false))
    }

    @Test fun failedWriteConsumesSlotButPermissionOrConcurrentChangeDoesNot() {
        val throttle = GuardWriteThrottle(30_000)
        val store = Store(other).apply { writable = false }
        fun poll(t: Long) = WhitelistGuard.repair(store, providers) { throttle.acquire(key, t, false) }
        assertEquals(WhitelistGuard.State.PERMISSION_DENIED, poll(0).state)
        store.writable = true
        store.reads = 0
        store.beforeSecondRead = { store.value = "com.new.app" }
        assertEquals(WhitelistGuard.State.CHANGED_EXTERNALLY, poll(1).state)
        assertEquals(0, store.writes)
        store.beforeSecondRead = null
        store.reject = true
        assertEquals(WhitelistGuard.State.WRITE_REJECTED, poll(2).state)
        assertEquals(1, store.writes)
        store.reject = false
        assertEquals(WhitelistGuard.State.WRITE_DEFERRED, poll(3).state)
        assertTrue(poll(30_002).changed)
        assertEquals(2, store.writes)
    }

    @Test fun optionalGameLayerHasIndependentSlotAndNeverLosesVendorEntries() {
        val throttle = GuardWriteThrottle(30_000)
        assertTrue(throttle.acquire(key, 0, false))
        val store = Store("com.old.game")
        fun poll(t: Long) = GameAllowlistGuard.repair(store, providers, true) {
            throttle.acquire(GameAllowlistGuard.KEY, t, false)
        }
        assertTrue(poll(0).changed)
        // The optional repair is independently limited, not starved by MILLET writes.
        store.value = "com.second.game"
        assertEquals(WhitelistGuard.State.WRITE_DEFERRED, poll(1000).state)
        assertFalse(poll(2000).success)
        assertTrue(poll(30_000).changed)
        assertTrue(store.value!!.startsWith("com.second.game_"))
        assertTrue(GameAllowlistGuard.containsAll(store.value, providers)!!)
    }
}
