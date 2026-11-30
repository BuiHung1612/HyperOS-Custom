package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class GuardHealthTest {
    private val healthy = GuardUiState(enabled = true, running = true, canWrite = true, requiredPresent = true,
        selfWhitelisted = true, providerInstalled = true, selfAutostart = AutostartStatusReader.Status.ENABLED,
        targetAutostart = AutostartStatusReader.Status.ENABLED, lastCheck = 100, lastCheckSucceeded = true)
    @Test fun configuredIsNotRunning() {
        assertTrue(healthy.monitoringVerified)
        assertFalse(healthy.copy(running = false).monitoringVerified)
        assertFalse(healthy.copy(enabled = false).monitoringVerified)
    }
    @Test fun allAutostartUncertaintyPreventsGreen() {
        for (status in AutostartStatusReader.Status.entries.filter { it != AutostartStatusReader.Status.ENABLED }) {
            assertFalse(healthy.copy(selfAutostart = status).monitoringVerified)
            assertFalse(healthy.copy(targetAutostart = status).monitoringVerified)
        }
    }
    @Test fun missingPermissionsValuesOrSuccessfulCheckPreventGreen() {
        listOf(healthy.copy(canWrite = false), healthy.copy(requiredPresent = false),
            healthy.copy(selfWhitelisted = false), healthy.copy(providerInstalled = false),
            healthy.copy(lastCheck = 0), healthy.copy(lastCheckSucceeded = false),
            healthy.copy(readError = "error"), healthy.copy(observerError = "error")).forEach {
            assertFalse(it.monitoringVerified)
        }
    }
    @Test fun historicalErrorSurvivesRecoveryWithoutMakingCurrentStateFail() {
        assertTrue(healthy.copy(lastError = "previous failure", lastErrorTime = 50).monitoringVerified)
    }
    @Test fun vendorModesNeverGuessWhenEitherIsUnreadable() {
        assertEquals(AutostartStatusReader.Status.ENABLED, AutostartStatusReader.combine(0, 0))
        assertEquals(AutostartStatusReader.Status.DISABLED, AutostartStatusReader.combine(1, 1))
        assertEquals(AutostartStatusReader.Status.PARTIAL, AutostartStatusReader.combine(0, 1))
        assertEquals(AutostartStatusReader.Status.PARTIAL, AutostartStatusReader.combine(1, 0))
        for (modes in listOf(null to 0, 0 to null, 0 to 3, 2 to 0, null to null))
            assertEquals(AutostartStatusReader.Status.UNKNOWN, AutostartStatusReader.combine(modes.first, modes.second))
    }
}

class ShizukuCommandTest {
    @org.junit.Test fun buildsBothAutostartOpsAndRejectsInjection() {
        assertEquals("appops set a.b 10008 allow; appops set a.b 10053 allow", ShizukuHelper.command(listOf("a.b")))
        assertNull(ShizukuHelper.command(listOf("a.b; rm -rf /", "nodots", "")))
        assertEquals("appops set a.b 10008 allow; appops set a.b 10053 allow",
            ShizukuHelper.command(listOf("a.b", "x y.z; id")))
    }
}
