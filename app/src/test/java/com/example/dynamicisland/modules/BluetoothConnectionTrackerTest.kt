package com.example.dynamicisland.modules

import com.example.dynamicisland.state.IslandEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BluetoothConnectionTrackerTest {

    @Test
    fun `first connection emits a banner without battery`() {
        val tracker = BluetoothConnectionTracker()

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 1_000L)

        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = null), event)
    }

    @Test
    fun `rapid duplicate broadcasts within the cooldown are ignored`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        // ACL + A2DP + Headset potrafia przyjsc w tej samej sekundzie dla tego samego urzadzenia
        assertNull(tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 100L))
        assertNull(tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 4_999L))
    }

    @Test
    fun `connection after the cooldown emits again`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 5_000L)

        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = null), event)
    }

    @Test
    fun `different device within the cooldown still emits`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        val event = tracker.onDeviceConnected(address = "CC:DD", name = "Bose QC", nowMs = 500L)

        assertEquals(IslandEvent.Bluetooth(deviceName = "Bose QC", batteryPercent = null), event)
    }

    @Test
    fun `battery cached before connection is attached to the banner`() {
        val tracker = BluetoothConnectionTracker()

        // System potrafi wyslac poziom baterii zanim przyjdzie broadcast polaczenia
        assertNull(tracker.onBatteryLevelChanged(address = "AA:BB", rawLevel = 82))

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82), event)
    }

    @Test
    fun `battery update after connection returns name and level`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        val update = tracker.onBatteryLevelChanged(address = "AA:BB", rawLevel = 75)

        assertEquals("AirPods Pro" to 75, update)
    }

    @Test
    fun `battery update for another device is cached but not emitted`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)

        assertNull(tracker.onBatteryLevelChanged(address = "CC:DD", rawLevel = 40))

        val event = tracker.onDeviceConnected(address = "CC:DD", name = "Bose QC", nowMs = 10_000L)
        assertEquals(IslandEvent.Bluetooth(deviceName = "Bose QC", batteryPercent = 40), event)
    }

    @Test
    fun `invalid battery below zero is sanitized to null`() {
        val tracker = BluetoothConnectionTracker()

        assertNull(tracker.sanitizeBattery(-1))
        assertNull(tracker.onBatteryLevelChanged(address = "AA:BB", rawLevel = -1))

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)
        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = null), event)
    }

    @Test
    fun `invalid battery above hundred is sanitized to null`() {
        val tracker = BluetoothConnectionTracker()

        assertNull(tracker.sanitizeBattery(101))
        assertNull(tracker.onBatteryLevelChanged(address = "AA:BB", rawLevel = 101))

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)
        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = null), event)
    }

    @Test
    fun `boundary battery values are accepted`() {
        val tracker = BluetoothConnectionTracker()

        assertEquals(0, tracker.sanitizeBattery(0))
        assertEquals(100, tracker.sanitizeBattery(100))
    }

    @Test
    fun `battery is reported again on reconnect`() {
        val tracker = BluetoothConnectionTracker()
        tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 0L)
        tracker.onBatteryLevelChanged(address = "AA:BB", rawLevel = 60)

        val event = tracker.onDeviceConnected(address = "AA:BB", name = "AirPods Pro", nowMs = 60_000L)

        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 60), event)
    }
}