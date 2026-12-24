package com.slowbuild.hyperoscustom

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtectionOverviewTest {
    private val google = GuardedApp(SettingsGuard.GMS, "Google", true,
        AutostartStatusReader.Status.UNKNOWN, false)
    @Test fun noProviderOrUninstalledProviderRequiresSelectionEvenWithPermission() {
        assertEquals(PrimaryProtectionAction.CHOOSE_PROVIDER, primaryProtectionAction(GuardUiState(canWrite = true)))
        assertEquals(PrimaryProtectionAction.CHOOSE_PROVIDER,
            primaryProtectionAction(GuardUiState(canWrite = true, providers = listOf(google.copy(installed = false)))))
    }
    @Test fun missingPermissionPrecedesEnableOrRepair() {
        for (enabled in listOf(false, true)) assertEquals(PrimaryProtectionAction.SETUP,
            primaryProtectionAction(GuardUiState(enabled = enabled, providers = listOf(google))))
    }
    @Test fun configuredProviderCanEnableOrCheckProtection() {
        assertEquals(PrimaryProtectionAction.ENABLE,
            primaryProtectionAction(GuardUiState(canWrite = true, providers = listOf(google))))
        assertEquals(PrimaryProtectionAction.CHECK,
            primaryProtectionAction(GuardUiState(canWrite = true, enabled = true, providers = listOf(google))))
    }
}
