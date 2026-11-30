package com.slowbuild.hyperoscustom

import org.junit.Assert.*
import org.junit.Test

class UpdateCheckerTest {
    @Test fun newerComparesNumerically() {
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.0"))
        assertTrue(UpdateChecker.isNewer("v1.0.1", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.9.9", "1.0.0"))
        assertTrue(UpdateChecker.isNewer("2.0.0", "1.9.9-test.3"))
    }
    @Test fun parsesReleaseAndRejectsForeignHosts() {
        val ok = """{"tag_name":"v1.2.0","html_url":"https://github.com/BuiHung1612/HyperOS-Custom/releases/tag/v1.2.0"}"""
        assertEquals(UpdateChecker.Release("1.2.0", "https://github.com/BuiHung1612/HyperOS-Custom/releases/tag/v1.2.0"), UpdateChecker.parse(ok))
        assertNull(UpdateChecker.parse("""{"tag_name":"v1.2.0","html_url":"https://evil.example/x"}"""))
        assertNull(UpdateChecker.parse("not json"))
        assertNull(UpdateChecker.parse("""{"message":"Not Found"}"""))
    }
}
