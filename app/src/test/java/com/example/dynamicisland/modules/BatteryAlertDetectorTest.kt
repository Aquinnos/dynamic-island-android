package com.example.dynamicisland.modules

import com.example.dynamicisland.state.IslandEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAlertDetectorTest {

    @Test
    fun `first update records baseline and shows nothing`() {
        val detector = BatteryAlertDetector()

        assertNull(detector.onBatteryUpdate(level = 15, isCharging = false))
    }

    @Test
    fun `first update while charging also stays silent`() {
        val detector = BatteryAlertDetector()

        assertNull(detector.onBatteryUpdate(level = 85, isCharging = true))
    }

    @Test
    fun `plugging in returns a charging banner`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 40, isCharging = false)

        val event = detector.onBatteryUpdate(level = 40, isCharging = true)

        assertEquals(IslandEvent.Battery(level = 40, isCharging = true, isLow = false), event)
    }

    @Test
    fun `staying on the charger does not repeat the banner`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 40, isCharging = false)
        detector.onBatteryUpdate(level = 40, isCharging = true)

        assertNull(detector.onBatteryUpdate(level = 41, isCharging = true))
        assertNull(detector.onBatteryUpdate(level = 42, isCharging = true))
    }

    @Test
    fun `dropping to twenty percent alerts once`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)

        val event = detector.onBatteryUpdate(level = 20, isCharging = false)

        assertEquals(IslandEvent.Battery(level = 20, isCharging = false, isLow = true), event)
        assertTrue(event?.isLow == true)
        assertFalse(event?.isCharging == true)
    }

    @Test
    fun `repeated broadcasts below twenty percent stay silent`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 20, isCharging = false)

        assertNull(detector.onBatteryUpdate(level = 19, isCharging = false))
        assertNull(detector.onBatteryUpdate(level = 18, isCharging = false))
        assertNull(detector.onBatteryUpdate(level = 17, isCharging = false))
    }

    @Test
    fun `ten percent threshold alerts even after twenty percent fired`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 20, isCharging = false)
        detector.onBatteryUpdate(level = 11, isCharging = false)

        val event = detector.onBatteryUpdate(level = 10, isCharging = false)

        assertEquals(IslandEvent.Battery(level = 10, isCharging = false, isLow = true), event)
        assertNull(detector.onBatteryUpdate(level = 9, isCharging = false))
    }

    @Test
    fun `ten percent threshold alerts directly without the twenty percent banner`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)

        val event = detector.onBatteryUpdate(level = 8, isCharging = false)

        assertEquals(IslandEvent.Battery(level = 8, isCharging = false, isLow = true), event)
        // Prog 20 jest juz za nami, wiec powrot do 15% nie moze dac drugiego baneru
        assertNull(detector.onBatteryUpdate(level = 15, isCharging = false))
    }

    @Test
    fun `rising above twenty percent re-arms both thresholds`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 20, isCharging = false)
        detector.onBatteryUpdate(level = 12, isCharging = false)

        assertNull(detector.onBatteryUpdate(level = 21, isCharging = false))

        assertEquals(
            IslandEvent.Battery(level = 20, isCharging = false, isLow = true),
            detector.onBatteryUpdate(level = 20, isCharging = false),
        )
        assertEquals(
            IslandEvent.Battery(level = 10, isCharging = false, isLow = true),
            detector.onBatteryUpdate(level = 10, isCharging = false),
        )
    }

    @Test
    fun `charging resets low battery thresholds`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 20, isCharging = false)
        detector.onBatteryUpdate(level = 40, isCharging = true)

        assertNull(detector.onBatteryUpdate(level = 39, isCharging = false))
        assertEquals(
            IslandEvent.Battery(level = 20, isCharging = false, isLow = true),
            detector.onBatteryUpdate(level = 20, isCharging = false),
        )
    }

    @Test
    fun `unplugging below threshold shows the low banner again`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 18, isCharging = false)
        detector.onBatteryUpdate(level = 18, isCharging = true)

        val event = detector.onBatteryUpdate(level = 18, isCharging = false)

        assertEquals(IslandEvent.Battery(level = 18, isCharging = false, isLow = true), event)
    }

    @Test
    fun `reset clears the baseline so the next reading is silent again`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 20, isCharging = false)

        detector.reset()

        assertNull(detector.onBatteryUpdate(level = 8, isCharging = false))
    }

    @Test
    fun `reset re-arms both thresholds for a later drop`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)
        detector.onBatteryUpdate(level = 8, isCharging = false)

        detector.reset()
        // Nowa baza po ponownym wlaczeniu modulu nie moze powtorzyc starego baneru...
        assertNull(detector.onBatteryUpdate(level = 8, isCharging = false))
        // ...ale wyjscie z progu i ponowny spadek alarmuje od nowa.
        assertNull(detector.onBatteryUpdate(level = 45, isCharging = false))
        assertEquals(
            IslandEvent.Battery(level = 20, isCharging = false, isLow = true),
            detector.onBatteryUpdate(level = 20, isCharging = false),
        )
    }

    @Test
    fun `out of range levels are clamped`() {
        val detector = BatteryAlertDetector()
        detector.onBatteryUpdate(level = 50, isCharging = false)

        assertEquals(
            IslandEvent.Battery(level = 100, isCharging = true, isLow = false),
            detector.onBatteryUpdate(level = 140, isCharging = true),
        )
    }
}