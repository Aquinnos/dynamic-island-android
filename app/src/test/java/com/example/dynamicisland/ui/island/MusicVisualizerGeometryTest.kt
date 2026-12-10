package com.example.dynamicisland.ui.island

import org.junit.Assert.assertEquals
import org.junit.Test

// Szerokosc paska to dp przeliczone na piksele, wiec odstep liczy sie z realnych pikseli.
// Za waskie plotno nie moze dac ujemnego odstepu (paski nachodzilyby na siebie).
class MusicVisualizerGeometryTest {

    @Test
    fun `gap is the free space between bars`() {
        assertEquals(6f, waveGapPx(canvasWidthPx = 66f, barWidthPx = 6f, barCount = 6), 0.001f)
    }

    @Test
    fun `gap never goes negative when bars do not fit`() {
        assertEquals(0f, waveGapPx(canvasWidthPx = 20f, barWidthPx = 6f, barCount = 6), 0.001f)
    }
}