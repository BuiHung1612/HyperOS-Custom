package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class GuardConfigTest {
    @Test fun legacyDefaultRemainsGoogle() {
        for (value in listOf(null, " , ")) {
            val config = GuardConfig.fromStored("key", value, null)
            assertEquals(setOf(SettingsGuard.GMS), config.pushProviders)
            assertTrue(config.protectedApps.isEmpty())
        }
    }

    @Test fun mixedLegacyListKeepsAllEntriesWithoutGuessingCustomProviders() {
        val config = GuardConfig.fromStored("key", "com.car.app, ${SettingsGuard.MICROG}, custom.test.push", null)
        assertEquals(setOf(SettingsGuard.MICROG), config.pushProviders)
        assertEquals(setOf("com.car.app", "custom.test.push"), config.protectedApps)
        val ambiguous = GuardConfig.fromStored("key", "custom.test.push", null)
        assertTrue(ambiguous.pushProviders.isEmpty())
        assertEquals(setOf("custom.test.push"), ambiguous.protectedApps)
    }

    @Test fun storedRolesAreExplicitIncludingAnEmptyProviderList() {
        val config = GuardConfig.fromStored("key", "custom.test.push,com.car.app", "custom.test.push")
        assertEquals(setOf("custom.test.push"), config.pushProviders)
        assertEquals(setOf("com.car.app"), config.protectedApps)
        val noProviders = GuardConfig.fromStored("key", SettingsGuard.GMS, "")
        assertTrue(noProviders.pushProviders.isEmpty())
        assertEquals(setOf(SettingsGuard.GMS), noProviders.protectedApps)
        assertTrue(GuardConfig.fromStored("key", "", "").packages.isEmpty())
    }
}
