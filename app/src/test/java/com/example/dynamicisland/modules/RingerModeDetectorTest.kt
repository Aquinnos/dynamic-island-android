package com.example.dynamicisland.modules

import com.example.dynamicisland.state.RingerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RingerModeDetectorTest {

    @Test
    fun `seeded baseline state is ignored`() {
        val detector = RingerModeDetector()

        detector.seed(RingerState.NORMAL)

        assertNull(detector.onModeChanged(RingerState.NORMAL))
    }

    @Test
    fun `seeded silent baseline is ignored`() {
        val detector = RingerModeDetector()

        detector.seed(RingerState.SILENT)

        assertNull(detector.onModeChanged(RingerState.SILENT))
    }

    @Test
    fun `first update without seed is treated as baseline`() {
        val detector = RingerModeDetector()

        // Serwis moze dostac broadcast przed seed() - pierwszy odczyt to tylko baza
        assertNull(detector.onModeChanged(RingerState.VIBRATE))
        assertEquals(RingerState.SILENT, detector.onModeChanged(RingerState.SILENT))
    }

    @Test
    fun `transition after seed emits the new state`() {
        val detector = RingerModeDetector()
        detector.seed(RingerState.NORMAL)

        assertEquals(RingerState.SILENT, detector.onModeChanged(RingerState.SILENT))
    }

    @Test
    fun `repeated identical states are ignored`() {
        val detector = RingerModeDetector()
        detector.seed(RingerState.NORMAL)
        detector.onModeChanged(RingerState.VIBRATE)

        assertNull(detector.onModeChanged(RingerState.VIBRATE))
        assertNull(detector.onModeChanged(RingerState.VIBRATE))
    }

    @Test
    fun `transitions between all three modes trigger cleanly`() {
        val detector = RingerModeDetector()
        detector.seed(RingerState.NORMAL)

        assertEquals(RingerState.SILENT, detector.onModeChanged(RingerState.SILENT))
        assertEquals(RingerState.VIBRATE, detector.onModeChanged(RingerState.VIBRATE))
        assertEquals(RingerState.NORMAL, detector.onModeChanged(RingerState.NORMAL))
        assertEquals(RingerState.VIBRATE, detector.onModeChanged(RingerState.VIBRATE))
        assertEquals(RingerState.SILENT, detector.onModeChanged(RingerState.SILENT))
    }
}