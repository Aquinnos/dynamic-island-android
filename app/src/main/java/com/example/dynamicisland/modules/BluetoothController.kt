package com.example.dynamicisland.modules

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import com.example.dynamicisland.R
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.ui.setup.isBluetoothConnectGranted

// Ukryte, ale stabilne stale AOSP: poziom baterii akcesorium (np. AirPods)
internal const val ACTION_BATTERY_LEVEL_CHANGED =
    "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
internal const val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

// Czysty tracker polaczen - bez Androida, wiec testuje sie w JVM.
// System wysyla kilka broadcastow naraz dla jednego urzadzenia (ACL + A2DP + Headset),
// dlatego cooldown tlumi duplikaty, a poziomy baterii sa cache'owane per adres.
class BluetoothConnectionTracker(private val cooldownMs: Long = 5_000L) {

    private var lastAddress: String? = null
    private var lastDeviceName: String? = null
    private var lastConnectedAtMs = Long.MIN_VALUE
    private val batteryByAddress = mutableMapOf<String, Int>()

    // -1 albo 101 z niektorych urzadzen to brak danych, nie realny poziom
    fun sanitizeBattery(raw: Int): Int? = raw.takeIf { it in 0..100 }

    fun onDeviceConnected(address: String, name: String, nowMs: Long): IslandEvent.Bluetooth? {
        val duplicate = address == lastAddress && nowMs - lastConnectedAtMs < cooldownMs
        if (duplicate) return null
        lastAddress = address
        lastDeviceName = name
        lastConnectedAtMs = nowMs
        return IslandEvent.Bluetooth(deviceName = name, batteryPercent = batteryByAddress[address])
    }

    // Zwraca para (nazwa, poziom) tylko dla ostatnio podlaczonego urzadzenia, zeby
    // aktywny baner mogl zaktualizowac procent bez restartu. Pozostale adresy tylko cache'ujemy.
    fun onBatteryLevelChanged(address: String, rawLevel: Int): Pair<String, Int>? {
        val level = sanitizeBattery(rawLevel) ?: return null
        batteryByAddress[address] = level
        return if (address == lastAddress) lastDeviceName?.let { it to level } else null
    }
}

// Nasluchuje polaczen audio (A2DP/Headset), ACL i poziomu baterii akcesorium.
// Kazde realne polaczenie przekazuje do wyspy jako krotki baner w stylu AirPods.
class BluetoothController(
    private val context: Context,
    private val stateManager: IslandStateManager,
    // Dodatkowa bramka: zdarzenie sprzed unregister() nie publikuje baneru.
    private val isEnabled: () -> Boolean = { true },
) {

    private val tracker = BluetoothConnectionTracker()
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                -> {
                    if (!intent.isConnectedProfileEvent()) return
                    onConnected(intent.bluetoothDevice() ?: return, requireAudioClass = false)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED ->
                    onConnected(intent.bluetoothDevice() ?: return, requireAudioClass = true)
                ACTION_BATTERY_LEVEL_CHANGED -> onBatteryLevel(intent)
            }
        }
    }

    fun register() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        registered = true
    }

    fun unregister() {
        if (!registered) return
        context.unregisterReceiver(receiver)
        registered = false
    }

    private fun onConnected(device: BluetoothDevice, requireAudioClass: Boolean) {
        if (!isBluetoothConnectGranted(context)) return
        val event = try {
            // ACL lapie wszystkie urzadzenia; profil audio tylko sluchawki i glosniki
            if (requireAudioClass &&
                device.bluetoothClass?.majorDeviceClass != BluetoothClass.Device.Major.AUDIO_VIDEO
            ) {
                return
            }
            val address = device.address ?: return
            tracker.onDeviceConnected(address, device.readDisplayName(), SystemClock.elapsedRealtime())
                ?: return
        } catch (e: SecurityException) {
            // BLUETOOTH_CONNECT odebrane w trakcie - nie wywalamy serwisu
            return
        }
        if (isEnabled()) stateManager.showBluetooth(event)
    }

    private fun onBatteryLevel(intent: Intent) {
        val device = intent.bluetoothDevice() ?: return
        if (!isBluetoothConnectGranted(context)) return
        val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, Int.MIN_VALUE)
        val address = try {
            device.address ?: return
        } catch (e: SecurityException) {
            return
        }
        val update = tracker.onBatteryLevelChanged(address, level) ?: return
        if (isEnabled()) stateManager.updateBluetoothBattery(update.first, update.second)
    }

    private fun Intent.isConnectedProfileEvent(): Boolean =
        getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED) ==
            BluetoothProfile.STATE_CONNECTED

    private fun Intent.bluetoothDevice(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    // alias (API 30+) to nazwa ustawiona przez uzytkownika, np. "AirPods Pro".
    // Puste/ukryte nazwy dostaja lokalna etykiete, zeby baner nigdy nie byl pusty.
    private fun BluetoothDevice.readDisplayName(): String {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) alias else name
        return raw?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.island_bluetooth_default_name)
    }
}