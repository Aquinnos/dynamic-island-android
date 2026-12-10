package com.example.dynamicisland.modules

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager

// Czysty detektor przejsc baterii - bez Androida, wiec testuje sie w JVM.
// Pierwszy odczyt to tylko baza (serwis startuje z dowolnym poziomem naladowania),
// wiec baner pojawia sie dopiero przy realnej zmianie stanu.
class BatteryAlertDetector {

    private var initialized = false
    private var wasCharging = false
    private var alertedTen = false
    private var alertedTwenty = false

    fun onBatteryUpdate(level: Int, isCharging: Boolean): IslandEvent.Battery? {
        val percent = level.coerceIn(0, 100)
        if (!initialized) {
            initialized = true
            wasCharging = isCharging
            // Baza nie alarmuje, ale poziomy ponizej progow zostaja "nieuzbrojone",
            // zeby kolejny broadcast nie powtarzal baneru sprzed startu serwisu.
            if (isCharging) {
                resetThresholds()
            } else if (percent <= 10) {
                alertedTen = true
                alertedTwenty = true
            } else if (percent <= 20) {
                alertedTwenty = true
            }
            return null
        }

        if (isCharging) {
            resetThresholds()
            val startedCharging = !wasCharging
            wasCharging = true
            return if (startedCharging) {
                IslandEvent.Battery(level = percent, isCharging = true, isLow = false)
            } else {
                null
            }
        }

        wasCharging = false
        if (percent > 20) {
            resetThresholds()
            return null
        }
        return when {
            percent <= 10 && !alertedTen -> {
                // Prog 10 zjada takze prog 20 - powrot do 15% nie moze dac drugiego baneru
                alertedTen = true
                alertedTwenty = true
                IslandEvent.Battery(level = percent, isCharging = false, isLow = true)
            }
            percent <= 20 && !alertedTwenty -> {
                alertedTwenty = true
                IslandEvent.Battery(level = percent, isCharging = false, isLow = true)
            }
            else -> null
        }
    }

    // Ponowne wlaczenie modulu baterii musi zaczac od nowa: pierwszy odczyt jest tylko baza,
    // wiec rejestracja nie strzela banerem ze stanu sprzed wylaczenia.
    fun reset() {
        initialized = false
        wasCharging = false
        resetThresholds()
    }

    private fun resetThresholds() {
        alertedTen = false
        alertedTwenty = false
    }
}

// Nasluchuje zmian baterii i zasilania; kazde przejscie przekazuje do wyspy.
class BatteryController(
    private val context: Context,
    private val stateManager: IslandStateManager,
    // Dodatkowa bramka na wypadek wyscigu z przelacznikiem: zdarzenie sprzed unregister()
    // nie moze opublikowac baneru po wylaczeniu modulu.
    private val isEnabled: () -> Boolean = { true },
) {

    private val detector = BatteryAlertDetector()
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val snapshot = readSnapshot(intent, action) ?: return
            val event = detector.onBatteryUpdate(snapshot.level, snapshot.isCharging) ?: return
            if (isEnabled()) stateManager.showBattery(event)
        }
    }

    fun register() {
        if (registered) return
        // Kazdy start (w tym ponowne wlaczenie modulu) ustawia swieza baze detektora
        detector.reset()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        context.registerReceiver(receiver, filter)
        registered = true
    }

    fun unregister() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    private data class Snapshot(val level: Int, val isCharging: Boolean)

    // ACTION_POWER_* nie zawsze wozi poziom naladowania, wiec wtedy siegamy po sticky
    // ACTION_BATTERY_CHANGED. Brak danych = brak zdarzenia (zadnych wyjatkow w serwisie).
    private fun readSnapshot(intent: Intent, action: String): Snapshot? {
        val source = if (intent.hasExtra(BatteryManager.EXTRA_LEVEL)) {
            intent
        } else {
            stickyBatteryIntent()
        }
        val level = source?.let { readLevel(it) } ?: return null
        val isCharging = when (action) {
            Intent.ACTION_POWER_CONNECTED -> true
            Intent.ACTION_POWER_DISCONNECTED -> false
            else -> source.readCharging()
        }
        return Snapshot(level, isCharging)
    }

    private fun stickyBatteryIntent(): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    private fun readLevel(intent: Intent): Int? {
        val rawLevel = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (rawLevel < 0 || scale <= 0) return null
        return ((rawLevel * 100) / scale).coerceIn(0, 100)
    }

    private fun Intent.readCharging(): Boolean {
        val plugged = getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val status = getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        return plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING
    }
}