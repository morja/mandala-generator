package com.mathis.mandala.app

import java.time.Duration
import java.time.LocalDateTime
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** When the daily wallpaper (ADR-0014) runs: the next morning between 4 and 8 o'clock. */
class DailyWallpaperTest {
    @Test
    fun theWindowIsTheNextMorning() {
        val evening = LocalDateTime.of(2026, 10, 22, 22, 0)
        assertEquals(Duration.ofHours(6) to Duration.ofHours(10), DailyWallpaper.nextWindow(evening))
        // Switched on in the night before 4: this morning; at 4 or later: tomorrow.
        assertEquals(Duration.ofHours(2) to Duration.ofHours(6), DailyWallpaper.nextWindow(LocalDateTime.of(2026, 10, 23, 2, 0)))
        assertEquals(Duration.ofHours(24) to Duration.ofHours(28), DailyWallpaper.nextWindow(LocalDateTime.of(2026, 10, 23, 4, 0)))
    }

    /** The turn moves on once per morning (PERF-1): a retry the same morning sees that the run is done. */
    @Test
    fun aMorningRunsFromFourUntilFourTheNextDay() {
        val morning = DailyWallpaper.morning(LocalDateTime.of(2026, 12, 1, 4, 0))
        assertEquals(morning, DailyWallpaper.morning(LocalDateTime.of(2026, 12, 1, 7, 30)))
        assertEquals(morning, DailyWallpaper.morning(LocalDateTime.of(2026, 12, 1, 17, 15)))
        assertEquals(morning, DailyWallpaper.morning(LocalDateTime.of(2026, 12, 2, 3, 59)))
        assertEquals(morning + 1, DailyWallpaper.morning(LocalDateTime.of(2026, 12, 2, 4, 0)))
        assertEquals(morning - 1, DailyWallpaper.morning(LocalDateTime.of(2026, 12, 1, 3, 59)))
    }

    /** A failed morning (out of memory, a storage error) is not counted as done, and plans no retry itself (REV-6). */
    @Test
    fun onlyASuccessfulMorningCountsAsDone() {
        var marked = 0
        var refreshed = 0
        val failed = DailyWallpaper.runMorning(
            step = { throw OutOfMemoryError("test") },
            markRan = { marked++ },
            refreshWidgets = { refreshed++ },
        )
        assertFalse(failed)
        assertEquals(0, marked)
        assertEquals(1, refreshed)

        val ok = DailyWallpaper.runMorning(step = {}, markRan = { marked++ }, refreshWidgets = { error("widget") })
        assertTrue(ok)
        assertEquals(1, marked)
    }
}
