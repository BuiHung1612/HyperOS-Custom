package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class InlineCheckFeedbackTest {
    private val healthy = GuardUiState(whitelist = "example.app", selfWhitelisted = true,
        lastCheck = 100, lastCheckSucceeded = true)
    private val success = InlineCheckFeedback("Required packages present", CheckFeedbackKind.SUCCESS, 100)
    @Test fun automaticSuccessDoesNotCreateTransientOrInlineResult() {
        assertNull(currentCheckFeedback(healthy, null))
    }
    @Test fun explicitCheckResultDoesNotDependOnMonitoringRunning() {
        assertEquals(success, currentCheckFeedback(healthy, success))
    }
    @Test fun newerFailureSupersedesPreviouslySuccessfulManualResult() {
        val failed = healthy.copy(lastCheck = 110, lastCheckSucceeded = false, lastErrorTime = 110, lastError = "write failed")
        assertEquals(InlineCheckFeedback("write failed", CheckFeedbackKind.ERROR, 110), currentCheckFeedback(failed, success))
    }
    @Test fun serviceStartFailureIsVisibleEvenBeforeFirstCheck() {
        val failed = GuardUiState(lastErrorTime = 120, lastError = "service failed")
        assertEquals("service failed", currentCheckFeedback(failed, null)?.message)
    }
    @Test fun currentDriftAndUnreadableStateCannotDisplayGreenHistoricalSuccess() {
        assertNull(currentCheckFeedback(healthy.copy(selfWhitelisted = false), success))
        val stale = healthy.copy(enabled = true, readError = "unreadable")
        assertEquals(CheckFeedbackKind.ERROR, currentCheckFeedback(stale, success)?.kind)
    }
    @Test fun latestSuccessDoesNotResurfaceOldError() {
        val recovered = healthy.copy(lastErrorTime = 90, lastError = "old failure")
        assertNull(currentCheckFeedback(recovered, null))
    }
}
