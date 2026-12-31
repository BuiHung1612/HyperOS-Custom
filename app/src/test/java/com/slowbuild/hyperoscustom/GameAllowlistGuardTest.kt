package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class GameAllowlistGuardTest {
    private val required = linkedSetOf("com.google.android.gms", "app.revanced.android.gms")
    private class Store(var value: String?) : WhitelistGuard.Store {
        var writable = true
        var writes = 0
        var reads = 0
        var secondRead: (() -> Unit)? = null
        var accepted = true
        var overrideAfterWrite: String? = null
        override fun read(): String? {
            reads++
            if (reads == 2) secondRead?.invoke()
            return if (writes > 0 && overrideAfterWrite != null) overrideAfterWrite else value
        }
        override fun canWrite() = writable
        override fun write(value: String): Boolean {
            writes++
            if (accepted) this.value = value
            return accepted
        }
    }

    @Test fun exactVerifiedRomOnly() {
        assertTrue(GameAllowlistGuard.supported("manet", "OS3.0.307.0.WNMCNXM"))
        assertFalse(GameAllowlistGuard.supported("manet", "OS3.0.308.0.WNMCNXM"))
        assertFalse(GameAllowlistGuard.supported("other", "OS3.0.307.0.WNMCNXM"))
        val store = Store(null)
        assertEquals(WhitelistGuard.State.UNSUPPORTED_FORMAT, GameAllowlistGuard.repair(store, required, false).state)
        assertEquals(0, store.writes)
        assertEquals(0, store.reads)
    }
    @Test fun verifiedAbsentKeyCanBeCreatedAndIsIdempotent() {
        for (initial in listOf(null, "")) {
            val store = Store(initial)
            assertTrue(GameAllowlistGuard.repair(store, required, true).changed)
            assertEquals("com.google.android.gms_app.revanced.android.gms", store.value)
            assertEquals(WhitelistGuard.State.PRESENT, GameAllowlistGuard.repair(store, required, true).state)
            assertEquals(1, store.writes)
        }
    }
    @Test fun authenticExistingEntriesPreserved() {
        val store = Store("org.example.game_org.example.game_app.revanced.android.gms")
        assertTrue(GameAllowlistGuard.repair(store, required, true).changed)
        assertEquals("org.example.game_org.example.game_app.revanced.android.gms_com.google.android.gms", store.value)
    }
    @Test fun ambiguousAndUnsupportedFormatNeverWritten() {
        for (value in listOf("com.app.one,com.app.two", "com.app.one_ com.app.two", "com.app.one__com.app.two", "_com.app.one")) {
            val store = Store(value)
            assertEquals(WhitelistGuard.State.UNSUPPORTED_FORMAT, GameAllowlistGuard.repair(store, required, true).state)
            assertEquals(0, store.writes)
        }
        val store = Store(null)
        assertEquals(WhitelistGuard.State.INVALID_PACKAGE, GameAllowlistGuard.repair(store, setOf("com.app_name.x"), true).state)
        assertEquals(WhitelistGuard.State.INVALID_PACKAGE, GameAllowlistGuard.repair(store, emptySet(), true).state)
        assertEquals(0, store.writes)
    }
    @Test fun trailingUnderscoreFromReloadIsNotAnEntry() {
        val healthy = Store(required.joinToString("_") + "_")
        assertEquals(WhitelistGuard.State.PRESENT, GameAllowlistGuard.repair(healthy, required, true).state)
        assertEquals(0, healthy.writes)
        val partial = Store("org.example.game_")
        assertTrue(GameAllowlistGuard.repair(partial, required, true).changed)
        assertEquals("org.example.game_" + required.joinToString("_"), partial.value)
    }
    @Test fun reloadChangesTheStoredValueButNeverTheMembership() {
        val original = "org.example.game_" + required.joinToString("_")
        val store = Store(original)
        for (expected in listOf(original + "_", original)) {
            val outcome = GameAllowlistGuard.repair(store, required, true, reload = true)
            assertEquals(WhitelistGuard.State.RELOADED, outcome.state)
            assertTrue(outcome.success)
            assertFalse(outcome.changed)
            assertEquals(expected, store.value)
        }
        // A missing provider is a real repair, which notifies the framework by itself.
        val missing = Store("org.example.game")
        assertEquals(WhitelistGuard.State.REPAIRED, GameAllowlistGuard.repair(missing, required, true, reload = true).state)
        val throttled = Store(original)
        assertEquals(WhitelistGuard.State.PRESENT,
            GameAllowlistGuard.repair(throttled, required, true, reload = true) { false }.state)
        assertEquals(0, throttled.writes)
    }
    @Test fun failsClosedOnPermissionAndRaces() {
        val denied = Store(null).apply { writable = false }
        assertEquals(WhitelistGuard.State.PERMISSION_DENIED, GameAllowlistGuard.repair(denied, required, true).state)
        val race = Store("com.example.a").apply { secondRead = { value = "com.example.b" } }
        assertEquals(WhitelistGuard.State.CHANGED_EXTERNALLY, GameAllowlistGuard.repair(race, required, true).state)
        assertEquals(0, race.writes)
        val reject = Store(null).apply { accepted = false }
        assertEquals(WhitelistGuard.State.WRITE_REJECTED, GameAllowlistGuard.repair(reject, required, true).state)
    }
    @Test fun readBackMustPreserveAllEntries() {
        val store = Store("com.example.game").apply { overrideAfterWrite = required.joinToString("_") }
        assertEquals(WhitelistGuard.State.VERIFY_FAILED, GameAllowlistGuard.repair(store, required, true).state)
        assertFalse(GameAllowlistGuard.containsAll("com.google.android.gms", required)!!)
        assertNull(GameAllowlistGuard.containsAll("com.app.one,com.app.two", required))
        assertTrue(GameAllowlistGuard.containsAll(required.joinToString("_"), required)!!)
    }
}
