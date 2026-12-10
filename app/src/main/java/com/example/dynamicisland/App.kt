package com.example.dynamicisland

import android.app.Application
import android.content.Context
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.modules.FlashlightController
import com.example.dynamicisland.modules.MediaControllerManager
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
    val flashlightController = FlashlightController(context, islandStateManager)
    val mediaControllerManager = MediaControllerManager(context, islandStateManager)
}