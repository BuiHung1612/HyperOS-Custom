package com.slowbuild.hyperoscustom

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GuardDashboardTest {
    @get:Rule(order = 0) val foreground = ForegroundActivityRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<UiTestActivity>()
    @Test fun providerSelectionTargetsRevanced() {
        var selected = emptySet<String>()
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(), onSelectProviders = { selected = it })
        } }
        compose.onNodeWithTag("select_provider").performScrollTo().performClick()
        compose.onNodeWithTag("choice_1").performClick()
        compose.onNodeWithTag("choice_save").performClick()
        compose.runOnIdle { assertEquals(setOf(SettingsGuard.MICROG), selected) }
    }
    @Test fun technicalHistoryStartsCollapsed() {
        compose.setContent { HyperOsCustomTheme("dark") {
            GuardDashboard(GuardUiState(whitelist = "example.original"))
        } }
        compose.onNodeWithText("example.original").assertDoesNotExist()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("diagnostics"))
        compose.onNodeWithTag("diagnostics").performClick()
        compose.onNodeWithText("example.original").assertExists()
    }
    @Test fun toolsOnlyScanOnRequest() {
        var scans = 0
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(), onScan = { scans++ })
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.runOnIdle { assertEquals(0, scans) }
        compose.onNodeWithTag("scan_apps").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, scans) }
    }
}

