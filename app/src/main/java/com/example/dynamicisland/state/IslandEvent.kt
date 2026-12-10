package com.example.dynamicisland.state

import android.app.PendingIntent
import androidx.compose.ui.graphics.ImageBitmap

sealed interface IslandEvent {
    data class Music(
        val title: String,
        val artist: String,
        val isPlaying: Boolean,
        val albumArt: ImageBitmap? = null,
        val controls: MusicControls? = null,
    ) : IslandEvent

    data object Flashlight : IslandEvent

    data class Notification(
        val appName: String,
        val title: String,
        val text: String,
        val icon: ImageBitmap? = null,
        val contentIntent: PendingIntent? = null,
        val key: String = "",
    ) : IslandEvent
}

interface MusicControls {
    fun playPause()
    fun next()
    fun previous()
    fun openSession()
}