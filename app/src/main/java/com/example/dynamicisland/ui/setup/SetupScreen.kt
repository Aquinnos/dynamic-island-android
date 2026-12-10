package com.example.dynamicisland.ui.setup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dynamicisland.R
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.modules.BluetoothController
import com.example.dynamicisland.service.PLAY_STORE_PACKAGE
import com.example.dynamicisland.service.SYSTEM_UI_PACKAGE
import com.example.dynamicisland.state.CallState
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.IslandUiState
import com.example.dynamicisland.state.NotificationAction
import com.example.dynamicisland.state.RingerState
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Klucze symulowanych rozmow: pozwalaja przyciskom dzialac jako przelacznik
// bez mylenia ich z prawdziwym powiadomieniem o rozmowie.
private const val SIMULATED_INCOMING_CALL_KEY = "simulated-incoming-call"
private const val SIMULATED_ONGOING_CALL_KEY = "simulated-ongoing-call"
private const val SIMULATED_TIMER_KEY = "simulated-timer"
private const val SIMULATED_NAVIGATION_KEY = "simulated-navigation"
private const val SIMULATED_NOTIFICATION_KEY = "simulated-notification"

@Composable
fun SetupScreen(
    settingsRepository: SettingsRepository,
    stateManager: IslandStateManager,
    bluetoothController: BluetoothController,
) {
    val context = LocalContext.current
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val islandState by stateManager.state.collectAsStateWithLifecycle()
    val testTitle = stringResource(R.string.test_notification_title)
    val testText = stringResource(R.string.test_notification_text)
    val timerLabel = stringResource(R.string.island_timer_label)
    // Etykiety symulowanych akcji musza byc gotowe poza onClick (stringResource jest composable)
    val markReadLabel = stringResource(R.string.island_notification_action_mark_read)
    val archiveLabel = stringResource(R.string.island_notification_action_archive)
    // Symulator cyklicznie przechodzi Silent -> Vibrate -> Ring
    var ringerIndex by remember { mutableStateOf(0) }
    var showAppFilter by remember { mutableStateOf(false) }

    var accessibilityEnabled by remember { mutableStateOf(false) }
    var notificationsEnabled by remember { mutableStateOf(false) }
    var batteryIgnored by remember { mutableStateOf(false) }
    var bluetoothGranted by remember { mutableStateOf(isBluetoothConnectGranted(context)) }
    // Po odmowie system nie pokaze juz dialogu, wiec kolejne tapniecie otwiera ustawienia aplikacji
    var bluetoothDenied by remember { mutableStateOf(false) }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        bluetoothGranted = granted
        if (granted) {
            // Rejestracja od razu: baner dziala bez restartu uslugi ulatwien dostepu
            bluetoothController.register()
        } else {
            bluetoothDenied = true
            context.startActivity(appDetailsSettingsIntent(context))
        }
    }
    LifecycleResumeEffect(Unit) {
        accessibilityEnabled = isAccessibilityEnabled(context)
        notificationsEnabled = isNotificationListenerEnabled(context)
        batteryIgnored = isIgnoringBatteryOptimizations(context)
        bluetoothGranted = isBluetoothConnectGranted(context)
        onPauseOrDispose {}
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SettingsSection(title = stringResource(R.string.permissions_section)) {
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
                // Opcjonalne: bez zgody dziala wszystko poza banerem sluchawek
                PermissionRow(
                    title = stringResource(R.string.permission_bluetooth),
                    hint = stringResource(R.string.permission_bluetooth_hint),
                    active = bluetoothGranted,
                    onOpenSettings = {
                        when {
                            // Ponizej API 31 nie ma uprawnienia runtime, wiec nic do zrobienia
                            Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> Unit
                            bluetoothDenied -> context.startActivity(appDetailsSettingsIntent(context))
                            else -> bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                    },
                )
                PermissionRow(
                    title = stringResource(R.string.permission_battery),
                    hint = stringResource(R.string.permission_battery_hint),
                    active = batteryIgnored,
                    onOpenSettings = { context.startActivity(batteryOptimizationIntent(context)) },
                )
            }

            SettingsSection(title = stringResource(R.string.section_modules)) {
                ModuleSwitchRow(
                    title = stringResource(R.string.module_music),
                    hint = stringResource(R.string.module_music_hint),
                    checked = settings.musicEnabled,
                    onCheckedChange = settingsRepository::setMusicEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_notifications),
                    hint = stringResource(R.string.module_notifications_hint),
                    checked = settings.notificationsEnabled,
                    onCheckedChange = settingsRepository::setNotificationsEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_flashlight),
                    hint = stringResource(R.string.module_flashlight_hint),
                    checked = settings.flashlightEnabled,
                    onCheckedChange = settingsRepository::setFlashlightEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_battery),
                    hint = stringResource(R.string.module_battery_hint),
                    checked = settings.batteryEnabled,
                    onCheckedChange = settingsRepository::setBatteryEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_ringer),
                    hint = stringResource(R.string.module_ringer_hint),
                    checked = settings.ringerEnabled,
                    onCheckedChange = settingsRepository::setRingerEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_bluetooth),
                    hint = stringResource(R.string.module_bluetooth_hint),
                    checked = settings.bluetoothEnabled,
                    onCheckedChange = settingsRepository::setBluetoothEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_calls),
                    hint = stringResource(R.string.module_calls_hint),
                    checked = settings.callsEnabled,
                    onCheckedChange = settingsRepository::setCallsEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_timer),
                    hint = stringResource(R.string.module_timer_hint),
                    checked = settings.timerEnabled,
                    onCheckedChange = settingsRepository::setTimerEnabled,
                )
                ModuleSwitchRow(
                    title = stringResource(R.string.module_navigation),
                    hint = stringResource(R.string.module_navigation_hint),
                    checked = settings.navigationEnabled,
                    onCheckedChange = settingsRepository::setNavigationEnabled,
                )
            }

            SettingsSection(title = stringResource(R.string.section_app_filter)) {
                AppFilterRow(
                    mutedCount = settings.blockedNotificationPackages.size,
                    onOpen = { showAppFilter = true },
                )
            }

            SettingsSection(title = stringResource(R.string.behavior_section)) {
                SettingSwitchRow(
                    title = stringResource(R.string.setting_hide_when_idle),
                    hint = stringResource(R.string.setting_hide_when_idle_hint),
                    checked = settings.hideWhenIdle,
                    onCheckedChange = settingsRepository::setHideWhenIdle,
                )
                SettingSwitchRow(
                    title = stringResource(R.string.setting_haptics),
                    hint = stringResource(R.string.setting_haptics_hint),
                    checked = settings.hapticsEnabled,
                    onCheckedChange = settingsRepository::setHapticsEnabled,
                )
                SettingSwitchRow(
                    title = stringResource(R.string.setting_tap_opens_app),
                    hint = stringResource(R.string.setting_tap_opens_app_hint),
                    checked = settings.tapOpensApp,
                    onCheckedChange = settingsRepository::setTapOpensApp,
                )
                SettingSwitchRow(
                    title = stringResource(R.string.setting_hide_in_landscape),
                    hint = stringResource(R.string.setting_hide_in_landscape_hint),
                    checked = settings.hideInLandscape,
                    onCheckedChange = settingsRepository::setHideInLandscape,
                )
            }

            SettingsSection(
                title = stringResource(R.string.calibration_section),
                action = {
                    TextButton(onClick = settingsRepository::resetCalibration) {
                        Text(text = stringResource(R.string.calibration_reset))
                    }
                },
            ) {
                CalibrationSlider(
                    label = stringResource(R.string.offset_x),
                    value = settings.offsetX,
                    valueRange = -150f..150f,
                    valueText = stringResource(R.string.value_dp, displayDp(settings.offsetX)),
                    onValueChange = settingsRepository::setOffsetX,
                )
                CalibrationSlider(
                    label = stringResource(R.string.offset_y),
                    value = settings.offsetY,
                    valueRange = -100f..100f,
                    valueText = stringResource(R.string.value_dp, displayDp(settings.offsetY)),
                    onValueChange = settingsRepository::setOffsetY,
                )
                CalibrationSlider(
                    label = stringResource(R.string.width_scale),
                    value = settings.widthScale,
                    valueRange = 0.5f..2f,
                    valueText = stringResource(R.string.value_percent, settings.widthScale * 100f),
                    onValueChange = settingsRepository::setWidthScale,
                )
            }

            SimulatorSection(
                islandState = islandState,
                ringerIndex = ringerIndex,
                onRingerIndexChange = { ringerIndex = it },
                stateManager = stateManager,
                testTitle = testTitle,
                testText = testText,
                timerLabel = timerLabel,
                markReadLabel = markReadLabel,
                archiveLabel = archiveLabel,
            )
        }
    }

    if (showAppFilter) {
        AppFilterDialog(
            blockedPackages = settings.blockedNotificationPackages,
            onPackageBlockedChange = settingsRepository::setNotificationPackageBlocked,
            onDismiss = { showAppFilter = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimulatorSection(
    islandState: IslandUiState,
    ringerIndex: Int,
    onRingerIndexChange: (Int) -> Unit,
    stateManager: IslandStateManager,
    testTitle: String,
    testText: String,
    timerLabel: String,
    markReadLabel: String,
    archiveLabel: String,
) {
    SettingsSection(title = stringResource(R.string.section_simulators)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val simulatedIncoming = islandState.call?.takeIf {
                it.isSimulated && it.callState == CallState.INCOMING
            }
            val simulatedOngoing = islandState.call?.takeIf {
                it.isSimulated && it.callState == CallState.ONGOING
            }
            val simulatedTimer = islandState.timer?.takeIf { it.isSimulated }
            val simulatedNavigation = islandState.navigation?.takeIf { it.isSimulated }

            SimulatorButton(
                text = stringResource(R.string.simulate_notification),
                onClick = {
                    stateManager.showNotification(
                        IslandEvent.Notification(
                            appName = "Messenger",
                            title = testTitle,
                            text = testText,
                            key = SIMULATED_NOTIFICATION_KEY,
                            isSimulated = true,
                            // Dwie przykladowe akcje: karta pokazuje rzad kapsulek i X,
                            // a kazda akcja zamyka powiadomienie bez wysylania intencji.
                            actions = listOf(
                                NotificationAction(title = markReadLabel, isSimulated = true),
                                NotificationAction(title = archiveLabel, isSimulated = true),
                            ),
                        ),
                    )
                },
            )
            SimulatorButton(
                text = stringResource(
                    if (islandState.music != null) {
                        R.string.simulate_music_stop
                    } else {
                        R.string.simulate_music_start
                    },
                ),
                onClick = {
                    stateManager.setMusic(
                        if (islandState.music != null) {
                            null
                        } else {
                            IslandEvent.Music(
                                title = "Bad Angel",
                                artist = "Anyma & LISA",
                                isPlaying = true,
                                // Realistyczne dane, zeby pasek postepu dalo sie testowac w symulatorze
                                durationMs = 214_000L,
                                positionMs = 42_000L,
                                positionUpdatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        },
                    )
                },
            )
            SimulatorButton(
                text = stringResource(
                    if (islandState.flashlight) {
                        R.string.simulate_flashlight_stop
                    } else {
                        R.string.simulate_flashlight_start
                    },
                ),
                onClick = { stateManager.setFlashlight(!islandState.flashlight) },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_battery_charging),
                onClick = {
                    stateManager.showBattery(
                        IslandEvent.Battery(level = 85, isCharging = true, isLow = false),
                    )
                },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_battery_low),
                onClick = {
                    stateManager.showBattery(
                        IslandEvent.Battery(level = 15, isCharging = false, isLow = true),
                    )
                },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_ringer),
                onClick = {
                    val next = RingerState.entries[ringerIndex]
                    onRingerIndexChange((ringerIndex + 1) % RingerState.entries.size)
                    stateManager.showRingerMode(next)
                },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_bluetooth_battery),
                onClick = {
                    stateManager.showBluetooth(
                        IslandEvent.Bluetooth(deviceName = "AirPods Pro", batteryPercent = 82),
                    )
                },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_bluetooth_no_battery),
                onClick = {
                    stateManager.showBluetooth(IslandEvent.Bluetooth(deviceName = "AirPods Pro"))
                },
            )
            // Symulowana rozmowa nie ma PendingIntent, wiec przyciski Odbierz/Odrzuc
            // dzialaja lokalnie: Odbierz -> trwajaca, Odrzuc/Rozlacz -> powrot do poprzedniego modulu.
            SimulatorButton(
                text = stringResource(
                    if (simulatedIncoming != null) {
                        R.string.simulate_call_incoming_stop
                    } else {
                        R.string.simulate_call_incoming
                    },
                ),
                onClick = {
                    if (simulatedIncoming != null) {
                        stateManager.clearCall(simulatedIncoming.key)
                    } else {
                        stateManager.setCall(
                            IslandEvent.Call(
                                callerName = "Jan Kowalski",
                                subtitle = "Telefon",
                                callState = CallState.INCOMING,
                                key = SIMULATED_INCOMING_CALL_KEY,
                                isSimulated = true,
                            ),
                        )
                    }
                },
            )
            SimulatorButton(
                text = stringResource(
                    if (simulatedOngoing != null) {
                        R.string.simulate_call_ongoing_stop
                    } else {
                        R.string.simulate_call_ongoing
                    },
                ),
                onClick = {
                    if (simulatedOngoing != null) {
                        stateManager.clearCall(simulatedOngoing.key)
                    } else {
                        stateManager.setCall(
                            IslandEvent.Call(
                                callerName = "Anna Nowak",
                                subtitle = "Telefon",
                                callState = CallState.ONGOING,
                                startedAtMs = System.currentTimeMillis(),
                                key = SIMULATED_ONGOING_CALL_KEY,
                                isSimulated = true,
                            ),
                        )
                    }
                },
            )
            // Symulowany timer odlicza 5 minut lokalnie: Pauza/Wznow zamraza czas,
            // a Stop chowa modul - bez zadnych PendingIntent.
            SimulatorButton(
                text = stringResource(
                    if (simulatedTimer != null) {
                        R.string.simulate_timer_stop
                    } else {
                        R.string.simulate_timer
                    },
                ),
                onClick = {
                    if (simulatedTimer != null) {
                        stateManager.clearTimer(simulatedTimer.key)
                    } else {
                        stateManager.setTimer(
                            IslandEvent.Timer(
                                label = timerLabel,
                                targetOrBaseTimeMs = System.currentTimeMillis() + 300_000L,
                                isCountDown = true,
                                key = SIMULATED_TIMER_KEY,
                                isSimulated = true,
                            ),
                        )
                    }
                },
            )
            // Symulowana nawigacja w stylu Map: dystans, instrukcja i ETA bez ikony manewru.
            SimulatorButton(
                text = stringResource(
                    if (simulatedNavigation != null) {
                        R.string.simulate_navigation_stop
                    } else {
                        R.string.simulate_navigation
                    },
                ),
                onClick = {
                    if (simulatedNavigation != null) {
                        stateManager.clearNavigation(simulatedNavigation.key)
                    } else {
                        stateManager.setNavigation(
                            IslandEvent.Navigation(
                                instruction = "Turn right onto Marszałkowska",
                                distance = "250 m",
                                eta = "12 min",
                                key = SIMULATED_NAVIGATION_KEY,
                                isSimulated = true,
                            ),
                        )
                    }
                },
            )
            // Jedno tapniecie ustawia oba moduly stale: wyspa pokaze pigulke
            // z odczepionym babelkiem (Split Pill) bez czekania na prawdziwe zdarzenia.
            SimulatorButton(
                text = stringResource(R.string.simulate_split_pill),
                onClick = {
                    stateManager.showBattery(
                        IslandEvent.Battery(level = 85, isCharging = true, isLow = false),
                    )
                    stateManager.setMusic(
                        IslandEvent.Music(
                            title = "Bad Angel",
                            artist = "Anyma & LISA",
                            isPlaying = true,
                            durationMs = 214_000L,
                            positionMs = 42_000L,
                            positionUpdatedAtMs = SystemClock.elapsedRealtime(),
                        ),
                    )
                    stateManager.setTimer(
                        IslandEvent.Timer(
                            label = timerLabel,
                            targetOrBaseTimeMs = System.currentTimeMillis() + 300_000L,
                            isCountDown = true,
                            key = SIMULATED_TIMER_KEY,
                            isSimulated = true,
                        ),
                    )
                },
            )
            SimulatorButton(
                text = stringResource(R.string.simulate_clear_all),
                onClick = {
                    stateManager.dismissNotification()
                    stateManager.dismissBattery()
                    stateManager.dismissRingerMode()
                    stateManager.dismissBluetooth()
                    stateManager.clearCall(null)
                    stateManager.clearTimer(null)
                    stateManager.clearNavigation(null)
                    stateManager.setMusic(null)
                    stateManager.setFlashlight(false)
                },
            )
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                action?.invoke()
            }
            content()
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
private fun ModuleSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        SettingSwitchRow(
            title = title,
            hint = hint,
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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

// Wartosci ponizej pol dp zaokraglaja sie do zera; bez tego suwak pokazywal "-0 dp".
private fun displayDp(value: Float): Float = if (abs(value) < 0.5f) 0f else value

@Composable
private fun AppFilterRow(mutedCount: Int, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_filter_muted_count, mutedCount),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.app_filter_open),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SimulatorButton(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

// Wyszukiwarka wyciszonych aplikacji: lista launcher-ow laduje sie w tle,
// a lokalny filtr dziala natychmiast (bez zapytan do PackageManagera na kazdy znak).
@Composable
private fun AppFilterDialog(
    blockedPackages: Set<String>,
    onPackageBlockedChange: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<InstalledAppItem>?>(initialValue = null) {
        value = loadInstalledApps(context)
    }
    val filtered = remember(apps, query, blockedPackages) {
        filterAndSortApps(apps.orEmpty(), query, blockedPackages)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.close))
            }
        },
        title = { Text(text = stringResource(R.string.app_filter_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.app_filter_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    placeholder = { Text(text = stringResource(R.string.app_filter_search_hint)) },
                )
                when {
                    apps == null -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(12.dp))
                        Text(
                            text = stringResource(R.string.app_filter_loading),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    filtered.isEmpty() -> Text(
                        text = stringResource(R.string.app_filter_no_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            AppFilterRowItem(
                                app = app,
                                muted = app.packageName in blockedPackages,
                                onMutedChange = { allowed ->
                                    onPackageBlockedChange(app.packageName, !allowed)
                                },
                            )
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun AppFilterRowItem(
    app: InstalledAppItem,
    muted: Boolean,
    // allowed == true oznacza, ze powiadomienia aplikacji pokazuja sie na wyspie
    onMutedChange: (allowed: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val switchLabel = stringResource(R.string.app_filter_switch_description, app.label)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(packageName = app.packageName, label = app.label)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (muted) {
                    "${app.packageName} · ${stringResource(R.string.app_filter_muted_badge)}"
                } else {
                    app.packageName
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (muted) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = !muted,
            onCheckedChange = onMutedChange,
            modifier = Modifier.semantics { contentDescription = switchLabel },
        )
    }
}

@Composable
private fun AppIcon(packageName: String, label: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = loadAppIcon(context, packageName)
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = icon
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                // Etykieta jest obok ikony, wiec TalkBack nie czyta jej dwa razy.
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label.take(1).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

// Launcher apps: dzieki <queries> w manifeście widoczne na API 30+ bez QUERY_ALL_PACKAGES.
private suspend fun loadInstalledApps(context: Context): List<InstalledAppItem> =
    withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, 0)
            }
        } catch (e: RuntimeException) {
            // Uszkodzony wpis w PackageManagerze nie moze wysypac ustawien
            emptyList()
        }
        val excluded = setOf(context.packageName, SYSTEM_UI_PACKAGE, PLAY_STORE_PACKAGE)
        resolved.asSequence()
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
            .filterNot { it in excluded }
            .map { packageName ->
                InstalledAppItem(packageName = packageName, label = appLabel(packageManager, packageName))
            }
            .sortedWith(compareBy<InstalledAppItem> { it.label.lowercase() }.thenBy { it.packageName })
            .toList()
    }

private fun appLabel(packageManager: PackageManager, packageName: String): String = try {
    @Suppress("DEPRECATION") // getApplicationInfo(String, Int) dziala na calej rozpietosci minSdk
    val info = packageManager.getApplicationInfo(packageName, 0)
    packageManager.getApplicationLabel(info).toString()
} catch (e: PackageManager.NameNotFoundException) {
    packageName
}

private suspend fun loadAppIcon(context: Context, packageName: String): ImageBitmap? =
    withContext(Dispatchers.IO) {
        try {
            val drawable: Drawable = context.packageManager.getApplicationIcon(packageName)
            drawable.toBitmap(width = 96, height = 96).asImageBitmap()
        } catch (e: RuntimeException) {
            // Zdalny albo uszkodzony drawable - wiersz pokaze inicjal zamiast ikony
            null
        }
    }