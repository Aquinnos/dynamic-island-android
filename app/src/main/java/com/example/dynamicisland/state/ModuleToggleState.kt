package com.example.dynamicisland.state

import com.example.dynamicisland.data.IslandSettings

// Moduly, ktore maja wlasny przelacznik w ustawieniach.
enum class IslandModule {
    MUSIC,
    NOTIFICATIONS,
    FLASHLIGHT,
    BATTERY,
    RINGER,
    BLUETOOTH,
    CALLS,
    TIMER,
    NAVIGATION,
}

// Migawka przelacznikow modulow - czysta kopia ustawien, wiec przejscia
// true -> false i false -> true daja sie przetestowac bez Androida.
data class ModuleToggleState(
    val music: Boolean = true,
    val notifications: Boolean = true,
    val flashlight: Boolean = true,
    val battery: Boolean = true,
    val ringer: Boolean = true,
    val bluetooth: Boolean = true,
    val calls: Boolean = true,
    val timer: Boolean = true,
    val navigation: Boolean = true,
) {

    fun isEnabled(module: IslandModule): Boolean = when (module) {
        IslandModule.MUSIC -> music
        IslandModule.NOTIFICATIONS -> notifications
        IslandModule.FLASHLIGHT -> flashlight
        IslandModule.BATTERY -> battery
        IslandModule.RINGER -> ringer
        IslandModule.BLUETOOTH -> bluetooth
        IslandModule.CALLS -> calls
        IslandModule.TIMER -> timer
        IslandModule.NAVIGATION -> navigation
    }

    companion object {
        fun from(settings: IslandSettings): ModuleToggleState = ModuleToggleState(
            music = settings.musicEnabled,
            notifications = settings.notificationsEnabled,
            flashlight = settings.flashlightEnabled,
            battery = settings.batteryEnabled,
            ringer = settings.ringerEnabled,
            bluetooth = settings.bluetoothEnabled,
            calls = settings.callsEnabled,
            timer = settings.timerEnabled,
            navigation = settings.navigationEnabled,
        )
    }
}

// Moduly wylaczone w tej zmianie: true -> false. Ich aktywny stan trzeba natychmiast wyczyscic.
fun modulesDisabled(
    previous: ModuleToggleState,
    next: ModuleToggleState,
): Set<IslandModule> = IslandModule.entries.filterTo(mutableSetOf()) { module ->
    previous.isEnabled(module) && !next.isEnabled(module)
}

// Moduly wlaczone w tej zmianie: false -> true. Moduly stale (np. muzyka) moga wymagac odswiezenia.
fun modulesEnabled(
    previous: ModuleToggleState,
    next: ModuleToggleState,
): Set<IslandModule> = IslandModule.entries.filterTo(mutableSetOf()) { module ->
    !previous.isEnabled(module) && next.isEnabled(module)
}

// Natychmiastowe czyszczenie stanu wylaczonych modulow. Wydzielone z serwisu,
// zeby mapowanie modul -> akcja dalo sie przetestowac w JVM.
fun clearModules(modules: Set<IslandModule>, stateManager: IslandStateManager) {
    modules.forEach { module ->
        when (module) {
            IslandModule.MUSIC -> stateManager.setMusic(null)
            IslandModule.NOTIFICATIONS -> stateManager.dismissNotification()
            IslandModule.FLASHLIGHT -> stateManager.setFlashlight(false)
            IslandModule.BATTERY -> stateManager.dismissBattery()
            IslandModule.RINGER -> stateManager.dismissRingerMode()
            IslandModule.BLUETOOTH -> stateManager.dismissBluetooth()
            IslandModule.CALLS -> stateManager.clearCall(null)
            IslandModule.TIMER -> stateManager.clearTimer(null)
            IslandModule.NAVIGATION -> stateManager.clearNavigation(null)
        }
    }
}