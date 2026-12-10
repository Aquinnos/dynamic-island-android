package com.example.dynamicisland

import android.app.Application
import android.content.Context
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.modules.BatteryController
import com.example.dynamicisland.modules.BluetoothController
import com.example.dynamicisland.modules.FlashlightController
import com.example.dynamicisland.modules.MediaControllerManager
import com.example.dynamicisland.modules.RingerModeController
import com.example.dynamicisland.state.IslandStateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val settingsRepository = SettingsRepository(context)
    val islandStateManager = IslandStateManager(
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )
    // Most anulowania powiadomien: wyspa nie ma wlasnego polaczenia z NotificationListenerService,
    // wiec serwis rejestruje tu swoje cancelNotification, a UI tylko prosi o anulowanie klucza.
    val notificationCanceler = NotificationCanceler()
    // Kazdy kontroler czyta przelacznik na biezaco, wiec zmiana w ustawieniach dziala
    // natychmiast, bez restartu uslugi.
    val flashlightController = FlashlightController(context, islandStateManager) {
        settingsRepository.settings.value.flashlightEnabled
    }
    val mediaControllerManager = MediaControllerManager(context, islandStateManager) {
        settingsRepository.settings.value.musicEnabled
    }
    val batteryController = BatteryController(context, islandStateManager) {
        settingsRepository.settings.value.batteryEnabled
    }
    val ringerModeController = RingerModeController(context, islandStateManager) {
        settingsRepository.settings.value.ringerEnabled
    }
    val bluetoothController = BluetoothController(context, islandStateManager) {
        settingsRepository.settings.value.bluetoothEnabled
    }
}

// Lekki most miedzy wyspa a NotificationListenerService. Rejestracja jest jednokrotna
// (po onListenerConnected), a unregister czysci ja przy odlaczeniu/usunieciu serwisu,
// zeby spozniony X nie wolal martwego listenera.
class NotificationCanceler {
    private val lock = Any()
    private var cancelAction: ((String) -> Unit)? = null

    fun register(action: (String) -> Unit) {
        synchronized(lock) {
            cancelAction = action
        }
    }

    fun unregister() {
        synchronized(lock) {
            cancelAction = null
        }
    }

    fun cancel(key: String) {
        val action = synchronized(lock) { cancelAction } ?: return
        action(key)
    }
}