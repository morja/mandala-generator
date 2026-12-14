package com.mathis.mandala.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** The live wallpaper draws at about 15 frames a second unless breathing or colour drift is on (REV-6 F11 b). */
class LiveFrameRateTest {
    @Test
    fun theTurnAloneDrawsAtFifteen() {
        assertEquals(LiveFrameRate.CALM_MS, LiveFrameRate.frameMs(LiveSettings()))

        // Palettes in turn and layered parts only change what is drawn, not how fast it moves.
        assertEquals(LiveFrameRate.CALM_MS, LiveFrameRate.frameMs(LiveSettings(palettesInTurn = true, layered = true)))
    }

    @Test
    fun breathingOrColourDriftDrawsAtThirty() {
        assertEquals(LiveFrameRate.SMOOTH_MS, LiveFrameRate.frameMs(LiveSettings(breathing = true)))
        assertEquals(LiveFrameRate.SMOOTH_MS, LiveFrameRate.frameMs(LiveSettings(colourDrift = true)))
        assertEquals(LiveFrameRate.SMOOTH_MS, LiveFrameRate.frameMs(LiveSettings(breathing = true, colourDrift = true, layered = true)))
    }

    @Test
    fun theRatesAreAboutFifteenAndThirty() {
        assertEquals(15, 1000 / LiveFrameRate.CALM_MS)
        assertEquals(30, 1000 / LiveFrameRate.SMOOTH_MS)
    }
}
