package com.example.dynamicisland.ui.setup

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import com.example.dynamicisland.App

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as App).container
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SetupScreen(
                    settingsRepository = container.settingsRepository,
                    stateManager = container.islandStateManager,
                )
            }
        }
    }
}