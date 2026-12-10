package com.example.dynamicisland.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayVisibilityTest {

    @Test
    fun `overlay is hidden when the display is off`() {
        assertFalse(
            shouldShowOverlay(displayOn = false, hideInLandscape = false, isLandscape = false),
        )
    }

    @Test
    fun `overlay is visible in portrait`() {
        assertTrue(
            shouldShowOverlay(displayOn = true, hideInLandscape = true, isLandscape = false),
        )
    }

    @Test
    fun `overlay detaches in landscape when hideInLandscape is enabled`() {
        assertFalse(
            shouldShowOverlay(displayOn = true, hideInLandscape = true, isLandscape = true),
        )
    }

    @Test
    fun `overlay stays in landscape when hideInLandscape is disabled`() {
        assertTrue(
            shouldShowOverlay(displayOn = true, hideInLandscape = false, isLandscape = true),
        )
    }
}