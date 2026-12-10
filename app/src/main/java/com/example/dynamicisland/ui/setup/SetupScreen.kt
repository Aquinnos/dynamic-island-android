package com.example.dynamicisland.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dynamicisland.R
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager

@Composable
fun SetupScreen(
    settingsRepository: SettingsRepository,
    stateManager: IslandStateManager,
) {
    val context = LocalContext.current
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val islandState by stateManager.state.collectAsStateWithLifecycle()
    val testTitle = stringResource(R.string.test_notification_title)
    val testText = stringResource(R.string.test_notification_text)

    var accessibilityEnabled by remember { mutableStateOf(false) }
    var notificationsEnabled by remember { mutableStateOf(false) }
    var batteryIgnored by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        accessibilityEnabled = isAccessibilityEnabled(context)
        notificationsEnabled = isNotificationListenerEnabled(context)
        batteryIgnored = isIgnoringBatteryOptimizations(context)
        onPauseOrDispose {}
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(R.string.permissions_section),
                style = MaterialTheme.typography.titleMedium,
            )
            PermissionRow(
                title = stringResource(R.string.permission_accessibility),
                hint = stringResource(R.string.permission_accessibility_hint),
                active = accessibilityEnabled,
                onOpenSettings = { context.startActivity(accessibilitySettingsIntent()) },
            )
            PermissionRow(
                title = stringResource(R.string.permission_notifications),
                hint = stringResource(R.string.permission_notifications_hint),
                active = notificationsEnabled,
                onOpenSettings = { context.startActivity(notificationListenerSettingsIntent()) },
            )
            PermissionRow(
                title = stringResource(R.string.permission_battery),
                hint = stringResource(R.string.permission_battery_hint),
                active = batteryIgnored,
                onOpenSettings = { context.startActivity(batteryOptimizationIntent(context)) },
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.calibration_section),
                style = MaterialTheme.typography.titleMedium,
            )
            CalibrationSlider(
                label = stringResource(R.string.offset_x),
                value = settings.offsetX,
                valueRange = -150f..150f,
                valueText = stringResource(R.string.value_dp, settings.offsetX),
                onValueChange = settingsRepository::setOffsetX,
            )
            CalibrationSlider(
                label = stringResource(R.string.offset_y),
                value = settings.offsetY,
                valueRange = -100f..100f,
                valueText = stringResource(R.string.value_dp, settings.offsetY),
                onValueChange = settingsRepository::setOffsetY,
            )
            CalibrationSlider(
                label = stringResource(R.string.width_scale),
                value = settings.widthScale,
                valueRange = 0.5f..2f,
                valueText = stringResource(R.string.value_percent, settings.widthScale * 100f),
                onValueChange = settingsRepository::setWidthScale,
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.test_section),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(
                onClick = {
                    stateManager.showNotification(
                        IslandEvent.Notification("Messenger", testTitle, testText),
                    )
                },
            ) {
                Text(text = stringResource(R.string.simulate_notification))
            }
            TextButton(
                onClick = {
                    stateManager.setMusic(
                        if (islandState.music != null) {
                            null
                        } else {
                            IslandEvent.Music("Bad Angel", "Anyma & LISA", true)
                        },
                    )
                },
            ) {
                Text(
                    text = stringResource(
                        if (islandState.music != null) {
                            R.string.simulate_music_stop
                        } else {
                            R.string.simulate_music_start
                        },
                    ),
                )
            }
            TextButton(
                onClick = { stateManager.setFlashlight(!islandState.flashlight) },
            ) {
                Text(
                    text = stringResource(
                        if (islandState.flashlight) {
                            R.string.simulate_flashlight_stop
                        } else {
                            R.string.simulate_flashlight_start
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    hint: String,
    active: Boolean,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(
                    if (active) R.string.status_active else R.string.status_inactive,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
            TextButton(onClick = onOpenSettings) {
                Text(text = stringResource(R.string.open_settings))
            }
        }
    }
}

@Composable
private fun CalibrationSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}