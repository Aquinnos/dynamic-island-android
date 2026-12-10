package com.example.dynamicisland.service

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.dynamicisland.App
import com.example.dynamicisland.modules.MediaControllerManager
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager

class IslandNotificationService : NotificationListenerService() {

    private var mediaControllerManager: MediaControllerManager? = null
    private var stateManager: IslandStateManager? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        val container = (application as App).container
        container.mediaControllerManager.register()
        mediaControllerManager = container.mediaControllerManager
        stateManager = container.islandStateManager
    }

    override fun onListenerDisconnected() {
        release()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val manager = stateManager ?: return
        val notification = sbn.notification ?: return
        if (isFiltered(sbn.packageName, notification)) return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        manager.showNotification(
            IslandEvent.Notification(
                appName = appName(sbn.packageName),
                title = title,
                text = text,
                icon = appIcon(sbn.packageName),
                contentIntent = notification.contentIntent,
                key = sbn.key,
            ),
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val manager = stateManager ?: return
        if (manager.state.value.notification?.key == sbn.key) manager.dismissNotification()
    }

    private fun release() {
        mediaControllerManager?.unregister()
        mediaControllerManager = null
        stateManager?.dismissNotification()
        stateManager = null
    }

    private fun isFiltered(packageName: String, notification: Notification): Boolean =
        packageName == this.packageName ||
            notification.flags and Notification.FLAG_ONGOING_EVENT != 0 ||
            notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
            notification.category == Notification.CATEGORY_TRANSPORT

    private fun appName(packageName: String): String = try {
        @Suppress("DEPRECATION") // getApplicationInfo(String, Int) - na minSdk 29 brak overloadu z flags
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        packageName
    }

    private fun appIcon(packageName: String): ImageBitmap? = try {
        packageManager.getApplicationIcon(packageName).toBitmap().asImageBitmap()
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
