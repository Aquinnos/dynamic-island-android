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

    private fun readSettings(): IslandSettings = IslandSettings(
        offsetX = prefs.getFloat(KEY_OFFSET_X, 0f),
        offsetY = prefs.getFloat(KEY_OFFSET_Y, 0f),
        widthScale = prefs.getFloat(KEY_WIDTH_SCALE, 1f),
    )

    private companion object {
        const val PREFS_NAME = "island_settings"
        const val KEY_OFFSET_X = "offset_x"
        const val KEY_OFFSET_Y = "offset_y"
        const val KEY_WIDTH_SCALE = "width_scale"
    }
}