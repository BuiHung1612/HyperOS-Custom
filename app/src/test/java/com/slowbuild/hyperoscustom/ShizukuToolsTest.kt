package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class ShizukuToolsTest {
    @Test fun grantCommandRejectsNonPackages() {
        assertNull(ShizukuTools.grantCommand("a; rm -rf /", false))
        assertTrue(ShizukuTools.grantCommand("com.x.y", true)!!.contains("WRITE_SETTINGS"))
        assertFalse(ShizukuTools.grantCommand("com.x.y", false)!!.contains("WRITE_SETTINGS"))
    }
    @Test fun parsesExitInfoAndBuckets() {
        val dump = """
        ApplicationExitInfo #0:
          timestamp=2026-12-01 09:07:31.644 pid=1 realUid=1 packageUid=1 definingUid=1 user=0
          process=a.b reason=16 (PACKAGE UPDATED) subreason=0 (UNKNOWN) status=0
          importance=100 pss=0.00 rss=0.00 description=stop a.b due to installPackageLI state=empty trace=null
        """.trimIndent()
        assertEquals(listOf("2026-12-01 09:07:31  package updated (stop a.b due to installPackageLI)"), ShizukuTools.parseExits(dump))
        assertEquals("restricted", ShizukuTools.bucketName("45\n")); assertEquals("unknown", ShizukuTools.bucketName(null))
    }
    @Test fun newestExitComesFirst() {
        fun block(ts: String) = "ApplicationExitInfo #0:\n timestamp=$ts pid=1\n process=a reason=10 (USER REQUESTED) subreason=0\n description=x state=empty\n"
        val out = ShizukuTools.parseExits(block("2026-09-22 17:48:05.000") + block("2026-12-01 08:24:25.000") + block("2026-11-30 10:00:00.000"), 2)
        assertEquals(listOf("2026-12-01 08:24:25", "2026-11-30 10:00:00"), out.map { it.substring(0, 19) })
    }
    @Test fun hintsMatchKnownCleaners() {
        assertEquals(2, ShizukuTools.hints("user requested (LockScreenClean) stop from process:com.miui.securitycenter.remote").size)
        assertTrue(ShizukuTools.hints("exit_self").isEmpty())
    }
}
