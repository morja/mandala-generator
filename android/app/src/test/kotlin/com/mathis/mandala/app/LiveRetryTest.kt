package com.mathis.mandala.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The live wallpaper does not render a mandala again and again after it ran out of memory (REV-6). */
class LiveRetryTest {
    @Test
    fun aFailedVersionWaitsForANewMandala() {
        // Drawn version 1; version 2 ran out of memory: the check every few seconds leaves it.
        assertFalse(LiveRetry.shouldLoad(version = 2, drawn = 1, loading = -1, failed = 2))
        // A new mandala (version 3) is tried.
        assertTrue(LiveRetry.shouldLoad(version = 3, drawn = 1, loading = -1, failed = 2))
        // Already drawn or being rendered: nothing to do.
        assertFalse(LiveRetry.shouldLoad(version = 1, drawn = 1, loading = -1, failed = -1))
        assertFalse(LiveRetry.shouldLoad(version = 3, drawn = 1, loading = 3, failed = -1))
    }
}
