package com.example.dynamicisland.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IslandSettings(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val widthScale: Float = 1f,
    // Ukryj pigulke (alpha 0), gdy nic sie nie dzieje
    val hideWhenIdle: Boolean = false,
    // Wibracje przy tapnieciu, long pressie i swipe
    val hapticsEnabled: Boolean = true,
    // Tryb iOS: tap otwiera aplikacje, long press rozwija wyspe
    val tapOpensApp: Boolean = false,
    // Automatycznie chowaj wyspe w orientacji poziomej
    val hideInLandscape: Boolean = true,
    // Przelaczniki modulow: wylaczony modul nie publikuje nowych zdarzen,
    // a jego aktualnie widoczny stan jest natychmiast czyszczony.
    val musicEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val flashlightEnabled: Boolean = true,
    val batteryEnabled: Boolean = true,
    val ringerEnabled: Boolean = true,
    val bluetoothEnabled: Boolean = true,
    val callsEnabled: Boolean = true,
    val timerEnabled: Boolean = true,
    val navigationEnabled: Boolean = true,
    // Pakiety, ktorych powiadomienia nie trafiaja do wyspy.
    val blockedNotificationPackages: Set<String> = emptySet(),
)

// Singleton o zywotnosci aplikacji (AppContainer); listener celowo nie jest odpinany
class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _settings.value = readSettings()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun setOffsetX(value: Float) {
        prefs.edit().putFloat(KEY_OFFSET_X, value).apply()
    }

    fun setOffsetY(value: Float) {
        prefs.edit().putFloat(KEY_OFFSET_Y, value).apply()
    }

    fun setWidthScale(value: Float) {
        prefs.edit().putFloat(KEY_WIDTH_SCALE, value).apply()
    }

    // Przywraca domyslne polozenie i skale jednym zapisem, zeby wyspa nie migotala
    // miedzy trzema kolejnymi apply().
    fun resetCalibration() {
        prefs.edit()
            .putFloat(KEY_OFFSET_X, 0f)
            .putFloat(KEY_OFFSET_Y, 0f)
            .putFloat(KEY_WIDTH_SCALE, 1f)
            .apply()
    }

    fun setHideWhenIdle(value: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_WHEN_IDLE, value).apply()
    }

    fun setHapticsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, value).apply()
    }

    fun setTapOpensApp(value: Boolean) {
        prefs.edit().putBoolean(KEY_TAP_OPENS_APP, value).apply()
    }

    fun setHideInLandscape(value: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_IN_LANDSCAPE, value).apply()
    }

    fun setMusicEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_MUSIC_ENABLED, value).apply()
    }

    fun setNotificationsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()
    }

    fun setFlashlightEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_FLASHLIGHT_ENABLED, value).apply()
    }

    fun setBatteryEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_BATTERY_ENABLED, value).apply()
    }

    fun setRingerEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_RINGER_ENABLED, value).apply()
    }

    fun setBluetoothEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_BLUETOOTH_ENABLED, value).apply()
    }

    fun setCallsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_CALLS_ENABLED, value).apply()
    }

    fun setTimerEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_TIMER_ENABLED, value).apply()
    }

    fun setNavigationEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_NAVIGATION_ENABLED, value).apply()
    }

    fun setNotificationPackageBlocked(packageName: String, blocked: Boolean) {
        if (packageName.isBlank()) return
        // getStringSet zwraca wspoldzielona referencje - kopiujemy do nowego zbioru,
        // zanim system zdazy zmutowac swoja kopie.
        val current = readBlockedPackages()
        val next = if (blocked) current + packageName else current - packageName
        // .toSet() przy zapisie: do prefs trafia niezalezna kopia, nie nasz zbior roboczy.
        prefs.edit().putStringSet(KEY_BLOCKED_PACKAGES, next.toSet()).apply()
    }

    private fun readSettings(): IslandSettings = IslandSettings(
        offsetX = prefs.getFloat(KEY_OFFSET_X, 0f),
        offsetY = prefs.getFloat(KEY_OFFSET_Y, 0f),
        widthScale = prefs.getFloat(KEY_WIDTH_SCALE, 1f),
        hideWhenIdle = prefs.getBoolean(KEY_HIDE_WHEN_IDLE, false),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS_ENABLED, true),
        tapOpensApp = prefs.getBoolean(KEY_TAP_OPENS_APP, false),
        hideInLandscape = prefs.getBoolean(KEY_HIDE_IN_LANDSCAPE, true),
        musicEnabled = prefs.getBoolean(KEY_MUSIC_ENABLED, true),
        notificationsEnabled = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true),
        flashlightEnabled = prefs.getBoolean(KEY_FLASHLIGHT_ENABLED, true),
        batteryEnabled = prefs.getBoolean(KEY_BATTERY_ENABLED, true),
        ringerEnabled = prefs.getBoolean(KEY_RINGER_ENABLED, true),
        bluetoothEnabled = prefs.getBoolean(KEY_BLUETOOTH_ENABLED, true),
        callsEnabled = prefs.getBoolean(KEY_CALLS_ENABLED, true),
        timerEnabled = prefs.getBoolean(KEY_TIMER_ENABLED, true),
        navigationEnabled = prefs.getBoolean(KEY_NAVIGATION_ENABLED, true),
        blockedNotificationPackages = readBlockedPackages(),
    )

    // Defensywna kopia: SharedPreferences.getStringSet zwraca zbior, ktory system moze
    // zmodyfikowac pod nami (znany bug Androida), wiec zawsze pracujemy na kopii.
    private fun readBlockedPackages(): Set<String> =
        prefs.getStringSet(KEY_BLOCKED_PACKAGES, emptySet())?.toSet() ?: emptySet()

    private companion object {
        const val PREFS_NAME = "island_settings"
        const val KEY_OFFSET_X = "offset_x"
        const val KEY_OFFSET_Y = "offset_y"
        const val KEY_WIDTH_SCALE = "width_scale"
        const val KEY_HIDE_WHEN_IDLE = "hide_when_idle"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_TAP_OPENS_APP = "tap_opens_app"
        const val KEY_HIDE_IN_LANDSCAPE = "hide_in_landscape"
        const val KEY_MUSIC_ENABLED = "music_enabled"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_FLASHLIGHT_ENABLED = "flashlight_enabled"
        const val KEY_BATTERY_ENABLED = "battery_enabled"
        const val KEY_RINGER_ENABLED = "ringer_enabled"
        const val KEY_BLUETOOTH_ENABLED = "bluetooth_enabled"
        const val KEY_CALLS_ENABLED = "calls_enabled"
        const val KEY_TIMER_ENABLED = "timer_enabled"
        const val KEY_NAVIGATION_ENABLED = "navigation_enabled"
        const val KEY_BLOCKED_PACKAGES = "blocked_notification_packages"
    }
}