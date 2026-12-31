package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** Records broadcasts locally; never contacts GMS/GSF or changes the guard's real preferences. */
class FcmReconnectTest {
    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefsName = "fcm_reconnect_test"
    private val prefs = base.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    private class RecordingContext(base: Context, private val prefs: SharedPreferences) : ContextWrapper(base) {
        val attempts = mutableListOf<Pair<String?, String?>>()
        val blockedTargets = mutableSetOf<String>()
        val blockedActions = mutableSetOf<String>()
        override fun getSharedPreferences(name: String, mode: Int) = prefs
        override fun sendBroadcast(intent: Intent) {
            attempts += intent.`package` to intent.action
            if (intent.`package` in blockedTargets || intent.action in blockedActions) throw SecurityException("ROM blocked")
        }
    }
    private fun context(required: String?): RecordingContext {
        assertTrue(prefs.edit().clear().putString("required_item", required).commit())
        return RecordingContext(base, prefs)
    }
    @After fun clearTestPreferences() { prefs.edit().clear().commit() }

    @Test fun microgAndUnrelatedProvidersNeverFallBackToGoogle() {
        for (provider in listOf(SettingsGuard.MICROG, "other.provider", "${SettingsGuard.MICROG},other.provider")) {
            val context = context(provider)
            assertFalse(FcmReconnect.kick(context))
            assertTrue(context.attempts.isEmpty())
        }
    }
    @Test fun googleOrLegacyDefaultTargetsExactlyBothGooglePackages() {
        for (provider in listOf(null, " , ", SettingsGuard.GMS, "${SettingsGuard.MICROG}, ${SettingsGuard.GMS}")) {
            val context = context(provider)
            assertTrue(FcmReconnect.kick(context))
            assertEquals(listOf("android" to "com.xiaomi.mipush.REFRESH_WHITE_LIST_ACTION",
                SettingsGuard.GMS to "com.google.android.intent.action.GCM_RECONNECT") +
                listOf(SettingsGuard.GMS, "com.google.android.gsf").flatMap { target ->
                listOf("GTALK_HEARTBEAT", "MCS_HEARTBEAT").map { action ->
                    target to "com.google.android.intent.action.$action"
                }
            }, context.attempts)
        }
    }
    @Test fun blockedTargetDoesNotPreventTryingTheOtherTarget() {
        for (target in listOf(SettingsGuard.GMS, "com.google.android.gsf")) {
            val context = context(SettingsGuard.GMS).apply { blockedTargets += target }
            assertTrue(FcmReconnect.kick(context))
            assertEquals(5, context.attempts.size)
            assertEquals(if (target == SettingsGuard.GMS) 2 else 1, context.attempts.count { it.first == target })
        }
    }
    @Test fun allBlockedTargetsReturnFalseWithoutThrowing() {
        val context = context(SettingsGuard.GMS).apply {
            blockedTargets += listOf(SettingsGuard.GMS, "com.google.android.gsf")
        }
        assertFalse(FcmReconnect.kick(context))
        assertEquals(4, context.attempts.size) // A thaw alone is not a reconnect request.
    }
    @Test fun secondBroadcastFailureDoesNotClaimACompletedRequest() {
        val context = context(SettingsGuard.GMS).apply {
            blockedActions += listOf("MCS_HEARTBEAT", "GCM_RECONNECT").map { "com.google.android.intent.action.$it" }
        }
        assertFalse(FcmReconnect.kick(context))
        assertEquals(6, context.attempts.size)
    }
}
