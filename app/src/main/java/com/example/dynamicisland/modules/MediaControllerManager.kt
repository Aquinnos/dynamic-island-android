package com.example.dynamicisland.modules

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import androidx.compose.ui.graphics.asImageBitmap
import com.example.dynamicisland.service.IslandNotificationService
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.MusicControls

class MediaControllerManager(
    context: Context,
    private val stateManager: IslandStateManager,
) {

    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, IslandNotificationService::class.java)
    private var controller: MediaController? = null
    private var registered = false

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attach(controllers)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()

        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()

        override fun onSessionDestroyed() {
            controller?.unregisterCallback(this)
            controller = null
            publish()
        }
    }

    fun register() {
        if (registered) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
        } catch (e: SecurityException) {
            // Brak granted notification access - sesje medialne niedostepne
            return
        }
        registered = true
        attach(sessionManager.getActiveSessions(listenerComponent))
    }

    fun unregister() {
        if (!registered) return
        registered = false
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        detach()
        stateManager.setMusic(null)
    }

    private fun attach(controllers: List<MediaController>?) {
        val pick = controllers?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers?.firstOrNull()
        if (pick?.sessionToken == controller?.sessionToken) {
            publish()
            return
        }
        detach()
        controller = pick
        pick?.registerCallback(controllerCallback)
        publish()
    }

    private fun detach() {
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun publish() {
        val active = controller
        if (active == null) {
            stateManager.setMusic(null)
            return
        }
        val metadata = active.metadata
        if (metadata == null) {
            stateManager.setMusic(null)
            return
        }
        val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) {
            stateManager.setMusic(null)
            return
        }
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        stateManager.setMusic(
            IslandEvent.Music(
                title = title,
                artist = artist,
                isPlaying = active.playbackState?.state == PlaybackState.STATE_PLAYING,
                albumArt = art?.asImageBitmap(),
                controls = controlsFor(active),
            ),
        )
    }

    private fun controlsFor(controller: MediaController): MusicControls = object : MusicControls {
        override fun playPause() {
            if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
        }

        override fun next() = controller.transportControls.skipToNext()

        override fun previous() = controller.transportControls.skipToPrevious()

        override fun openSession() {
            try {
                controller.sessionActivity?.send()
            } catch (e: PendingIntent.CanceledException) {
                // Sesja zniknela - nie ma dokad otwierac
            }
        }
    }
}