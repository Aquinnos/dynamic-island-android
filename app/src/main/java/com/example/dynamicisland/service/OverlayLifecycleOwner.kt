package com.example.dynamicisland.service

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

// Zdarzenie ma sens tylko wtedy, gdy LifecycleRegistry faktycznie je przyjmie;
// wyslanie np. ON_RESUME z CREATED albo ON_DESTROY z INITIALIZED rzuca wyjatek.
// Tabela jest czysta, wiec kazde przejscie testuje sie w JVM.
internal fun canDispatchLifecycleEvent(
    current: Lifecycle.State,
    event: Lifecycle.Event,
): Boolean {
    if (event.targetState == current) return false
    return when (event) {
        Lifecycle.Event.ON_CREATE -> current == Lifecycle.State.INITIALIZED
        Lifecycle.Event.ON_START -> current == Lifecycle.State.CREATED
        Lifecycle.Event.ON_RESUME -> current == Lifecycle.State.STARTED
        Lifecycle.Event.ON_PAUSE -> current == Lifecycle.State.RESUMED
        Lifecycle.Event.ON_STOP ->
            current == Lifecycle.State.STARTED || current == Lifecycle.State.RESUMED
        // ON_DESTROY z INITIALIZED rzuca w LifecycleRegistry, a po DESTROYED nie ma dokad isc
        Lifecycle.Event.ON_DESTROY ->
            current != Lifecycle.State.INITIALIZED && current != Lifecycle.State.DESTROYED
        else -> false
    }
}

// Serwis nie jest Activity, wiec ComposeView potrzebuje recznego LifecycleOwnera.
// Wszystkie przejscia sa idempotentne: powtorka zdarzenia albo przejscie z nieoczekiwanego
// stanu jest po prostu pomijana zamiast wywalac serwis.
class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore get() = store

    fun onCreate(savedInstanceState: Bundle? = null) {
        savedStateController.performAttach()
        savedStateController.performRestore(savedInstanceState)
        dispatch(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() = dispatch(Lifecycle.Event.ON_START)

    fun onResume() = dispatch(Lifecycle.Event.ON_RESUME)

    fun onPause() = dispatch(Lifecycle.Event.ON_PAUSE)

    fun onStop() = dispatch(Lifecycle.Event.ON_STOP)

    fun onDestroy() {
        dispatch(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }

    private fun dispatch(event: Lifecycle.Event) {
        if (!canDispatchLifecycleEvent(lifecycleRegistry.currentState, event)) return
        lifecycleRegistry.handleLifecycleEvent(event)
    }
}