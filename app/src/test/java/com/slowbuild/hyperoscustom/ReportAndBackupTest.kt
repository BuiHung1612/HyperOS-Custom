package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class ReportAndBackupTest {
    @Test fun backupRoundTripsAndDropsInvalidNames() {
        val json = ProtectedAppsJson.export(listOf("com.example.app", "org.test.chat"))
        assertEquals(listOf("com.example.app", "org.test.chat"), ProtectedAppsJson.parse(json))
        assertEquals(listOf("com.ok.app"), ProtectedAppsJson.parse("""{"protected":["com.ok.app","bad name","x","com.ok.app"]}"""))
        assertNull(ProtectedAppsJson.parse("nope"))
        assertNull(ProtectedAppsJson.parse("""{"version":1}"""))
    }
    @Test fun reportHasStateButNoWhitelistContents() {
        val state = GuardUiState(whitelist = "com.secret.bank,com.google.android.gms", providers = listOf(
            GuardedApp(SettingsGuard.GMS, "Google", true, AutostartStatusReader.Status.DISABLED, true),
            GuardedApp("com.secret.provider", "Private provider", true, AutostartStatusReader.Status.ENABLED, true)),
            protectedApps = listOf(GuardedApp("com.secret.bank", "Bank", true, AutostartStatusReader.Status.ENABLED, true)),
            stopHistory = listOf("x · crash"))
        val text = DiagnosticReport.build(state, DiagnosticReport.Device("1.0.5", "15", 35, "Pixel", "OS3"), "App")
        assertTrue(text.contains("Key readable: yes")); assertTrue(text.contains("2 entries"))
        assertTrue(text.contains("com.google.android.gms: installed=yes autostart=DISABLED"))
        assertTrue(text.contains("Custom push services: 1")); assertTrue(text.contains("Other protected apps: 1")); assertTrue(text.contains("x · crash"))
        assertFalse(text.contains("secret"))
    }
    @Test fun stopReasonsAreNamedOrFallBack() {
        assertEquals("low memory", LastStop.label(3)); assertEquals("reason 99", LastStop.label(99))
    }
}
