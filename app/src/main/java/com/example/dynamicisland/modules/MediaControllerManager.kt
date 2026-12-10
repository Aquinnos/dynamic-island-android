package com.example.dynamicisland.modules

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.dynamicisland.service.IslandNotificationService
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.MusicControls

class MediaControllerManager(
    context: Context,
    private val stateManager: IslandStateManager,
    // Wylaczony modul muzyki nie publikuje nowych utworow; domyslna wartosc
    // zostawia zachowanie bez zmian dla istniejacych testow i wywolan.
    private val isEnabled: () -> Boolean = { true },
) {

    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, IslandNotificationService::class.java)
    private var registered = false

    // Callback trzymamy na WSZYSTKICH aktywnych sesjach, nie tylko na wybranej.
    // Wczesniej jeden "wybrany" kontroler gubil start muzyki w innej aplikacji:
    // lista aktywnych sesji sie nie zmienia, wiec nikt nie dowiadywal sie o PLAYING.
    private val boundSessions = mutableListOf<BoundSession>()
    private var controller: MediaController? = null

    // Uprawnienie bywa chwilowo niedostepne (np. tuz po aktualizacji APK) - probujemy ponownie
    private val retryHandler = Handler(Looper.getMainLooper())
    private var retryAttempts = 0

    // Okladka i kolor licza sie raz na utwor: playback state leci co tick, a trzymanie
    // pelnorozdzielczosci bitmapy kosztuje pamiec i konwersje przy kazdym odswiezeniu.
    // W cache zostaje maly ImageBitmap (max 160 px) razem z kolorami akcentu.
    private var cachedArt: CachedArt? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attach(controllers)
    }

    private inner class BoundSession(val controller: MediaController) {
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()

            override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()

            override fun onSessionDestroyed() {
                detach(this@BoundSession)
                refresh()
            }
        }
    }

    fun register() {
        if (registered) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
        } catch (e: SecurityException) {
            // Brak granted notification access - sesje medialne niedostepne, ale sprobujemy pozniej
            scheduleRetry()
            return
        }
        // Wyciecie uprawnien miedzy dodaniem listenera i pobraniem sesji nie moze zostawic smieci
        val sessions = try {
            sessionManager.getActiveSessions(listenerComponent)
        } catch (e: SecurityException) {
            sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
            scheduleRetry()
            return
        }
        registered = true
        retryAttempts = 0
        attach(sessions)
    }

    fun unregister() {
        retryHandler.removeCallbacksAndMessages(null)
        retryAttempts = 0
        if (!registered) {
            clearSessions()
            return
        }
        registered = false
        sessionManager.removeOnActiveSessionsChangedListener(sessionsListener)
        clearSessions()
        stateManager.setMusic(null)
    }

    // Podpina callback do kazdej aktywnej sesji i odpina te, ktore zniknely.
    // Dzieki temu PLAYING w dowolnej aplikacji od razu trafia do wyspy.
    private fun attach(controllers: List<MediaController>?) {
        val incoming = controllers.orEmpty()
        boundSessions
            .filter { bound -> incoming.none { it.sessionToken == bound.controller.sessionToken } }
            .forEach { detach(it) }
        incoming.forEach { candidate ->
            if (boundSessions.none { it.controller.sessionToken == candidate.sessionToken }) {
                val bound = BoundSession(candidate)
                candidate.registerCallback(bound.callback)
                boundSessions += bound
            }
        }
        refresh()
    }

    private fun detach(bound: BoundSession) {
        bound.controller.unregisterCallback(bound.callback)
        boundSessions.remove(bound)
    }

    private fun clearSessions() {
        boundSessions.forEach { it.controller.unregisterCallback(it.callback) }
        boundSessions.clear()
        controller = null
    }

    // Wybor jest zawsze swiezy: grajaca sesja wygrywa z pauza i z pustymi sesjami systemowymi
    // Publiczne, bo po ponownym wlaczeniu modulu serwis chce odswiezyc aktualny utwor
    // bez czekania na kolejny callback sesji medialnej.
    fun refresh() {
        controller = pickSession()
        publish()
    }

    private fun pickSession(): MediaController? {
        val sessions = boundSessions.map { it.controller }
        val index = pickSessionIndex(
            sessions.map {
                SessionSnapshot(
                    isPlaying = it.playbackState?.state == PlaybackState.STATE_PLAYING,
                    hasTitle = !it.metadata?.titleOrNull().isNullOrBlank(),
                )
            },
        )
        return sessions.getOrNull(index)
    }

    private fun publish() {
        if (!isEnabled()) {
            // Wylaczony modul nie moze zostawic starego utworu na wyspie.
            stateManager.setMusic(null)
            return
        }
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
        val title = metadata.titleOrNull()
        if (title.isNullOrBlank()) {
            stateManager.setMusic(null)
            return
        }
        val artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val presentation = artworkPresentation(art, title, artist)
        val playbackState = active.playbackState
        stateManager.setMusic(
            IslandEvent.Music(
                title = title,
                artist = artist,
                isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING,
                albumArt = presentation?.image,
                controls = controlsFor(active),
                durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    .coerceAtLeast(0L),
                positionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L,
                positionUpdatedAtMs = playbackState?.lastPositionUpdateTime ?: 0L,
                playbackSpeed = playbackState?.playbackSpeed ?: 1f,
                accentColorArgb = presentation?.accentArgb,
            ),
        )
    }

    // Jedna konwersja na utwor: okladka jest skalowana do 160 px i cache'owana razem
    // z kolorem akcentu. Kolejne ticki playback state nie dotykaja pelnej bitmapy.
    private fun artworkPresentation(art: Bitmap?, title: String, artist: String): CachedArt? {
        if (art == null) {
            cachedArt = null
            return null
        }
        val key = AccentCacheKey(
            identityHash = System.identityHashCode(art),
            pixelBytes = art.byteCount,
            title = title,
            artist = artist,
        )
        cachedArt?.takeIf { it.key == key }?.let { return it }
        val presentation = CachedArt(
            key = key,
            image = downscaledArt(art).asImageBitmap(),
            accentArgb = ArtworkColorExtractor.extractFromBitmap(art),
        )
        cachedArt = presentation
        return presentation
    }

    // Mniejsza okladka w UI nie potrzebuje pelnej rozdzielczosci; createScaledBitmap
    // uruchamia sie tylko dla obrazow wiekszych niz limit, wiec male ikony zostaja bez kopii.
    private fun downscaledArt(art: Bitmap): Bitmap {
        val (width, height) = computeScaledDimensions(art.width, art.height, MAX_ART_EDGE_PX)
        if (width == art.width && height == art.height) return art
        return Bitmap.createScaledBitmap(art, width, height, true)
    }

    private fun scheduleRetry() {
        if (retryAttempts >= MAX_RETRY_ATTEMPTS) return
        retryAttempts += 1
        retryHandler.postDelayed({ register() }, RETRY_DELAY_MS)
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

        // Seek jest asynchroniczny: nowa pozycje przyniesie onPlaybackStateChanged -> publish()
        override fun seekTo(positionMs: Long) {
            controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
        }

        override fun openSession() {
            try {
                controller.sessionActivity?.send()
            } catch (e: PendingIntent.CanceledException) {
                // Sesja zniknela - nie ma dokad otwierac
            }
        }
    }

    private companion object {
        const val RETRY_DELAY_MS = 2_000L
        const val MAX_RETRY_ATTEMPTS = 5
        // Wyspa pokazuje okladke najwyzej w karcie rozwinietej, wiec 160 px wystarcza
        const val MAX_ART_EDGE_PX = 160
    }
}

