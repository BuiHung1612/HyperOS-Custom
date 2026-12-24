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
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("select_provider"))
        compose.onNodeWithTag("select_provider").performClick()
        compose.onNodeWithTag("choice_1").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("choice_count").assertExists()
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
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("scan_apps"))
        compose.onNodeWithTag("scan_apps").performClick()
        compose.runOnIdle { assertEquals(1, scans) }
    }
    @Test fun extraGreezerProtectionIsExplicitOptIn() {
        var enabled = false
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(gameAllowlistSupported = true),
                onToggleGameAllowlist = { enabled = it })
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("background_layers"))
        compose.onNodeWithTag("background_layers").performClick()
        compose.onNodeWithTag("game_allowlist_switch").assertIsOff().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(true, enabled) }
    }
    @Test fun extraGreezerProtectionCannotBeEnabledOnUnverifiedRom() {
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(gameAllowlistSupported = false))
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("background_layers"))
        compose.onNodeWithTag("background_layers").performClick()
        compose.onNodeWithTag("game_allowlist_switch").assertIsOff().assertIsNotEnabled()
    }
    @Test fun feedbackAppearsAtTopOfScrollableContent() {
        compose.setContent { HyperOsCustomTheme("dark") {
            GuardDashboard(GuardUiState(), message = "Configuration saved")
        } }
        val toast = compose.onNodeWithText("Configuration saved")
        toast.assertIsDisplayed()
        val toastBounds = toast.getUnclippedBoundsInRoot()
        val bodyBounds = compose.onNodeWithTag("dashboard_scroll").getUnclippedBoundsInRoot()
        org.junit.Assert.assertTrue(toastBounds.top.value - bodyBounds.top.value < 90f)
    }
    @Test fun dashboardNavigationResetsAdvancedScreenAndDialog() {
        val reset = androidx.compose.runtime.mutableLongStateOf(0)
        compose.setContent { HyperOsCustomTheme("dark") {
            GuardDashboard(GuardUiState(), dashboardResetId = reset.longValue)
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("back").assertIsDisplayed()
        compose.runOnIdle { reset.longValue++ }
        compose.onNodeWithTag("back").assertDoesNotExist()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("select_provider"))
        compose.onNodeWithTag("select_provider").assertExists()
    }

    @Test fun primaryActionChoosesProviderWithoutStartingGuard() {
        var starts = 0
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(), onQuickProtect = { starts++ })
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("quick_protect"))
        compose.onNodeWithTag("quick_protect").performClick()
        compose.onNodeWithTag("choice_1").assertExists()
        compose.runOnIdle { assertEquals(0, starts) }
    }
    @Test fun configuredProviderShowsMissingMembershipIndependentlyOfAutostart() {
        val p = GuardedApp(SettingsGuard.GMS, "Google", true, AutostartStatusReader.Status.ENABLED, false)
        compose.setContent { HyperOsCustomTheme("dark") {
            GuardDashboard(GuardUiState(canWrite = true, whitelist = "example.other", providers = listOf(p)))
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("provider_${p.packageName}"))
        compose.onNode(hasText("Missing") and hasAnyAncestor(hasTestTag("provider_${p.packageName}"))).assertExists()
        compose.onNodeWithText("Enabled", substring = false).assertExists()
    }

    @Test fun protectedAppsScanErrorOffersRetryWithoutChangingSelection() {
        var scans = 0
        var saves = 0
        compose.setContent { HyperOsCustomTheme("light") {
            GuardDashboard(GuardUiState(), scanFailure = "Could not load apps", onScan = { scans++ },
                onSelectProtected = { saves++ })
        } }
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("select_apps"))
        compose.onNodeWithTag("select_apps").performClick()
        compose.onNodeWithText("Could not load apps").assertIsDisplayed()
        compose.onNodeWithTag("choice_retry").performClick()
        compose.runOnIdle { assertEquals(2, scans); assertEquals(0, saves) }
    }

    @Test fun manualCheckResultStaysInlineEvenWithServiceOff() {
        val checked = GuardUiState(canWrite = true, whitelist = "example.app",
            selfWhitelisted = true, lastCheck = 100, lastCheckSucceeded = true)
        val feedback = InlineCheckFeedback("Required packages present", CheckFeedbackKind.SUCCESS, 100)
        compose.setContent { HyperOsCustomTheme("dark") {
            GuardDashboard(checked, manualCheckFeedback = feedback)
        } }
        compose.onNodeWithTag("inline_check_feedback").assertTextContains("Whitelist check passed", substring = true).assertIsDisplayed()
        compose.onNodeWithText(feedback.message).assertDoesNotExist()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("inline_check_feedback").assertTextContains("Whitelist check passed", substring = true).assertIsDisplayed()
    }
    @Test fun automaticChecksNeverShowSuccessToastAndCurrentFailureIsInline() {
        val state = androidx.compose.runtime.mutableStateOf(GuardUiState(enabled = true, canWrite = true,
            running = true, whitelist = "example.app", selfWhitelisted = true,
            lastCheck = 100, lastCheckSucceeded = true))
        compose.setContent { HyperOsCustomTheme("light") { GuardDashboard(state.value) } }
        compose.onNodeWithTag("inline_check_feedback").assertDoesNotExist()
        compose.onNodeWithText("Required packages present").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(lastCheck = 200, lastCheckSucceeded = false,
            lastErrorTime = 200, lastError = "System rejected the write") }
        compose.onNode(hasText("System rejected the write") and hasAnyAncestor(hasTestTag("inline_check_feedback"))).assertIsDisplayed()
        compose.onNode(hasText("System rejected the write") and hasAnyAncestor(hasTestTag("top_toast"))).assertDoesNotExist()
    }
}
