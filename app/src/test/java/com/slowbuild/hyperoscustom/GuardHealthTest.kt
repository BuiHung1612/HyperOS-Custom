package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test
import com.slowbuild.hyperoscustom.AutostartStatusReader.Status as S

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
    @Test fun defaultAndHistoricalSuccessCannotImplyCurrentHealth() {
        assertFalse(GuardUiState().monitoringVerified)
        assertFalse(healthy.copy(lastCheck = -1).monitoringVerified)
        assertFalse(healthy.copy(lastCheck = 0, lastSuccess = 100, lastRepair = 100).monitoringVerified)
        assertFalse(healthy.copy(lastCheckSucceeded = false, lastSuccess = 100).monitoringVerified)
        assertFalse(healthy.copy(readError = "").monitoringVerified)
        assertFalse(healthy.copy(observerError = "").monitoringVerified)
    }
    @Test fun foregroundNotificationAndHistoricalStopAreNotHealthProof() {
        assertTrue(healthy.copy(persistent = false, foreground = false, lastStop = "old stop").monitoringVerified)
        assertFalse(healthy.copy(running = false, foreground = true).monitoringVerified)
    }
    @Test fun vendorModeMatrixOnlyAcceptsKnownAllowedOrIgnoredPairs() {
        val modes = listOf(null, -1, 0, 1, 2, 3, 4)
        for (primary in modes) for (secondary in modes) {
            val expected = when (primary to secondary) {
                0 to 0 -> AutostartStatusReader.Status.ENABLED
                1 to 1 -> AutostartStatusReader.Status.DISABLED
                0 to 1, 1 to 0 -> AutostartStatusReader.Status.PARTIAL
                else -> AutostartStatusReader.Status.UNKNOWN
            }
            assertEquals("AppOps $primary/$secondary", expected, AutostartStatusReader.combine(primary, secondary))
        }
    }
}

class AutostartAlertTest {
    @Test fun alertsOnlyOnNewTransitionsToBad() {
        assertEquals(setOf("a"), AutostartAlert.newlyBad(emptySet(), setOf("a")))
        assertEquals(emptySet<String>(), AutostartAlert.newlyBad(setOf("a"), setOf("a")))
        assertEquals(setOf("b"), AutostartAlert.newlyBad(setOf("a"), setOf("a", "b")))
        assertEquals(emptySet<String>(), AutostartAlert.newlyBad(setOf("a", "b"), setOf("b")))
        assertEquals(setOf("a"), AutostartAlert.newlyBad(emptySet(), setOf("a")))
    }
    @Test fun offListIgnoresUnknownAndUninstalled() {
        val state = GuardUiState(selfAutostart = S.DISABLED, providers = listOf(
            Provider("p.off", "Off", true, S.PARTIAL, true), Provider("p.unknown", "U", true, S.UNKNOWN, true),
            Provider("p.gone", "Gone", false, S.DISABLED, false), Provider("p.ok", "Ok", true, S.ENABLED, true)))
        assertEquals(listOf(BuildConfig.APPLICATION_ID to "Me", "p.off" to "Off"), state.autostartOff("Me"))
        assertTrue(GuardUiState(selfAutostart = S.UNKNOWN).autostartOff("Me").isEmpty())
    }
}
