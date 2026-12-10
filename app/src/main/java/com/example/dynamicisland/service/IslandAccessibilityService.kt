package com.example.dynamicisland.service

import android.accessibilityservice.AccessibilityService
import android.app.PendingIntent
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.dynamicisland.App
import com.example.dynamicisland.data.IslandSettings
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.modules.FlashlightController
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandMode
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.ui.island.IslandRoot
import com.example.dynamicisland.ui.island.IslandSizes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class CutoutBounds(
    val widthPx: Int,
    val heightPx: Int,
    val centerX: Int,
    val top: Int,
)

class IslandAccessibilityService : AccessibilityService() {

    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayView: View? = null
    private var scope: CoroutineScope? = null
    private var flashlightController: FlashlightController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = (application as App).container
        val settingsRepository = container.settingsRepository
        val stateManager = container.islandStateManager
        val flashlight = container.flashlightController
        flashlight.register()
        val cutout = MutableStateFlow<CutoutBounds?>(null)
        val contentSize = MutableStateFlow<Pair<Int, Int>?>(null)
        val owner = OverlayLifecycleOwner()
        val composeView = ComposeView(this).apply {
            setContent {
                IslandRoot(
                    settingsRepository,
                    cutout,
                    stateManager,
                    onFlashlightOff = {
                        flashlight.turnOff()
                        stateManager.setFlashlight(false)
                    },
                    onNotificationOpen = { notification ->
                        notification.contentIntent?.let { intent ->
                            try {
                                intent.send()
                            } catch (e: PendingIntent.CanceledException) {
                                // Powiadomienie wycofane - nie ma dokad otwierac
                            }
                        }
                        stateManager.collapse()
                    },
                ) { w, h ->
                    contentSize.value = w to h
                }
            }
        }
        // Ownerzy musza byc na korzeniu okna - window recomposer szuka ich od roota w gore
        val view = IslandOverlayContainer(this, onOutsideTouch = stateManager::collapse).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                ),
            )
        }
        owner.onCreate()

        val windowManager = getSystemService(WindowManager::class.java)
        cutout.value = readCutoutBounds(windowManager)
        windowManager.addView(
            view,
            buildLayoutParams(
                settingsRepository.settings.value,
                cutout.value,
                stateManager.state.value.mode,
                null,
                stateManager.state.value.primary is IslandEvent.Notification,
            ),
        )
        owner.onStart()
        owner.onResume()

        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        startWindowUpdates(windowManager, view, settingsRepository, cutout, contentSize, stateManager, serviceScope)

        lifecycleOwner = owner
        overlayView = view
        scope = serviceScope
        flashlightController = flashlight
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        flashlightController?.unregister()
        flashlightController = null
        scope?.cancel()
        scope = null
        overlayView?.let { getSystemService(WindowManager::class.java).removeView(it) }
        overlayView = null
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        super.onDestroy()
    }

    private fun startWindowUpdates(
        windowManager: WindowManager,
        view: View,
        settingsRepository: SettingsRepository,
        cutout: StateFlow<CutoutBounds?>,
        contentSize: StateFlow<Pair<Int, Int>?>,
        stateManager: IslandStateManager,
        scope: CoroutineScope,
    ) {
        // Dispatchers.Main (nie immediate): emisje z onSizeChanged podczas layoutu
        // przeksztalcaja sie w updateViewLayout dopiero po biezacym przejsciu widoku
        scope.launch(Dispatchers.Main) {
            combine(
                settingsRepository.settings,
                cutout,
                stateManager.state.map { it.mode to (it.primary is IslandEvent.Notification) }.distinctUntilChanged(),
                contentSize,
            ) { settings, bounds, (mode, notification), content ->
                buildLayoutParams(settings, bounds, mode, content, notification)
            }.collect { params ->
                windowManager.updateViewLayout(view, params)
            }
        }
    }

    private fun readCutoutBounds(windowManager: WindowManager): CutoutBounds? {
        val displayCutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.windowInsets.displayCutout
        } else {
            // Na API 29 defaultDisplay.cutout to jedyne zrodlo wyciecia w ukladzie wyswietlacza
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.cutout
        }
        val rect = displayCutout?.boundingRects?.firstOrNull { !it.isEmpty } ?: return null
        return CutoutBounds(rect.width(), rect.height(), rect.centerX(), rect.top)
    }

    private fun buildLayoutParams(
        settings: IslandSettings,
        cutout: CutoutBounds?,
        mode: IslandMode,
        content: Pair<Int, Int>?,
        notification: Boolean,
    ): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val baseCenterX = cutout?.centerX ?: screenWidth / 2
        val (targetW, targetH) = IslandSizes.windowPx(
            mode,
            IslandSizes.diameterPx(cutout, density),
            settings.widthScale,
            density,
            notification,
        )
        // Okno sledzi pigulke co klatke: nigdy mniejsze niz tresc (brak przycinania),
        // a male deltas przy zwijaniu nie wywoluja animacji ramki okna (brak "zjazdu" z lewej)
        val width = maxOf(targetW, (content?.first ?: 0) + WINDOW_CONTENT_PAD_PX)
        val height = maxOf(targetH, (content?.second ?: 0) + WINDOW_CONTENT_PAD_PX)
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flags = if (mode == IslandMode.EXPANDED) {
            baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            baseFlags
        }
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = baseCenterX - screenWidth / 2 + (settings.offsetX * density).toInt()
            y = (cutout?.top ?: 0) + (settings.offsetY * density).toInt()
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
}

private const val WINDOW_CONTENT_PAD_PX = 2

// ComposeView jest final, a ACTION_OUTSIDE nie dociera do Compose - lapimy go w kontenerze
private class IslandOverlayContainer(
    context: Context,
    private val onOutsideTouch: () -> Unit,
) : FrameLayout(context) {

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch()
            return true
        }
        return super.dispatchTouchEvent(ev)
    }
}
