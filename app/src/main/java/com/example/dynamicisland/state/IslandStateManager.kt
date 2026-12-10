package com.example.dynamicisland.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IslandMode { HIDDEN, COMPACT, EXPANDED }

data class IslandUiState(
    val music: IslandEvent.Music? = null,
    val flashlight: Boolean = false,
    val notification: IslandEvent.Notification? = null,
    val mode: IslandMode = IslandMode.HIDDEN,
) {
    val primary: IslandEvent?
        get() = notification ?: music ?: IslandEvent.Flashlight.takeIf { flashlight }

    val secondary: IslandEvent?
        get() = when {
            notification != null -> music ?: IslandEvent.Flashlight.takeIf { flashlight }
            music != null && flashlight -> IslandEvent.Flashlight
            else -> null
        }
}

class IslandStateManager(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    private var notificationJob: Job? = null
    private var musicHideJob: Job? = null

    fun setMusic(music: IslandEvent.Music?) {
        musicHideJob?.cancel()
        musicHideJob = null
        if (music != null && !music.isPlaying) {
            musicHideJob = scope.launch {
                delay(MUSIC_IDLE_HIDE_MS)
                setMusic(null)
            }
        }
        _state.update { it.copy(music = music).withConsistentMode() }
    }

    fun setFlashlight(active: Boolean) {
        _state.update { it.copy(flashlight = active).withConsistentMode() }
    }

    fun showNotification(notification: IslandEvent.Notification) {
        notificationJob?.cancel()
        _state.update { it.copy(notification = notification, mode = IslandMode.COMPACT) }
        notificationJob = scope.launch {
            delay(NOTIFICATION_TIMEOUT_MS)
            dismissNotification()
        }
    }

    fun dismissNotification() {
        notificationJob?.cancel()
        notificationJob = null
        _state.update { it.copy(notification = null).withConsistentMode() }
    }

    fun expand() {
        _state.update {
            if (it.primary == null) it else it.copy(mode = IslandMode.EXPANDED)
        }
    }

    fun collapse() {
        _state.update { it.copy(mode = IslandMode.COMPACT).withConsistentMode() }
    }

    private fun IslandUiState.withConsistentMode(): IslandUiState = when {
        primary == null -> copy(mode = IslandMode.HIDDEN)
        mode == IslandMode.EXPANDED -> this
        else -> copy(mode = IslandMode.COMPACT)
    }

    private companion object {
        const val NOTIFICATION_TIMEOUT_MS = 4_000L
        const val MUSIC_IDLE_HIDE_MS = 30_000L
    }
}