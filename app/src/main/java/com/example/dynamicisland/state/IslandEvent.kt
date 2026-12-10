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
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        // elapsedRealtime() z PlaybackState.lastPositionUpdateTime - punkt odniesienia interpolacji
        val positionUpdatedAtMs: Long = 0L,
        val playbackSpeed: Float = 1f,
        // Wyciagniety z okladki kolor ARGB; null = brak okladki, UI wraca do MusicColor
        val accentColorArgb: Int? = null,
    ) : IslandEvent

    data object Flashlight : IslandEvent

    // Krotki baner baterii: ladowanie albo niski poziom. isLow wybiera czerwony akcent,
    // a level steruje animowanym pierscieniem procentowym w pigulce.
    data class Battery(
        val level: Int,
        val isCharging: Boolean,
        val isLow: Boolean,
    ) : IslandEvent

    data class Notification(
        val appName: String,
        val title: String,
        val text: String,
        val icon: ImageBitmap? = null,
        val contentIntent: PendingIntent? = null,
        val key: String = "",
        // Przyciski akcji powiadomienia (Mark as read, Archive, Delete...). Puste dla
        // powiadomien bez akcji; symulowane powiadomienie dostaje przykladowe akcje lokalne.
        val actions: List<NotificationAction> = emptyList(),
        // Symulowane powiadomienie z ekranu konfiguracji: brak prawdziwego klucza systemowego,
        // wiec X nie probuje anulowac powiadomienia przez NotificationListenerService.
        val isSimulated: Boolean = false,
    ) : IslandEvent

    // Krotki baner trybu dzwonka (2 s): cichy, wibracja albo dzwonek.
    data class RingerMode(val state: RingerState) : IslandEvent

    // Baner podlaczenia sluchawek (AirPods-style, 3.5 s). Poziom baterii jest opcjonalny,
    // bo nie kazde urzadzenie go raportuje.
    data class Bluetooth(
        val deviceName: String,
        val batteryPercent: Int? = null,
    ) : IslandEvent

    // Zywy licznik: timer (odliczanie do targetOrBaseTimeMs) albo stoper (czas od
    // targetOrBaseTimeMs). Intencje Pause/Stop pochodza z akcji powiadomienia, wiec
    // wyspa nie potrzebuje wlasnego polaczenia z aplikacja zegara.
    data class Timer(
        val label: String,
        val targetOrBaseTimeMs: Long,
        val isCountDown: Boolean,
        val isPaused: Boolean = false,
        // Zamrozony czas pozostaly po pauzie; bez niego licznik liczy dalej od target/base.
        val remainingMsWhenPaused: Long? = null,
        val pauseResumeIntent: PendingIntent? = null,
        val stopIntent: PendingIntent? = null,
        val contentIntent: PendingIntent? = null,
        val key: String = "",
        // Symulowany timer z ekranu konfiguracji: Pauza/Wznow i Stop dzialaja lokalnie.
        val isSimulated: Boolean = false,
    ) : IslandEvent

    // Nawigacja: instrukcja manewru, dystans, ETA i ikona manewru z powiadomienia.
    data class Navigation(
        val instruction: String,
        val distance: String? = null,
        val eta: String? = null,
        val maneuverIcon: ImageBitmap? = null,
        val contentIntent: PendingIntent? = null,
        val key: String = "",
        val isSimulated: Boolean = false,
    ) : IslandEvent

    // Rozmowa telefoniczna: przychodzaca (przyciski Odbierz/Odrzuc) albo trwajaca
    // (zywy licznik + zawies sie). Intencje pochodza wprost z akcji powiadomienia,
    // wiec wyspa nie potrzebuje wlasnego polaczenia z telefonem.
    data class Call(
        val callerName: String,
        val subtitle: String? = null,
        val callState: CallState,
        val avatar: ImageBitmap? = null,
        val startedAtMs: Long? = null,
        val answerIntent: PendingIntent? = null,
        val declineOrHangupIntent: PendingIntent? = null,
        val contentIntent: PendingIntent? = null,
        val key: String = "",
        // Symulowana rozmowa z ekranu konfiguracji: nie ma zadnych PendingIntent,
        // wiec Odbierz/Odrzuc przechodza w stan lokalny zamiast wysylac akcje do dialera.
        val isSimulated: Boolean = false,
    ) : IslandEvent
}

// Jedna akcja powiadomienia pokazywana jako kapsulka w rozwiniętej karcie. Intencja
// pochodzi wprost z Notification.Action; symulowane akcje maja intent == null i tylko
// zamykaja powiadomienie, zeby symulator dalo sie przetestowac bez zadnej aplikacji.
data class NotificationAction(
    val title: String,
    val intent: PendingIntent? = null,
    val isSimulated: Boolean = false,
)

// Dwa stany, ktore wyspa potrafi rozroznic na podstawie powiadomienia o rozmowie.
enum class CallState { INCOMING, ONGOING }

// Trzy tryby AudioManagera, ktore wyspa potrafi rozroznic.
enum class RingerState { SILENT, VIBRATE, NORMAL }

interface MusicControls {
    fun playPause()
    fun next()
    fun previous()
    fun openSession()
    fun seekTo(positionMs: Long)
}