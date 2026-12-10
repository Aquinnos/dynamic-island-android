package com.example.dynamicisland.modules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkColorExtractorTest {

    private fun argb(hex: Long): Int = hex.toInt()

    @Test
    fun `vibrant fill is kept as is when already bright`() {
        val pixels = IntArray(16) { argb(0xFF3399FF) }

        assertEquals(argb(0xFF3399FF), ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `black white and gray pixels are skipped`() {
        val pixels = intArrayOf(
            argb(0xFF000000),
            argb(0xFFFFFFFF),
            argb(0xFF808080),
            argb(0xFF101010),
            argb(0xFF3399FF),
        )

        assertEquals(argb(0xFF3399FF), ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `the most vibrant pixel wins over a dull one`() {
        val pixels = intArrayOf(
            argb(0xFFAA2020),
            argb(0xFF00FF00),
            argb(0xFF808080),
        )

        assertEquals(argb(0xFF00FF00), ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `monochrome image returns null`() {
        val pixels = IntArray(64) { argb(0xFFB4B4B4) }

        assertNull(ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `too dark image returns null`() {
        val pixels = intArrayOf(argb(0xFF020202), argb(0xFF0A0A0A), argb(0xFF000000))

        assertNull(ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `empty input returns null`() {
        assertNull(ArtworkColorExtractor.extractVibrantColorArgb(IntArray(0)))
    }

    @Test
    fun `transparent pixels are ignored`() {
        val pixels = intArrayOf(argb(0x00FF0000), argb(0x40FF0000))

        assertNull(ArtworkColorExtractor.extractVibrantColorArgb(pixels))
    }

    @Test
    fun `dark saturated color is brightened for a black background`() {
        val pixels = IntArray(4) { argb(0xFF000080) }

        val color = ArtworkColorExtractor.extractVibrantColorArgb(pixels)

        assertNotNull(color)
        val result = color ?: return
        assertEquals(0xFF, (result ushr 24) and 0xFF)
        assertEquals(0, (result shr 16) and 0xFF)
        assertEquals(0, (result shr 8) and 0xFF)
        val blue = result and 0xFF
        assertTrue("blue should be lifted, was $blue", blue in 170..200)
    }
}