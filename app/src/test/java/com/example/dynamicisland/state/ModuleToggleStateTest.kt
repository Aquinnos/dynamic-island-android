package com.example.dynamicisland.state

import com.example.dynamicisland.data.IslandSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleToggleStateTest {

    @Test
    fun `all modules are enabled by default`() {
        val state = ModuleToggleState.from(IslandSettings())

        IslandModule.entries.forEach { module ->
            assertTrue("$module should default to enabled", state.isEnabled(module))
        }
    }

    @Test
    fun `settings map onto the right module`() {
        val settings = IslandSettings(
            musicEnabled = false,
            notificationsEnabled = false,
            flashlightEnabled = false,
            batteryEnabled = false,
            ringerEnabled = false,
            bluetoothEnabled = false,
            callsEnabled = false,
            timerEnabled = false,
            navigationEnabled = false,
        ).copy(musicEnabled = true)

        val state = ModuleToggleState.from(settings)

        assertTrue(state.isEnabled(IslandModule.MUSIC))
        assertFalse(state.isEnabled(IslandModule.NOTIFICATIONS))
        assertFalse(state.isEnabled(IslandModule.FLASHLIGHT))
        assertFalse(state.isEnabled(IslandModule.BATTERY))
        assertFalse(state.isEnabled(IslandModule.RINGER))
        assertFalse(state.isEnabled(IslandModule.BLUETOOTH))
        assertFalse(state.isEnabled(IslandModule.CALLS))
        assertFalse(state.isEnabled(IslandModule.TIMER))
        assertFalse(state.isEnabled(IslandModule.NAVIGATION))
    }

    @Test
    fun `switching a module off reports it as disabled`() {
        val previous = ModuleToggleState.from(IslandSettings())
        val next = ModuleToggleState.from(IslandSettings(musicEnabled = false))

        assertEquals(setOf(IslandModule.MUSIC), modulesDisabled(previous, next))
        assertTrue(modulesEnabled(previous, next).isEmpty())
    }

    @Test
    fun `switching a module back on reports it as enabled`() {
        val previous = ModuleToggleState.from(IslandSettings(musicEnabled = false))
        val next = ModuleToggleState.from(IslandSettings(musicEnabled = true))

        assertEquals(setOf(IslandModule.MUSIC), modulesEnabled(previous, next))
        assertTrue(modulesDisabled(previous, next).isEmpty())
    }

    @Test
    fun `unchanged settings report no transitions`() {
        val previous = ModuleToggleState.from(IslandSettings(batteryEnabled = false))
        val next = ModuleToggleState.from(IslandSettings(batteryEnabled = false))

        assertTrue(modulesDisabled(previous, next).isEmpty())
        assertTrue(modulesEnabled(previous, next).isEmpty())
    }

    @Test
    fun `disabling every module clears all active state`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(
            IslandEvent.Call(callerName = "Anna", callState = CallState.ONGOING, key = "call"),
        )
        manager.setTimer(
            IslandEvent.Timer(
                label = "Timer",
                targetOrBaseTimeMs = 1_000L,
                isCountDown = true,
                key = "timer",
            ),
        )
        manager.setNavigation(IslandEvent.Navigation(instruction = "Right", key = "nav"))
        manager.setMusic(IslandEvent.Music(title = "Song", artist = "Artist", isPlaying = true))
        manager.setFlashlight(true)
        manager.showNotification(
            IslandEvent.Notification(appName = "App", title = "Title", text = "Text", key = "n"),
        )
        manager.showBattery(IslandEvent.Battery(level = 15, isCharging = false, isLow = true))
        manager.showRingerMode(RingerState.SILENT)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods"))

        clearModules(IslandModule.entries.toSet(), manager)

        val state = manager.state.value
        assertNull(state.music)
        assertFalse(state.flashlight)
        assertNull(state.notification)
        assertNull(state.battery)
        assertNull(state.ringerMode)
        assertNull(state.bluetooth)
        assertNull(state.call)
        assertNull(state.timer)
        assertNull(state.navigation)
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `clearing one module leaves the others running`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(IslandEvent.Music(title = "Song", artist = "Artist", isPlaying = true))
        manager.setTimer(
            IslandEvent.Timer(
                label = "Timer",
                targetOrBaseTimeMs = 1_000L,
                isCountDown = true,
                key = "timer",
            ),
        )

        clearModules(setOf(IslandModule.MUSIC), manager)

        assertNull(manager.state.value.music)
        assertNotNull(manager.state.value.timer)
        assertEquals(IslandMode.COMPACT, manager.state.value.mode)
    }

    @Test
    fun `several modules can switch off together`() {
        val previous = ModuleToggleState.from(IslandSettings())
        val next = ModuleToggleState.from(
            IslandSettings(callsEnabled = false, timerEnabled = false),
        )

        assertEquals(
            setOf(IslandModule.CALLS, IslandModule.TIMER),
            modulesDisabled(previous, next),
        )
    }
}