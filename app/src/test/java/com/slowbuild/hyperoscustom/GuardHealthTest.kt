package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test
import com.slowbuild.hyperoscustom.AutostartStatusReader.Status as S

class GuardHealthTest {
    private val provider = GuardedApp(SettingsGuard.MICROG, "microG RE", true, S.ENABLED, true)
    private val healthy = GuardUiState(enabled = true, running = true, canWrite = true, providers = listOf(provider),
        selfWhitelisted = true, selfAutostart = S.ENABLED, lastCheck = 100, lastCheckSucceeded = true)
    @Test fun optionalGameLayerMustBeVerifiedWhenEnabled() {
        assertTrue(healthy.monitoringVerified)
        assertFalse(healthy.copy(gameAllowlistEnabled = true).monitoringVerified)
        assertFalse(healthy.copy(gameAllowlistEnabled = true, gameAllowlistSupported = true, gameAllowlistPresent = false).monitoringVerified)
        assertTrue(healthy.copy(gameAllowlistEnabled = true, gameAllowlistSupported = true, gameAllowlistPresent = true).monitoringVerified)
        assertFalse(healthy.copy(gameAllowlistEnabled = true, gameAllowlistSupported = false, gameAllowlistPresent = true).monitoringVerified)
    }

    @Test fun configuredIsNotRunning() {
        assertTrue(healthy.monitoringVerified)
        assertFalse(healthy.copy(running = false).monitoringVerified)
        assertFalse(healthy.copy(enabled = false).monitoringVerified)
    }
    @Test fun allAutostartUncertaintyPreventsGreen() {
        for (status in AutostartStatusReader.Status.entries.filter { it != AutostartStatusReader.Status.ENABLED }) {
            assertFalse(healthy.copy(selfAutostart = status).monitoringVerified)
            assertFalse(healthy.copy(providers = listOf(provider.copy(autostart = status))).monitoringVerified)
        }
    }
    @Test fun missingPermissionsValuesOrSuccessfulCheckPreventGreen() {
        listOf(healthy.copy(canWrite = false), healthy.copy(providers = listOf(provider.copy(present = false))),
            healthy.copy(selfWhitelisted = false), healthy.copy(providers = listOf(provider.copy(installed = false))),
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
    @Test fun onlyAnOpMissingFromTheRomFallsBackToThePrimaryMode() {
        fun read(cause: Throwable) = AutostartStatusReader.readMode(ifMissing = 0) {
            throw java.lang.reflect.InvocationTargetException(cause)
        }
        assertEquals(0, read(IllegalArgumentException("Bad operation #10053")))
        assertEquals(null, read(SecurityException()))
        assertEquals(1, AutostartStatusReader.readMode(ifMissing = 0) { 1 })
        assertEquals(null, AutostartStatusReader.readMode { throw IllegalStateException() })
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
    @Test fun ordinaryAppsCannotStandInForPushServicesOrPoisonTheirAutostartVerdict() {
        val ordinary = GuardedApp("car.example.connect", "Car app", false, S.UNKNOWN, true)
        assertFalse(healthy.copy(providers = emptyList(), protectedApps = listOf(ordinary)).monitoringVerified)
        assertTrue(healthy.copy(protectedApps = listOf(ordinary)).monitoringVerified)
        assertTrue(healthy.copy(providers = listOf(provider.copy(packageName = "custom.example.push"))).monitoringVerified)
        assertFalse(healthy.copy(protectedApps = listOf(ordinary.copy(present = false))).monitoringVerified)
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
    private val google = SettingsGuard.GMS
    private val revanced = SettingsGuard.MICROG

    @Test fun onlyNewBadPackagesProduceIndependentAlerts() {
        val bad = mapOf(google to S.DISABLED)
        assertEquals(setOf(google), AutostartAlert.plan(emptySet(), emptySet(), bad).alert)
        assertTrue(AutostartAlert.plan(setOf(google), setOf(google), bad).alert.isEmpty())
        val both = bad + (revanced to S.PARTIAL)
        val plan = AutostartAlert.plan(setOf(google), setOf(google), both)
        assertEquals(setOf(revanced), plan.alert)
        assertTrue(plan.clear.isEmpty())
        assertNotEquals(AutostartAlert.tag(google), AutostartAlert.tag(revanced))
    }

    @Test fun recoveryCancelsOnlyThatPackagesAlert() {
        val previous = setOf(google, revanced)
        val plan = AutostartAlert.plan(previous, previous, mapOf(google to S.ENABLED, revanced to S.PARTIAL))
        assertEquals(setOf(google), plan.clear)
        assertTrue(plan.alert.isEmpty())
        assertEquals(setOf(revanced), plan.stillReported)
    }

    @Test fun legacyAggregateIsSplitSilentlyExceptForNewFailures() {
        val plan = AutostartAlert.plan(setOf(google), emptySet(),
            mapOf(google to S.DISABLED, revanced to S.PARTIAL), setOf(google))
        assertEquals(setOf(revanced), plan.alert)
        assertEquals(setOf(google), plan.recoverSilently)
        assertTrue(plan.clear.isEmpty())
    }

    @Test fun unknownDoesNotProveFailureOrRecovery() {
        val alerted = setOf(revanced)
        val unknown = AutostartAlert.plan(alerted, alerted, mapOf(revanced to S.UNKNOWN))
        assertEquals(alerted, unknown.clear)
        assertEquals(alerted, unknown.stillReported)
        assertTrue(AutostartAlert.plan(unknown.stillReported, emptySet(), mapOf(revanced to S.DISABLED)).alert.isEmpty())
        val recovered = AutostartAlert.plan(unknown.stillReported, emptySet(), mapOf(revanced to S.ENABLED))
        assertTrue(recovered.stillReported.isEmpty())
        assertEquals(alerted, AutostartAlert.plan(recovered.stillReported, emptySet(), mapOf(revanced to S.DISABLED)).alert)
    }

    @Test fun temporarilyHiddenUnknownAlertCanReturnSilently() {
        val prior = setOf(revanced)
        val plan = AutostartAlert.plan(prior, emptySet(), mapOf(revanced to S.DISABLED), prior)
        assertTrue(plan.alert.isEmpty())
        assertEquals(prior, plan.recoverSilently)
        val dismissed = AutostartAlert.plan(prior, emptySet(), mapOf(revanced to S.DISABLED))
        assertTrue(dismissed.recoverSilently.isEmpty())
    }
    @Test fun staleOrForeignPackageCannotRouteToOtherApps() {
        assertTrue(NotificationRouting.allowed(google, "com.guard.app", setOf(google, revanced)))
        assertTrue(NotificationRouting.allowed(revanced, "com.guard.app", setOf(google, revanced)))
        assertTrue(NotificationRouting.allowed("com.guard.app", "com.guard.app", emptySet()))
        assertFalse(NotificationRouting.allowed(google, "com.guard.app", setOf(revanced)))
        assertFalse(NotificationRouting.allowed("bad package", "com.guard.app", setOf("bad package")))
    }
    @Test fun offListIgnoresUnknownAndUninstalled() {
        val state = GuardUiState(selfAutostart = S.DISABLED, providers = listOf(
            GuardedApp("p.off", "Off", true, S.PARTIAL, true), GuardedApp("p.unknown", "U", true, S.UNKNOWN, true),
            GuardedApp("p.gone", "Gone", false, S.DISABLED, false), GuardedApp("p.ok", "Ok", true, S.ENABLED, true)))
        assertEquals(listOf(BuildConfig.APPLICATION_ID to "Me", "p.off" to "Off"), state.autostartOff("Me"))
        assertTrue(GuardUiState(selfAutostart = S.UNKNOWN).autostartOff("Me").isEmpty())
    }
}
