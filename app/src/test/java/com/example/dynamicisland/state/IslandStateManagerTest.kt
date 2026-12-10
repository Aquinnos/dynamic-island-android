package com.example.dynamicisland.state

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

    private companion object {
        const val NOTIFICATION_TIMEOUT_MS = 4_000L
        const val MUSIC_IDLE_HIDE_MS = 30_000L
    }
}
