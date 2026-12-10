package com.example.dynamicisland.modules

import org.junit.Assert.assertEquals
import org.junit.Test

class BitmapSizingTest {

    @Test
    fun `landscape bitmap scales its long edge down to the limit`() {
        assertEquals(96 to 48, computeScaledDimensions(width = 1_920, height = 960, maxEdgePx = 96))
    }

    @Test
    fun `portrait bitmap scales its long edge down to the limit`() {
        assertEquals(72 to 96, computeScaledDimensions(width = 1_080, height = 1_440, maxEdgePx = 96))
    }

    @Test
    fun `square bitmap keeps its aspect ratio`() {
        assertEquals(96 to 96, computeScaledDimensions(width = 512, height = 512, maxEdgePx = 96))
    }

    @Test
    fun `bitmap already within the limit is never upscaled`() {
        assertEquals(32 to 24, computeScaledDimensions(width = 32, height = 24, maxEdgePx = 96))
    }

    @Test
    fun `bitmap exactly at the limit is left untouched`() {
        assertEquals(160 to 90, computeScaledDimensions(width = 160, height = 90, maxEdgePx = 160))
    }

    @Test
    fun `long thin artwork keeps its long edge and a minimum short edge`() {
        val (width, height) = computeScaledDimensions(width = 4_000, height = 10, maxEdgePx = 160)

        assertEquals(160, width)
        assertEquals(1, height)
    }

    @Test
    fun `zero dimensions resolve to zero without throwing`() {
        assertEquals(0 to 0, computeScaledDimensions(width = 0, height = 480, maxEdgePx = 96))
        assertEquals(0 to 0, computeScaledDimensions(width = 480, height = 0, maxEdgePx = 96))
    }

    @Test
    fun `negative dimensions resolve to zero without throwing`() {
        assertEquals(0 to 0, computeScaledDimensions(width = -20, height = 30, maxEdgePx = 96))
        assertEquals(0 to 0, computeScaledDimensions(width = 30, height = -20, maxEdgePx = 96))
    }

    @Test
    fun `non positive edge limit is ignored instead of dividing by zero`() {
        assertEquals(400 to 300, computeScaledDimensions(width = 400, height = 300, maxEdgePx = 0))
        assertEquals(400 to 300, computeScaledDimensions(width = 400, height = 300, maxEdgePx = -96))
    }
}