private fun MediaMetadata.titleOrNull(): String? =
    getString(MediaMetadata.METADATA_KEY_TITLE)
        ?: getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

// Miniatura sesji do czystego wyboru - bez Androida, wiec regula jest testowalna w JVM
internal data class SessionSnapshot(
    val isPlaying: Boolean,
    val hasTitle: Boolean,
)

// Grajaca sesja bije pauze i puste sesje systemowe (np. sesje podcastow z samym stanem NONE),
// a sesja z tytulem bije taka bez metadanych. -1 = brak kandydatow.
internal fun pickSessionIndex(sessions: List<SessionSnapshot>): Int {
    val playing = sessions.indexOfFirst { it.isPlaying }
    if (playing >= 0) return playing
    val withTitle = sessions.indexOfFirst { it.hasTitle }
    if (withTitle >= 0) return withTitle
    return if (sessions.isEmpty()) -1 else 0
}

// Klucz celowo nie trzyma referencji do pelnej okladki: identityHashCode + rozmiar pikseli
// wystarczaja do wykrycia nowego utworu, a kilkumegabajtowa bitmapa nie zostaje w pamieci
// po zmianie metadanych. Kolizja grozi tylko kosmetycznie starym kolorem akcentu.
private data class AccentCacheKey(
    val identityHash: Int,
    val pixelBytes: Int,
    val title: String,
    val artist: String,
)

// Wynik jednej konwersji utworu: mala okladka dla UI i kolor akcentu z oryginalu
private data class CachedArt(
    val key: AccentCacheKey,
    val image: ImageBitmap,
    val accentArgb: Int?,
)