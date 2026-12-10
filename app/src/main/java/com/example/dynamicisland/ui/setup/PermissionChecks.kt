package com.example.dynamicisland.ui.setup

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.dynamicisland.service.IslandAccessibilityService
import com.example.dynamicisland.service.IslandNotificationService

// Settings.Secure.ENABLED_NOTIFICATION_LISTENERS jest ukrytym API, klucz jest publicznie stabilny
private const val ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners"

fun isAccessibilityEnabled(context: Context): Boolean {
    val component = ComponentName(context, IslandAccessibilityService::class.java)
    return containsComponent(
        context,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        component,
    )
}

fun isNotificationListenerEnabled(context: Context): Boolean {
    val component = ComponentName(context, IslandNotificationService::class.java)
    return containsComponent(
        context,
        ENABLED_NOTIFICATION_LISTENERS,
        component,
    )
}

fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java)
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

// BLUETOOTH_CONNECT istnieje od API 31; na starszych systemach dostep jest bezwarunkowy
fun isBluetoothConnectGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

fun accessibilitySettingsIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

fun notificationListenerSettingsIntent(): Intent =
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

fun batteryOptimizationIntent(context: Context): Intent = Intent(
    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
    Uri.parse("package:${context.packageName}"),
)

// Fallback dla Bluetooth, gdy system nie pokazuje juz dialogu uprawnien
fun appDetailsSettingsIntent(context: Context): Intent = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.parse("package:${context.packageName}"),
)

private fun containsComponent(
    context: Context,
    secureSettingKey: String,
    component: ComponentName,
): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, secureSettingKey)
        ?: return false
    val fullName = component.flattenToString()
    return enabled.split(':').any { entry ->
        ComponentName.unflattenFromString(entry) == component || entry == fullName
    }
}