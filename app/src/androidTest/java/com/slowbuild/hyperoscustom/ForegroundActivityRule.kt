package com.slowbuild.hyperoscustom

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** HyperOS blocks ActivityScenario's background launch; shell foregrounding needs no extra app permission. */
class ForegroundActivityRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
            val command = "am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER " +
                "-n $pkg/com.slowbuild.hyperoscustom.UiTestActivity"
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
            base.evaluate()
        }
    }
}
