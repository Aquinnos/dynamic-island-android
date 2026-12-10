package com.example.dynamicisland.service

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Reczne przejscia LifecycleRegistry rzucaja wyjatkiem, gdy zdarzenie nie pasuje do stanu.
// Tabela decyzyjna jest czysta, wiec kazde przejscie da sie sprawdzic w JVM.
class OverlayLifecycleOwnerTest {

    @Test
    fun `create start resume and pause are accepted in order`() {
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.INITIALIZED, Lifecycle.Event.ON_CREATE))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.CREATED, Lifecycle.Event.ON_START))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.STARTED, Lifecycle.Event.ON_RESUME))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.RESUMED, Lifecycle.Event.ON_PAUSE))
    }

    @Test
    fun `repeated start resume and pause are ignored`() {
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.STARTED, Lifecycle.Event.ON_START))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.RESUMED, Lifecycle.Event.ON_RESUME))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.STARTED, Lifecycle.Event.ON_PAUSE))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.CREATED, Lifecycle.Event.ON_STOP))
    }

    @Test
    fun `stop is accepted from resumed and from started`() {
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.RESUMED, Lifecycle.Event.ON_STOP))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.STARTED, Lifecycle.Event.ON_STOP))
    }

    @Test
    fun `events that would move upwards are rejected`() {
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.CREATED, Lifecycle.Event.ON_RESUME))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.CREATED, Lifecycle.Event.ON_PAUSE))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.INITIALIZED, Lifecycle.Event.ON_START))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.INITIALIZED, Lifecycle.Event.ON_RESUME))
    }

    @Test
    fun `destroy is accepted from created stopped and started states`() {
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.CREATED, Lifecycle.Event.ON_DESTROY))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.STARTED, Lifecycle.Event.ON_DESTROY))
        assertTrue(canDispatchLifecycleEvent(Lifecycle.State.RESUMED, Lifecycle.Event.ON_DESTROY))
    }

    @Test
    fun `destroy before create and after destroy is rejected`() {
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.INITIALIZED, Lifecycle.Event.ON_DESTROY))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.DESTROYED, Lifecycle.Event.ON_DESTROY))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.DESTROYED, Lifecycle.Event.ON_START))
        assertFalse(canDispatchLifecycleEvent(Lifecycle.State.DESTROYED, Lifecycle.Event.ON_RESUME))
    }
}