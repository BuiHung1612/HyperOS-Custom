package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class WhitelistGuardTest {
    private val required = SettingsGuard.MICROG
    private class Store(var value: String?) : WhitelistGuard.Store {
        var allowed = true
        var accepted = true
        var readFails = false
        var writeFails = false
        var permissionCheckFails = false
        var verifyReadFails = false
        var readBack: String? = null
        var onSecondRead: (() -> Unit)? = null
        var writes = 0
        var reads = 0
        override fun read(): String? {
            reads++
            if (reads == 2) onSecondRead?.invoke()
            if (readFails || (writes > 0 && verifyReadFails)) throw SecurityException()
            return if (writes > 0 && readBack != null) readBack else value
        }
        override fun canWrite(): Boolean {
            if (permissionCheckFails) throw SecurityException()
            return allowed
        }
        override fun write(value: String): Boolean {
            writes++
            if (writeFails) throw SecurityException()
            if (accepted) this.value = value
            return accepted
        }
    }
    private fun expect(store: Store, state: WhitelistGuard.State, writes: Int = 0, target: String = required) {
        val outcome = WhitelistGuard.repair(store, setOf(target))
        assertEquals(state, outcome.state)
        assertEquals(writes, store.writes)
        assertEquals(state in listOf(WhitelistGuard.State.PRESENT, WhitelistGuard.State.REPAIRED), outcome.success)
        assertEquals(state == WhitelistGuard.State.REPAIRED, outcome.changed)
    }
    @Test fun missingAndEmptyNeverWrite() {
        expect(Store(null), WhitelistGuard.State.MISSING)
        for (empty in listOf("", " ", ", ,,,")) expect(Store(empty), WhitelistGuard.State.EMPTY)
    }
    @Test fun incompatibleFormatsNeverWrite() {
        for (invalid in listOf("[]", "null", "one.two;three.four", "one.two,{}"))
            expect(Store(invalid), WhitelistGuard.State.UNSUPPORTED_FORMAT)
    }
    @Test fun repairPreservesPackagesAndDeduplicates() {
        val store = Store("com.existing.one, com.existing.two,com.existing.one")
        expect(store, WhitelistGuard.State.REPAIRED, 1)
        assertEquals("com.existing.one,com.existing.two,$required", store.value)
        expect(store, WhitelistGuard.State.PRESENT, 1)
    }
    @Test fun presentDoesNotNeedWritePermission() {
        expect(Store("com.existing.one, $required").apply { allowed = false }, WhitelistGuard.State.PRESENT)
    }
    @Test fun permissionAndReadErrorsNeverWrite() {
        expect(Store("one.two").apply { allowed = false }, WhitelistGuard.State.PERMISSION_DENIED)
        expect(Store("one.two").apply { readFails = true }, WhitelistGuard.State.READ_FAILED)
    }
    @Test fun failedWritesNeverConfirmRepair() {
        expect(Store("one.two").apply { accepted = false }, WhitelistGuard.State.WRITE_REJECTED, 1)
        expect(Store("one.two").apply { writeFails = true }, WhitelistGuard.State.WRITE_FAILED, 1)
    }
    @Test fun readBackMustContainTargetAndOriginals() {
        expect(Store("one.two").apply { readBack = "one.two" }, WhitelistGuard.State.VERIFY_FAILED, 1)
        expect(Store("one.two").apply { readBack = required }, WhitelistGuard.State.VERIFY_FAILED, 1)
        expect(Store("one.two").apply { readBack = "" }, WhitelistGuard.State.VERIFY_FAILED, 1)
        expect(Store("one.two").apply { readBack = "one.two,$required,{}" }, WhitelistGuard.State.VERIFY_FAILED, 1)
        expect(Store("one.two").apply { verifyReadFails = true }, WhitelistGuard.State.READ_FAILED, 1)
    }
    @Test fun invalidRequiredPackageNeverWrites() {
        for (invalid in listOf("", "bad,package", " bad.pkg", "bad"))
            expect(Store("one.two"), WhitelistGuard.State.INVALID_PACKAGE, target = invalid)
    }
    @Test fun guardAndProviderAreRepairedInOneWrite() {
        val store = Store("one.two")
        val result = WhitelistGuard.repair(store, linkedSetOf(required, "com.slowbuild.hyperoscustom"))
        assertTrue(result.success)
        assertEquals(1, store.writes)
        assertEquals("one.two,$required,com.slowbuild.hyperoscustom", store.value)
    }
    @Test fun matchingIsExact() {
        assertTrue(WhitelistGuard.contains("one.two, $required ", required))
        assertFalse(WhitelistGuard.contains("x$required", required))
        assertFalse(WhitelistGuard.contains(null, required))
    }
    @Test fun emptyOrPartlyInvalidRequiredSetNeverWrites() {
        for (items in listOf(emptySet(), setOf(required, "bad,package"))) {
            val store = Store("one.two")
            val outcome = WhitelistGuard.repair(store, items)
            assertEquals(WhitelistGuard.State.INVALID_PACKAGE, outcome.state)
            assertEquals("one.two", outcome.value)
            assertEquals(0, store.writes)
        }
    }
    @Test fun permissionCheckExceptionNeverWrites() {
        expect(Store("one.two").apply { permissionCheckFails = true }, WhitelistGuard.State.WRITE_FAILED)
    }
    @Test fun concurrentAdditionsAndReorderingPassReadBackWithoutLosingOriginals() {
        val store = Store("one.two,three.four").apply { readBack = "$required,new.entry,three.four,one.two" }
        val outcome = WhitelistGuard.repair(store, setOf(required))
        assertEquals(WhitelistGuard.State.REPAIRED, outcome.state)
        assertEquals(store.readBack, outcome.value)
        assertEquals(1, store.writes)
    }
    @Test fun doesNotOverwriteAnExternalAdditionBetweenReadAndPrewriteCheck() {
        val store = Store("one.two")
        store.onSecondRead = { store.value = "one.two,new.app" }
        expect(store, WhitelistGuard.State.CHANGED_EXTERNALLY)
        assertEquals("one.two,new.app", store.value)
    }
    @Test fun detectsThatAnotherWriterAlreadyAddedTheRequiredPackage() {
        val store = Store("one.two")
        store.onSecondRead = { store.value = "one.two,$required" }
        expect(store, WhitelistGuard.State.PRESENT)
    }
    @Test fun nullOrFailedPrewriteReadCannotTriggerAWrite() {
        val missing = Store("one.two").also { store -> store.onSecondRead = { store.value = null } }
        expect(missing, WhitelistGuard.State.CHANGED_EXTERNALLY)
        val failed = Store("one.two").also { store -> store.onSecondRead = { throw SecurityException() } }
        expect(failed, WhitelistGuard.State.READ_FAILED)
    }
    @Test fun alreadyPresentDoesNotRewriteDuplicatesOrFormatting() {
        val original = " one.two, $required,one.two,, "
        val store = Store(original)
        val outcome = WhitelistGuard.repair(store, setOf(required))
        assertEquals(WhitelistGuard.State.PRESENT, outcome.state)
        assertEquals(original, outcome.value)
        assertEquals(0, store.writes)
    }
    @Test fun configuredItemsTrimDeduplicateAndPreserveOrder() {
        assertEquals(listOf(SettingsGuard.MICROG, SettingsGuard.GMS),
            SettingsGuard.parseItems(" ${SettingsGuard.MICROG},,${SettingsGuard.GMS},${SettingsGuard.MICROG} ").toList())
        for (value in listOf(null, "", " , , ")) assertTrue(SettingsGuard.parseItems(value).isEmpty())
    }
}
