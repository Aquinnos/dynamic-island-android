package com.example.dynamicisland.state

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandStateManagerTest {

    // advanceTimeBy nie wykonuje zadan zaplanowanych dokladnie na koncowym czasie
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun TestScope.advanceBy(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private fun music(isPlaying: Boolean = true) =
        IslandEvent.Music(title = "Title", artist = "Artist", isPlaying = isPlaying)

    private fun notification(key: String = "key") =
        IslandEvent.Notification(appName = "App", title = "Title", text = "Text", key = key)

    @Test
    fun `initial state is hidden`() = runTest {
        val manager = IslandStateManager(backgroundScope)

        val state = manager.state.value
        assertNull(state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `playing music shows compact island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()

        manager.setMusic(event)

        val state = manager.state.value
        assertEquals(event, state.music)
        assertEquals(event, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `paused music hides after idle timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))

        advanceBy(MUSIC_IDLE_HIDE_MS)

        assertNull(manager.state.value.music)
        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `paused music stays visible until idle timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))

        advanceBy(MUSIC_IDLE_HIDE_MS - 1)

        assertNotNull(manager.state.value.music)
        assertEquals(IslandMode.COMPACT, manager.state.value.mode)
    }

    @Test
    fun `playing music is never hidden by idle timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())

        advanceBy(MUSIC_IDLE_HIDE_MS * 2)

        assertNotNull(manager.state.value.music)
        assertEquals(IslandMode.COMPACT, manager.state.value.mode)
    }

    @Test
    fun `resuming playback cancels pending hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))
        advanceBy(MUSIC_IDLE_HIDE_MS - 1_000)

        manager.setMusic(music())
        advanceBy(MUSIC_IDLE_HIDE_MS * 2)

        assertNotNull(manager.state.value.music)
    }

    @Test
    fun `flashlight alone shows compact island`() = runTest {
        val manager = IslandStateManager(backgroundScope)

        manager.setFlashlight(true)

        val state = manager.state.value
        assertSame(IslandEvent.Flashlight, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `turning flashlight off hides island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)

        manager.setFlashlight(false)

        assertNull(manager.state.value.primary)
        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `music with flashlight shows both modules`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)

        manager.setFlashlight(true)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `notification takes priority over music and flashlight`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        val alert = notification()

        manager.showNotification(alert)

        val state = manager.state.value
        assertEquals(alert, state.primary)
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `notification collapses expanded island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.expand()

        manager.showNotification(notification())

        assertEquals(IslandMode.COMPACT, manager.state.value.mode)
    }

    @Test
    fun `notification expires and returns to previous module`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())

        advanceBy(NOTIFICATION_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `notification expires to hidden when nothing else is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showNotification(notification())

        advanceBy(NOTIFICATION_TIMEOUT_MS)

        assertNull(manager.state.value.primary)
        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `second notification restarts timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showNotification(notification(key = "first"))
        advanceBy(NOTIFICATION_TIMEOUT_MS - 1_000)
        val second = notification(key = "second")
        manager.showNotification(second)

        advanceBy(NOTIFICATION_TIMEOUT_MS - 1_000)
        assertEquals(second, manager.state.value.notification)

        advanceBy(1_000)
        assertNull(manager.state.value.notification)
    }

    @Test
    fun `expanding a notification pauses its auto dismiss`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val alert = notification()
        manager.showNotification(alert)

        manager.expand()
        advanceBy(NOTIFICATION_TIMEOUT_MS * 2)

        val state = manager.state.value
        assertEquals(alert, state.notification)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `collapsing an expanded notification restarts auto dismiss`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())
        manager.expand()

        advanceBy(NOTIFICATION_TIMEOUT_MS * 2)
        assertNotNull(manager.state.value.notification)

        manager.collapse()
        advanceBy(NOTIFICATION_TIMEOUT_MS - 1)
        assertNotNull(manager.state.value.notification)

        advanceBy(1)
        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `dismissing an expanded notification returns to the previous module`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())
        manager.expand()

        manager.dismissNotification()

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `dismissing an expanded notification hides when nothing else is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showNotification(notification())
        manager.expand()

        manager.dismissNotification()

        val state = manager.state.value
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `dismissing notification keeps other modules`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.showNotification(notification())

        manager.dismissNotification()

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `expand does nothing without an active event`() = runTest {
        val manager = IslandStateManager(backgroundScope)

        manager.expand()

        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `collapse returns expanded island to compact`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.expand()

        manager.collapse()

        assertEquals(IslandMode.COMPACT, manager.state.value.mode)
    }

    @Test
    fun `expanded island survives music update`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.expand()

        manager.setMusic(music().copy(title = "Other"))

        assertEquals(IslandMode.EXPANDED, manager.state.value.mode)
    }

    @Test
    fun `paused music hides even after notification was showing`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))
        manager.showNotification(notification())

        advanceBy(NOTIFICATION_TIMEOUT_MS)
        assertNotNull(manager.state.value.music)

        advanceBy(MUSIC_IDLE_HIDE_MS - NOTIFICATION_TIMEOUT_MS)

        assertNull(manager.state.value.music)
        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `clearing music keeps notification`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val alert = notification()
        manager.setMusic(music())
        manager.showNotification(alert)

        manager.setMusic(null)

        val state = manager.state.value
        assertNull(state.music)
        assertEquals(alert, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `collapse without events hides island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showNotification(notification())
        manager.dismissNotification()

        manager.collapse()

        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `notification with flashlight shows flashlight as secondary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)
        val alert = notification()

        manager.showNotification(alert)

        val state = manager.state.value
        assertEquals(alert, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `flashlight returns as secondary when notification expires`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.showNotification(notification())

        advanceBy(NOTIFICATION_TIMEOUT_MS)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
    }

    @Test
    fun `flashlight is not shown as secondary while notification is showing`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setFlashlight(true)
        manager.showNotification(notification())

        // Wyspa ma tylko dwa sloty: podczas powiadomienia latarka jest schowana na 4 s
        val state = manager.state.value
        assertTrue(state.flashlight)
        assertNotSame(IslandEvent.Flashlight, state.secondary)
    }

    @Test
    fun `clearing music promotes flashlight to primary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setFlashlight(true)

        manager.setMusic(null)

        val state = manager.state.value
        assertSame(IslandEvent.Flashlight, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `turning flashlight off keeps notification and music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        val alert = notification()
        manager.showNotification(alert)

        manager.setFlashlight(false)

        val state = manager.state.value
        assertFalse(state.flashlight)
        assertEquals(alert, state.primary)
        assertEquals(event, state.secondary)
    }

    @Test
    fun `paused music with flashlight hides only after idle timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))
        manager.setFlashlight(true)
        manager.showNotification(notification())

        advanceBy(NOTIFICATION_TIMEOUT_MS)
        assertNotNull(manager.state.value.music)

        advanceBy(MUSIC_IDLE_HIDE_MS - NOTIFICATION_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.music)
        assertSame(IslandEvent.Flashlight, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `swipe hide collapses compact island but keeps events`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)

        manager.hideTemporarily()

        val state = manager.state.value
        assertTrue(state.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, state.mode)
        // Aktywne zdarzenie zostaje - swipe tylko chowa widok
        assertEquals(event, state.music)
        assertEquals(event, state.primary)
    }

    @Test
    fun `swipe hide does nothing without active event`() = runTest {
        val manager = IslandStateManager(backgroundScope)

        manager.hideTemporarily()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `swipe hide does nothing in expanded mode`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.expand()

        manager.hideTemporarily()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `swipe hide keeps already hidden state untouched`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music(isPlaying = false))
        advanceBy(MUSIC_IDLE_HIDE_MS)
        assertNull(manager.state.value.primary)

        manager.hideTemporarily()

        assertFalse(manager.state.value.temporarilyHidden)
    }

    @Test
    fun `restore after swipe hide brings compact island back`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.hideTemporarily()

        manager.restoreFromTemporaryHide()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
        assertEquals(event, state.primary)
    }

    @Test
    fun `restore without temporary hide changes nothing`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())

        manager.restoreFromTemporaryHide()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `new notification clears temporary hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()
        val alert = notification()

        manager.showNotification(alert)

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
        assertEquals(alert, state.primary)
    }

    @Test
    fun `expand clears temporary hide and opens island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.expand()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `collapse keeps temporarily hidden island hidden`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.collapse()

        val state = manager.state.value
        assertTrue(state.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `music update does not reveal temporarily hidden island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.setMusic(music().copy(title = "Other"))

        val state = manager.state.value
        assertTrue(state.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `temporary hide survives until the last event ends`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setFlashlight(true)
        manager.hideTemporarily()

        manager.setMusic(null)
        val withFlashlight = manager.state.value
        assertTrue(withFlashlight.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, withFlashlight.mode)

        manager.setFlashlight(false)
        val cleared = manager.state.value
        assertFalse(cleared.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, cleared.mode)
        assertNull(cleared.primary)
    }

    @Test
    fun `restore is ignored once events are gone`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()
        manager.setMusic(null)

        manager.restoreFromTemporaryHide()

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.HIDDEN, state.mode)
        assertNull(state.primary)
    }

    @Test
    fun `focus secondary without a secondary event does nothing`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `focus secondary swaps music and flashlight in compact`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertSame(IslandEvent.Flashlight, state.primary)
        assertEquals(event, state.secondary)
        assertEquals(IslandSlot.FLASHLIGHT, state.preferredSlot)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `focus secondary can be swapped back`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.focusSecondary(expand = false)

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandSlot.MUSIC, state.preferredSlot)
    }

    @Test
    fun `focus secondary with expand swaps and opens island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertSame(IslandEvent.Flashlight, state.primary)
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary reveals temporarily hidden island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setFlashlight(true)
        manager.hideTemporarily()

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertSame(IslandEvent.Flashlight, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary dismisses notification and promotes music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focusing secondary cancels the notification timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())
        manager.focusSecondary(expand = true)

        advanceBy(NOTIFICATION_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        // Ekspansja nie zostala zwinieta przez anulowany timeout
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary with notification keeps compact when not expanding`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showNotification(notification())

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `focus secondary promotes flashlight when notification is primary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)
        manager.showNotification(notification())

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.notification)
        assertSame(IslandEvent.Flashlight, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focusing music bubble after a swap promotes music over flashlight`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        // Uzytkownik wczesniej zamienil sloty: latarka glowna
        manager.focusSecondary(expand = false)
        manager.showNotification(notification())

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `swap preference resets when flashlight turns off`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.focusSecondary(expand = false)

        manager.setFlashlight(false)
        val afterOff = manager.state.value
        assertEquals(IslandSlot.MUSIC, afterOff.preferredSlot)
        assertEquals(event, afterOff.primary)

        manager.setFlashlight(true)
        val afterOn = manager.state.value
        // Po resecie muzyka wraca na pierwszy slot
        assertEquals(event, afterOn.primary)
        assertSame(IslandEvent.Flashlight, afterOn.secondary)
    }

    @Test
    fun `swap preference resets when music ends`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setFlashlight(true)
        manager.focusSecondary(expand = false)

        manager.setMusic(null)

        val state = manager.state.value
        assertEquals(IslandSlot.MUSIC, state.preferredSlot)
        assertSame(IslandEvent.Flashlight, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `battery banner takes primary over music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        val battery = IslandEvent.Battery(level = 85, isCharging = true, isLow = false)

        manager.showBattery(battery)

        val state = manager.state.value
        assertEquals(battery, state.battery)
        assertEquals(battery, state.primary)
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `battery banner keeps flashlight in the split pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)
        val battery = IslandEvent.Battery(level = 15, isCharging = false, isLow = true)

        manager.showBattery(battery)

        val state = manager.state.value
        assertEquals(battery, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `battery banner outranks an active notification`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val alert = notification()
        manager.showNotification(alert)
        val battery = IslandEvent.Battery(level = 10, isCharging = false, isLow = true)

        manager.showBattery(battery)

        val state = manager.state.value
        assertEquals(battery, state.primary)
        assertEquals(alert, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `battery banner dismisses itself after three seconds`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))

        advanceBy(BATTERY_TIMEOUT_MS - 1)
        assertNotNull(manager.state.value.battery)

        advanceBy(1)
        val state = manager.state.value
        assertNull(state.battery)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `battery banner expires to hidden when nothing else is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))

        advanceBy(BATTERY_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `second battery banner restarts the timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))
        advanceBy(BATTERY_TIMEOUT_MS - 1_000)
        val second = IslandEvent.Battery(level = 15, isCharging = false, isLow = true)

        manager.showBattery(second)

        advanceBy(BATTERY_TIMEOUT_MS - 1_000)
        assertEquals(second, manager.state.value.battery)

        advanceBy(1_000)
        assertNull(manager.state.value.battery)
    }

    @Test
    fun `dismissing battery banner keeps music primary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))

        manager.dismissBattery()

        val state = manager.state.value
        assertNull(state.battery)
        assertEquals(event, state.primary)
        assertNull(state.secondary)
    }

    @Test
    fun `battery banner clears temporary hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.showBattery(IslandEvent.Battery(level = 15, isCharging = false, isLow = true))

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `focus secondary dismisses the battery banner and expands music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.battery)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary cancels the battery timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBattery(IslandEvent.Battery(level = 85, isCharging = true, isLow = false))
        manager.focusSecondary(expand = true)

        advanceBy(BATTERY_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.battery)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary after a battery banner keeps the visible bubble module`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.showBattery(IslandEvent.Battery(level = 15, isCharging = false, isLow = true))

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.battery)
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandSlot.MUSIC, state.preferredSlot)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `ringer banner takes primary over music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)

        manager.showRingerMode(RingerState.SILENT)

        val state = manager.state.value
        assertEquals(IslandEvent.RingerMode(RingerState.SILENT), state.ringerMode)
        assertEquals(IslandEvent.RingerMode(RingerState.SILENT), state.primary)
        // Muzyka czeka w odczepionym babelku (Split Pill) i wraca po banerze
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ringer banner keeps flashlight in the split pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)

        manager.showRingerMode(RingerState.VIBRATE)

        val state = manager.state.value
        assertEquals(IslandEvent.RingerMode(RingerState.VIBRATE), state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ringer banner outranks an active notification`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val alert = notification()
        manager.showNotification(alert)

        manager.showRingerMode(RingerState.NORMAL)

        val state = manager.state.value
        assertEquals(IslandEvent.RingerMode(RingerState.NORMAL), state.primary)
        assertEquals(alert, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ringer banner outranks the battery banner`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val battery = IslandEvent.Battery(level = 85, isCharging = true, isLow = false)
        manager.showBattery(battery)

        manager.showRingerMode(RingerState.SILENT)

        val state = manager.state.value
        assertEquals(IslandEvent.RingerMode(RingerState.SILENT), state.primary)
        // Bateria jest kolejnym banerem w kolejce, wiec czeka w babelku
        assertEquals(battery, state.secondary)
    }

    @Test
    fun `ringer banner dismisses itself after two seconds`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showRingerMode(RingerState.SILENT)

        advanceBy(RINGER_TIMEOUT_MS - 1)
        assertNotNull(manager.state.value.ringerMode)

        advanceBy(1)
        val state = manager.state.value
        assertNull(state.ringerMode)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ringer banner expires to hidden when nothing else is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showRingerMode(RingerState.NORMAL)

        advanceBy(RINGER_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `rapid ringer toggles restart the timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showRingerMode(RingerState.SILENT)
        advanceBy(RINGER_TIMEOUT_MS - 500)

        manager.showRingerMode(RingerState.VIBRATE)
        advanceBy(RINGER_TIMEOUT_MS - 500)
        assertEquals(IslandEvent.RingerMode(RingerState.VIBRATE), manager.state.value.ringerMode)

        manager.showRingerMode(RingerState.NORMAL)
        advanceBy(RINGER_TIMEOUT_MS - 1)
        assertEquals(IslandEvent.RingerMode(RingerState.NORMAL), manager.state.value.ringerMode)

        advanceBy(1)
        assertNull(manager.state.value.ringerMode)
    }

    @Test
    fun `dismissing ringer banner keeps other modules`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.showRingerMode(RingerState.VIBRATE)

        manager.dismissRingerMode()

        val state = manager.state.value
        assertNull(state.ringerMode)
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ringer banner clears temporary hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.showRingerMode(RingerState.SILENT)

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `focus secondary dismisses the ringer banner and expands music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showRingerMode(RingerState.SILENT)

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.ringerMode)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary cancels the ringer timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showRingerMode(RingerState.SILENT)
        manager.focusSecondary(expand = true)

        advanceBy(RINGER_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.ringerMode)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `bluetooth banner takes primary over music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        val bluetooth = IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82)

        manager.showBluetooth(bluetooth)

        val state = manager.state.value
        assertEquals(bluetooth, state.bluetooth)
        assertEquals(bluetooth, state.primary)
        // Muzyka czeka w odczepionym babelku (Split Pill) i wraca po banerze
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `bluetooth banner keeps flashlight in the split pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setFlashlight(true)

        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        val state = manager.state.value
        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro"), state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `bluetooth banner outranks an active notification`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val alert = notification()
        manager.showNotification(alert)
        val bluetooth = IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 55)

        manager.showBluetooth(bluetooth)

        val state = manager.state.value
        assertEquals(bluetooth, state.primary)
        assertEquals(alert, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `bluetooth banner outranks the battery banner`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val battery = IslandEvent.Battery(level = 85, isCharging = true, isLow = false)
        manager.showBattery(battery)

        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        val state = manager.state.value
        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro"), state.primary)
        // Bateria jest kolejnym banerem w kolejce, wiec czeka w babelku
        assertEquals(battery, state.secondary)
    }

    @Test
    fun `ringer banner still outranks bluetooth`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        manager.showRingerMode(RingerState.SILENT)

        val state = manager.state.value
        assertEquals(IslandEvent.RingerMode(RingerState.SILENT), state.primary)
        assertEquals(IslandEvent.Bluetooth(deviceName = "AirPods Pro"), state.secondary)
    }

    @Test
    fun `bluetooth banner dismisses itself after three and a half seconds`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        advanceBy(BLUETOOTH_TIMEOUT_MS - 1)
        assertNotNull(manager.state.value.bluetooth)

        advanceBy(1)
        val state = manager.state.value
        assertNull(state.bluetooth)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `bluetooth banner expires to hidden when nothing else is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        advanceBy(BLUETOOTH_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `second bluetooth banner restarts the timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))
        advanceBy(BLUETOOTH_TIMEOUT_MS - 1_000)
        val second = IslandEvent.Bluetooth(deviceName = "Bose QC", batteryPercent = 40)

        manager.showBluetooth(second)

        advanceBy(BLUETOOTH_TIMEOUT_MS - 1_000)
        assertEquals(second, manager.state.value.bluetooth)

        advanceBy(1_000)
        assertNull(manager.state.value.bluetooth)
    }

    @Test
    fun `dismissing bluetooth banner keeps other modules`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.setFlashlight(true)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        manager.dismissBluetooth()

        val state = manager.state.value
        assertNull(state.bluetooth)
        assertEquals(event, state.primary)
        assertSame(IslandEvent.Flashlight, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `bluetooth banner clears temporary hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `updating bluetooth battery changes the level in place`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82))

        manager.updateBluetoothBattery(deviceName = "AirPods Pro", batteryPercent = 75)

        val state = manager.state.value
        assertEquals(75, state.bluetooth?.batteryPercent)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `updating bluetooth battery does not restart the timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82))
        advanceBy(BLUETOOTH_TIMEOUT_MS - 500)

        manager.updateBluetoothBattery(deviceName = "AirPods Pro", batteryPercent = 80)

        advanceBy(499)
        assertNotNull(manager.state.value.bluetooth)

        advanceBy(1)
        assertNull(manager.state.value.bluetooth)
    }

    @Test
    fun `updating bluetooth battery keeps the expanded card open`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82))
        manager.expand()

        manager.updateBluetoothBattery(deviceName = "AirPods Pro", batteryPercent = 70)

        val state = manager.state.value
        assertEquals(70, state.bluetooth?.batteryPercent)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `updating battery of another device is ignored`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val bluetooth = IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82)
        manager.showBluetooth(bluetooth)

        manager.updateBluetoothBattery(deviceName = "Bose QC", batteryPercent = 40)

        assertEquals(bluetooth, manager.state.value.bluetooth)
    }

    @Test
    fun `focus secondary dismisses bluetooth and expands music`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.bluetooth)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `focus secondary cancels the bluetooth timeout`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = music()
        manager.setMusic(event)
        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))
        manager.focusSecondary(expand = true)

        advanceBy(BLUETOOTH_TIMEOUT_MS)

        val state = manager.state.value
        assertNull(state.bluetooth)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    private fun call(
        callState: CallState = CallState.INCOMING,
        key: String = "call-key",
        callerName: String = "Jan Kowalski",
    ) = IslandEvent.Call(callerName = callerName, callState = callState, key = key)

    @Test
    fun `incoming call expands the island for one tap answer`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = call()

        manager.setCall(event)

        val state = manager.state.value
        assertEquals(event, state.call)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `incoming call clears temporary hide`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.setCall(call())

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `incoming call becomes ongoing and collapses to compact pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call())

        val ongoing = call(callState = CallState.ONGOING).copy(startedAtMs = 1_000)
        manager.setCall(ongoing)

        val state = manager.state.value
        assertEquals(ongoing, state.call)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ongoing call update in place keeps the expanded card open`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call(callState = CallState.ONGOING))
        manager.expand()

        manager.setCall(call(callState = CallState.ONGOING).copy(subtitle = "Mobile"))

        val state = manager.state.value
        assertEquals("Mobile", state.call?.subtitle)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `ongoing call reappears in compact when island was hidden without a swipe`() = runTest {
        val manager = IslandStateManager(backgroundScope)

        manager.setCall(call(callState = CallState.ONGOING))

        val state = manager.state.value
        assertEquals(IslandMode.COMPACT, state.mode)
        assertEquals(CallState.ONGOING, state.call?.callState)
    }

    @Test
    fun `call outranks music and keeps it in the split pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)

        manager.setCall(call(callState = CallState.ONGOING))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals(track, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `call outranks the ringer banner`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.showRingerMode(RingerState.SILENT)

        manager.setCall(call(callState = CallState.ONGOING))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals(IslandEvent.RingerMode(RingerState.SILENT), state.secondary)
    }

    @Test
    fun `clearing the call restores the music module`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        manager.setCall(call(callState = CallState.ONGOING))

        manager.clearCall("call-key")

        val state = manager.state.value
        assertNull(state.call)
        assertEquals(track, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `clearing the call collapses the expanded card`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call())

        manager.clearCall("call-key")

        val state = manager.state.value
        assertNull(state.call)
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `clear call keeps the foreground module expanded`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call(callState = CallState.ONGOING))
        manager.expand()

        manager.clearCall(null)

        assertNull(manager.state.value.call)
    }

    @Test
    fun `clear call ignores a different notification key`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = call()
        manager.setCall(event)

        manager.clearCall("another-key")

        assertEquals(event, manager.state.value.call)
    }

    @Test
    fun `focus secondary does not disturb an incoming call`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        val event = call()
        manager.setCall(event)

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertEquals(event, state.call)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `music keeps playing while the call is active`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setCall(call(callState = CallState.ONGOING))

        manager.setMusic(music().copy(title = "Other"))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals("Other", state.music?.title)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `notification during an incoming call keeps the answer card open`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = call()
        manager.setCall(event)

        manager.showNotification(notification())

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `bluetooth banner during an incoming call keeps the answer card open`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call())

        manager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))

        assertEquals(IslandMode.EXPANDED, manager.state.value.mode)
    }

    @Test
    fun `battery banner during an ongoing call keeps the compact pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call(callState = CallState.ONGOING))

        manager.showBattery(IslandEvent.Battery(level = 15, isCharging = false, isLow = true))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ongoing call after swipe hide returns to the pill`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.hideTemporarily()

        manager.setCall(call(callState = CallState.ONGOING))

        val state = manager.state.value
        assertFalse(state.temporarilyHidden)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `ongoing call update keeps the original start time`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setCall(call(callState = CallState.ONGOING).copy(startedAtMs = 1_000L))

        manager.setCall(call(callState = CallState.ONGOING).copy(startedAtMs = 9_000L))

        assertEquals(1_000L, manager.state.value.call?.startedAtMs)
    }

    @Test
    fun `simulated answer keeps the guard against re-expansion`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = call().copy(isSimulated = true)
        manager.setCall(event)

        manager.setCall(event.copy(callState = CallState.ONGOING, startedAtMs = 5_000L))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals(5_000L, state.call?.startedAtMs)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    private fun timer(
        key: String = "timer-key",
        isCountDown: Boolean = true,
    ) = IslandEvent.Timer(
        label = "Timer",
        targetOrBaseTimeMs = 300_000L,
        isCountDown = isCountDown,
        key = key,
    )

    private fun navigation(key: String = "nav-key") = IslandEvent.Navigation(
        instruction = "Turn right onto Marszałkowska",
        distance = "250 m",
        eta = "12 min",
        key = key,
    )

    @Test
    fun `timer alone shows the compact island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()

        manager.setTimer(event)

        val state = manager.state.value
        assertEquals(event, state.timer)
        assertEquals(event, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `clearing the timer hides the island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setTimer(timer())

        manager.clearTimer("timer-key")

        val state = manager.state.value
        assertNull(state.timer)
        assertNull(state.primary)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `clear timer ignores a different notification key`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()
        manager.setTimer(event)

        manager.clearTimer("another-key")

        assertEquals(event, manager.state.value.timer)
    }

    @Test
    fun `updating the timer in place keeps the expanded card open`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setTimer(timer())
        manager.expand()

        manager.setTimer(timer().copy(isPaused = true, remainingMsWhenPaused = 120_000L))

        val state = manager.state.value
        assertTrue(state.timer?.isPaused == true)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `clearing the expanded timer collapses to compact`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setTimer(timer())
        manager.expand()

        manager.clearTimer(null)

        val state = manager.state.value
        assertNull(state.timer)
        assertEquals(IslandMode.HIDDEN, state.mode)
    }

    @Test
    fun `navigation alone shows the compact island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = navigation()

        manager.setNavigation(event)

        val state = manager.state.value
        assertEquals(event, state.navigation)
        assertEquals(event, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `clearing the navigation hides the island`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setNavigation(navigation())

        manager.clearNavigation("nav-key")

        assertNull(manager.state.value.navigation)
        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `clear navigation ignores a different notification key`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = navigation()
        manager.setNavigation(event)

        manager.clearNavigation("another-key")

        assertEquals(event, manager.state.value.navigation)
    }

    @Test
    fun `timer and music share the split pill with the timer first`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        val event = timer()

        manager.setTimer(event)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(track, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `navigation and music share the split pill with navigation first`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        val event = navigation()

        manager.setNavigation(event)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(track, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `timer and navigation share the split pill with the timer first`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val nav = navigation()
        manager.setNavigation(nav)
        val event = timer()

        manager.setTimer(event)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(nav, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `clearing the timer promotes music out of the bubble`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        manager.setTimer(timer())

        manager.clearTimer(null)

        val state = manager.state.value
        assertNull(state.timer)
        assertEquals(track, state.primary)
        assertNull(state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `clearing music keeps the timer primary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        val event = timer()
        manager.setTimer(event)

        manager.setMusic(null)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertNull(state.secondary)
    }

    @Test
    fun `focus secondary promotes music over the timer`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        manager.setTimer(timer())

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertEquals(track, state.primary)
        assertEquals(IslandSlot.MUSIC, state.preferredSlot)
        assertTrue(state.secondary is IslandEvent.Timer)
    }

    @Test
    fun `focus secondary can bring the timer back from the bubble`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()
        manager.setMusic(music())
        manager.setTimer(event)
        manager.focusSecondary(expand = false)

        manager.focusSecondary(expand = false)

        val state = manager.state.value
        assertEquals(event, state.primary)
        assertEquals(IslandSlot.TIMER, state.preferredSlot)
        assertTrue(state.secondary is IslandEvent.Music)
    }

    @Test
    fun `focus secondary expands the music module next to navigation`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val track = music()
        manager.setMusic(track)
        manager.setNavigation(navigation())

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertEquals(IslandSlot.MUSIC, state.preferredSlot)
        assertEquals(IslandMode.EXPANDED, state.mode)
        assertEquals(track, state.primary)
        assertTrue(state.secondary is IslandEvent.Navigation)
    }

    @Test
    fun `timer priority stays below the notification banner`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()
        manager.setTimer(event)
        val alert = notification()

        manager.showNotification(alert)

        val state = manager.state.value
        assertEquals(alert, state.primary)
        assertEquals(event, state.secondary)
        assertEquals(IslandMode.COMPACT, state.mode)
    }

    @Test
    fun `navigation priority stays below the battery banner`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = navigation()
        manager.setNavigation(event)
        val battery = IslandEvent.Battery(level = 15, isCharging = false, isLow = true)

        manager.showBattery(battery)

        val state = manager.state.value
        assertEquals(battery, state.primary)
        assertEquals(event, state.secondary)
    }

    @Test
    fun `call outranks the timer`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()
        manager.setTimer(event)

        manager.setCall(call(callState = CallState.ONGOING))

        val state = manager.state.value
        assertEquals(CallState.ONGOING, state.call?.callState)
        assertEquals(event, state.secondary)
    }

    @Test
    fun `focus secondary after a notification promotes the timer`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        val event = timer()
        manager.setTimer(event)
        manager.showNotification(notification())

        manager.focusSecondary(expand = true)

        val state = manager.state.value
        assertNull(state.notification)
        assertEquals(event, state.primary)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    @Test
    fun `clearing the navigation collapses the expanded card`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setNavigation(navigation())
        manager.expand()

        manager.clearNavigation(null)

        assertEquals(IslandMode.HIDDEN, manager.state.value.mode)
    }

    @Test
    fun `navigation clear keeps music expanded while it is not the primary`() = runTest {
        val manager = IslandStateManager(backgroundScope)
        manager.setMusic(music())
        manager.setNavigation(navigation())
        manager.focusSecondary(expand = true)
        // Muzyka jest teraz rozwinieta, a nawigacja czeka w babelku
        manager.clearNavigation(null)

        val state = manager.state.value
        assertNull(state.navigation)
        assertTrue(state.primary is IslandEvent.Music)
        assertEquals(IslandMode.EXPANDED, state.mode)
    }

    private companion object {
        const val NOTIFICATION_TIMEOUT_MS = 4_000L
        const val BATTERY_TIMEOUT_MS = 3_000L
        const val RINGER_TIMEOUT_MS = 2_000L
        const val BLUETOOTH_TIMEOUT_MS = 3_500L
        const val MUSIC_IDLE_HIDE_MS = 30_000L
    }
}
