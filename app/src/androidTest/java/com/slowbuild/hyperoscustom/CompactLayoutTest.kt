package com.slowbuild.hyperoscustom

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test

/** Exercise real Compose measurement at six logical widths on the connected phone. */
class CompactLayoutTest {
    @get:Rule(order = 0) val foreground = ForegroundActivityRule()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<UiTestActivity>()
    private fun checkWidth(width: Int, dark: Boolean = false) {
        compose.setContent {
            val context = LocalContext.current
            val density = context.resources.displayMetrics.widthPixels.toFloat() / width
            val config = android.content.res.Configuration(LocalConfiguration.current).apply { screenWidthDp = width }
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f), LocalConfiguration provides config) {
                HyperOsCustomTheme(if (dark) "dark" else "light") { GuardDashboard(GuardUiState()) }
            }
        }
        compose.onNodeWithTag("guard_headline").assertIsDisplayed()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("quick_protect"))
        compose.onNodeWithTag("quick_protect").assertIsDisplayed()
        compose.onNodeWithTag("dashboard_scroll").performScrollToNode(hasTestTag("advanced_options"))
        compose.onNodeWithTag("advanced_options").performClick()
        compose.onNodeWithTag("back").assertIsDisplayed().performClick()
        compose.onNodeWithTag("quick_protect").assertExists()
    }
    @Test fun narrow320() = checkWidth(320)
    @Test fun compact360() = checkWidth(360)
    @Test fun compact393() = checkWidth(393)
    @Test fun compact411Dark() = checkWidth(411, true)
    @Test fun large430() = checkWidth(430)
    @Test fun large480Dark() = checkWidth(480, true)
}
