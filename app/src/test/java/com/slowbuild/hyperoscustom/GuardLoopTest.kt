package com.slowbuild.hyperoscustom

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class GuardLoopTest {
    @Test fun fallbackLoopTicksRepeatedlyAndSurvivesFailingTick() = runBlocking {
        var ticks = 0
        val job = launch(Dispatchers.Default) { runFallbackLoop(5) { ticks++; if (ticks == 1) error("boom") } }
        withTimeout(5000) { while (ticks < 4) delay(5) }
        job.cancelAndJoin()
        assertTrue(ticks >= 4)
    }
    @Test fun fallbackLoopWaitsBeforeFirstTickAndStopsOnCancel() = runBlocking {
        var ticks = 0
        val job = launch(Dispatchers.Default) { runFallbackLoop(60_000) { ticks++ } }
        delay(50); job.cancelAndJoin()
        assertEquals(0, ticks)
    }
    @Test fun requiredItemsParseTrimsDedupesAndKeepsOrder() {
        assertEquals(listOf("a.b", "c.d"), SettingsGuard.parseItems(" a.b, c.d ,,a.b").toList())
        assertTrue(SettingsGuard.parseItems(null).isEmpty())
        assertTrue(SettingsGuard.parseItems(" , ").isEmpty())
    }
}
