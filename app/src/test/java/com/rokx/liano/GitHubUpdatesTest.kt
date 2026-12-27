package com.rokx.liano

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdatesTest {
    @Test
    fun versionsCompareNumericallyAndIgnoreTrailingZeros() {
        assertTrue(isNewerVersion("v0.1.10", "0.1.9"))
        assertTrue(isNewerVersion("v1.0", "0.99.99"))
        assertFalse(isNewerVersion("v0.1.3", "0.1.3"))
        assertFalse(isNewerVersion("v1.2", "1.2.0"))
        assertFalse(isNewerVersion("v0.1.3", "0.2.0"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidTagsCannotReportThatTheAppIsUpToDate() {
        isNewerVersion("preview", "0.1.3")
    }
}
