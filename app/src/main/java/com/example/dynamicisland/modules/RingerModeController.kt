package com.example.dynamicisland.modules

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.RingerState

// Czysty detektor przejsc trybu dzwonka - bez Androida, wiec testuje sie w JVM.
// Seed ustawia baze (stan z chwili startu serwisu), wiec start nie pokazuje baneru:
// zdarzenie pojawia sie dopiero przy realnej zmianie SILENT/VIBRATE/NORMAL.
class RingerModeDetector {

    private var last: RingerState? = null

    fun seed(initial: RingerState) {
        last = initial
    }

    fun onModeChanged(next: RingerState): RingerState? {
        val previous = last
        last = next
        return if (previous == null || previous == next) null else next
    }
}

// Nasluchuje systemowego broadcastu zmiany trybu dzwonka i przekazuje przejscia do wyspy.
class RingerModeController(
    private val context: Context,
    private val stateManager: IslandStateManager,
    // Dodatkowa bramka: zdarzenie sprzed unregister() nie publikuje baneru.
    private val isEnabled: () -> Boolean = { true },
) {

    private val detector = RingerModeDetector()
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.RINGER_MODE_CHANGED_ACTION) return
            val next = intent.readRingerState() ?: return
            val event = detector.onModeChanged(next) ?: return
            if (isEnabled()) stateManager.showRingerMode(event)
        }
    }

    fun register() {
        if (registered) return
        // Sticky stan z AudioManagera to baza - bez niej pierwszy broadcast po
        // restarcie serwisu pokazywalby baner bez zmiany trybu.
        detector.seed(audioManager?.ringerMode.toRingerState())
        context.registerReceiver(receiver, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION))
        registered = true
    }

    fun unregister() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    // EXTRA_RINGER_MODE jest w broadcastcie od API 17; brak danych = brak zdarzenia.
    private fun Intent.readRingerState(): RingerState? {
        val mode = getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
        return if (mode >= 0) mode.toRingerState() else audioManager?.ringerMode.toRingerState()
    }
}

// Mapowanie stalych AudioManagera; nieznana wartosc traktujemy jak NORMAL.
internal fun Int?.toRingerState(): RingerState = when (this) {
    AudioManager.RINGER_MODE_SILENT -> RingerState.SILENT
    AudioManager.RINGER_MODE_VIBRATE -> RingerState.VIBRATE
    else -> RingerState.NORMAL
}