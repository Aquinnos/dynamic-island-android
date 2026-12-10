package com.example.dynamicisland.service

import android.accessibilityservice.AccessibilityService
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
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
import com.example.dynamicisland.modules.BatteryController
import com.example.dynamicisland.modules.BluetoothController
import com.example.dynamicisland.modules.FlashlightController
import com.example.dynamicisland.modules.MediaControllerManager
import com.example.dynamicisland.modules.RingerModeController
import com.example.dynamicisland.state.CallState
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandMode
import com.example.dynamicisland.state.IslandModule
import com.example.dynamicisland.state.ModuleToggleState
import com.example.dynamicisland.state.clearModules
import com.example.dynamicisland.state.modulesDisabled
import com.example.dynamicisland.state.modulesEnabled
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.IslandUiState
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
import kotlin.math.abs

data class CutoutBounds(
    val widthPx: Int,
    val heightPx: Int,
    val centerX: Int,
    val top: Int,
)

// Przelacznik wyjscia audio: najpierw systemowy panel (volume/media output), potem Bluetooth.
// Osobna funkcja, zeby kolejnosc awaryjna byla jawna i latwa do zmiany.
internal fun audioOutputIntentCandidates(): List<Intent> = listOf(
    Intent(Settings.Panel.ACTION_VOLUME),
    Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
)

// Wyspa jest widoczna tylko przy wlaczonym ekranie i (opcjonalnie) nie w orientacji poziomej
internal fun shouldShowOverlay(
    displayOn: Boolean,
    hideInLandscape: Boolean,
    isLandscape: Boolean,
): Boolean = displayOn && !(hideInLandscape && isLandscape)

class IslandAccessibilityService : AccessibilityService() {

    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var visualView: View? = null
    private var touchView: IslandTouchView? = null
    private var overlayAttached = false
    private var displayListenerRegistered = false
    private var scope: CoroutineScope? = null
    private var flashlightController: FlashlightController? = null
    private var mediaControllerManager: MediaControllerManager? = null
    private var batteryController: BatteryController? = null
    private var ringerModeController: RingerModeController? = null
    private var bluetoothController: BluetoothController? = null

    // Okno wizualne jest GONE w bezczynnosci; bounce tap musi je najpierw przywrocic.
    // Raport "idle hidden" sprzed tapniecia nie moze schowac trwajacego bounce'a.
    private val hideIdleHandler = Handler(Looper.getMainLooper())
    private var bounceGuardUntilMs = 0L

    // Tapniecia w pigulke trafiaja przez male okno dotyku, a animacje odpala Compose
    private val bounceTaps = MutableStateFlow(0)

    // Wyspa nie moze lezec na Always-On Display, wiec okno znika, gdy ekran nie jest w stanie STATE_ON
    private val displayOn = MutableStateFlow(true)

    // Wyciecie trzeba odswiezac po obrocie, bo zmienia polozenie i rozmiar
    private val cutout = MutableStateFlow<CutoutBounds?>(null)
    private val isLandscape = MutableStateFlow(false)

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit

        override fun onDisplayRemoved(displayId: Int) = Unit

        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                displayOn.value = isDisplayOn()
                cutout.value = readCutoutBounds(windowManager())
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Okno wizualne wisi w stalej pozycji, wiec po obrocie najpierw aktualizujemy dane wejsciowe
        isLandscape.value = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        cutout.value = readCutoutBounds(windowManager())
        // Szerokosc ekranu zmienia sie przy obrocie/składaniu, a okno wizualne liczy sie
        // z widthPixels - bez tego rozwinieta karta (np. rozmowy) bylaby przycieta do starej szerokosci.
        val container = (application as App).container
        applyWindow(container.settingsRepository, container.islandStateManager)
    }

    private fun isDisplayOn(): Boolean =
        getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY)
            ?.state == Display.STATE_ON

    private fun windowManager(): WindowManager = getSystemService(WindowManager::class.java)

    override fun onServiceConnected() {
        super.onServiceConnected()
        releaseOverlay()
        val container = (application as App).container
        val settingsRepository = container.settingsRepository
        val stateManager = container.islandStateManager
        // Rejestrujemy tylko moduly wlaczone w ustawieniach: wylaczony kontroler nie trzyma
        // receiverow ani listenerow, wiec system nie wybudza procesu (bateria, Bluetooth, media).
        val flashlight = container.flashlightController
        // Media nie moze zalezec od tego, czy NotificationListenerService jest akurat podlaczony:
        // po aktualizacji/restarcie system podlacza go leniwie, a wyspa ma dzialac od razu
        val media = container.mediaControllerManager
        // Bateria: sticky ACTION_BATTERY_CHANGED daje baze bez pokazywania baneru przy starcie
        val battery = container.batteryController
        // Tryb dzwonka: seed z AudioManagera sprawia, ze start serwisu nie pokazuje baneru
        val ringerMode = container.ringerModeController
        // Sluchawki: bez uprawnienia BLUETOOTH_CONNECT rejestracja nic nie robi przy odbiorze,
        // wiec serwis nigdy nie wywala sie przez brak zgody
        val bluetooth = container.bluetoothController
        val controllers = ModuleControllers(
            flashlight = flashlight,
            media = media,
            battery = battery,
            ringerMode = ringerMode,
            bluetooth = bluetooth,
        )
        val toggles = ModuleToggleState.from(settingsRepository.settings.value)
        listOf(
            IslandModule.FLASHLIGHT,
            IslandModule.MUSIC,
            IslandModule.BATTERY,
            IslandModule.RINGER,
            IslandModule.BLUETOOTH,
        ).forEach { module -> controllers.setEnabled(module, toggles.isEnabled(module)) }
        val owner = OverlayLifecycleOwner()
        cutout.value = readCutoutBounds(windowManager())
        isLandscape.value =
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        // Ownerzy musza byc na korzeniu okna - window recomposer szuka ich od roota w gore
        val view = IslandOverlayContainer(this, onOutsideTouch = stateManager::collapse).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
        }
        val composeView = ComposeView(this).apply {
            setContent {
                IslandRoot(
                    settingsRepository,
                    cutout,
                    stateManager,
                    bounceTaps,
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
                        stateManager.dismissNotification()
                        stateManager.collapse()
                    },
                    // X z karty: anuluje powiadomienie systemowe (jesli to nie symulacja),
                    // daje krotki haptyczny tick i chowa karte bez czekania na timeout.
                    onNotificationDismiss = { notification ->
                        if (!notification.isSimulated && notification.key.isNotBlank()) {
                            container.notificationCanceler.cancel(notification.key)
                        }
                        tickHaptic(settingsRepository)
                        stateManager.dismissNotification()
                    },
                    // Akcja z karty: wysyla intencje akcji powiadomienia i zamyka karte.
                    // Symulowane akcje nie maja intencji, wiec tylko czyszcza powiadomienie.
                    onNotificationAction = { notification, action ->
                        if (!notification.isSimulated) {
                            action.intent?.let { sendPendingIntent(it) }
                        }
                        tickHaptic(settingsRepository)
                        stateManager.dismissNotification()
                    },
                    onAudioOutputClick = {
                        openAudioOutput()
                        stateManager.collapse()
                    },
                    // Odbierz: prawdziwa rozmowa wysyla intencje systemowa, symulowana
                    // przechodzi w trwajaca, zeby przeplyw Odbierz -> Trwa -> Zakoncz
                    // dalo sie przetestowac bez dzwonienia do siebie.
                    onCallAnswer = {
                        val call = stateManager.state.value.call
                        if (call != null) {
                            if (call.isSimulated) {
                                stateManager.setCall(
                                    call.copy(
                                        callState = CallState.ONGOING,
                                        startedAtMs = System.currentTimeMillis(),
                                    ),
                                )
                            } else {
                                call.answerIntent?.let { answer ->
                                    sendPendingIntent(answer)
                                    stateManager.collapse()
                                }
                            }
                        }
                    },
                    onCallDecline = {
                        val call = stateManager.state.value.call
                        if (call != null) {
                            if (call.isSimulated) {
                                stateManager.clearCall(call.key)
                            } else {
                                call.declineOrHangupIntent?.let { decline ->
                                    sendPendingIntent(decline)
                                    stateManager.collapse()
                                }
                            }
                        }
                    },
                    onCallOpen = {
                        val content = stateManager.state.value.call?.contentIntent
                        if (content != null) sendPendingIntent(content)
                        stateManager.collapse()
                    },
                    // Timer: prawdziwy timer wysyla intencje Pauza/Wznow, symulowany lokalnie
                    // zamraza pozostaly czas i wznawia od niego po kolejnym tapnieciu.
                    onTimerPauseResume = {
                        val timer = stateManager.state.value.timer
                        if (timer != null) {
                            if (timer.isSimulated) {
                                stateManager.setTimer(toggleSimulatedTimerPause(timer))
                            } else {
                                timer.pauseResumeIntent?.let { intent ->
                                    sendPendingIntent(intent)
                                    stateManager.collapse()
                                }
                            }
                        }
                    },
                    onTimerStop = {
                        val timer = stateManager.state.value.timer
                        if (timer != null) {
                            if (timer.isSimulated) {
                                stateManager.clearTimer(timer.key)
                            } else {
                                timer.stopIntent?.let { intent ->
                                    sendPendingIntent(intent)
                                    stateManager.collapse()
                                }
                            }
                        }
                    },
                    onTimerOpen = {
                        val content = stateManager.state.value.timer?.contentIntent
                        if (content != null) sendPendingIntent(content)
                        stateManager.collapse()
                    },
                    onNavigationOpen = {
                        val content = stateManager.state.value.navigation?.contentIntent
                        if (content != null) sendPendingIntent(content)
                        stateManager.collapse()
                    },
                    onIdleFullyHidden = { hideIdleVisual(settingsRepository, stateManager) },
                )
            }
        }
        view.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        owner.onCreate()
        // Owner musi byc znany zanim okno zostanie podlaczone: attach/detach steruja
        // stanem lifecycle (start/resume vs pause/stop) i tylko z nim Compose zyje.
        lifecycleOwner = owner

        // Okno dotyku jest dokladnie nad pigulka; reszta stale-size okna wizualnego przepuszcza dotyk
        val touch = IslandTouchView(this).apply {
            hapticsEnabled = { settingsRepository.settings.value.hapticsEnabled }
            onTap = {
                val state = stateManager.state.value
                when (state.mode) {
                    // Tap w ukrytej wyspie przywraca ja albo daje bounce, gdy nie ma czego przywracac
                    IslandMode.HIDDEN -> {
                        // Okno w bezczynnosci jest GONE - tap musi je przywrocic NATYCHMIAST,
                        // jeszcze przed pierwsza klatka animacji bounce.
                        showVisualTemporarily()
                        if (state.temporarilyHidden) {
                            stateManager.restoreFromTemporaryHide()
                        } else {
                            bounceTaps.value += 1
                        }
                    }
                    IslandMode.COMPACT -> handleCompactTap(
                        settingsRepository.settings.value,
                        state,
                        stateManager,
                    )
                    IslandMode.EXPANDED -> Unit
                }
            }
            // Long press zawsze rozwija; z tymczasowego ukrycia expand() przywraca i rozwija
            onLongPress = { stateManager.expand() }
            // Tap na babelku: w trybie iOS otwiera muzyke (jesli ma sesje), inaczej promuje drugi modul
            onSecondaryTap = {
                val state = stateManager.state.value
                if (settingsRepository.settings.value.tapOpensApp) {
                    val music = state.secondary as? IslandEvent.Music
                    if (music?.controls != null) {
                        music.controls.openSession()
                    } else {
                        stateManager.focusSecondary(expand = true)
                    }
                } else {
                    stateManager.focusSecondary(expand = true)
                }
            }
            onSecondaryLongPress = {
                if (settingsRepository.settings.value.tapOpensApp) {
                    stateManager.focusSecondary(expand = true)
                } else {
                    // Bez rozwijania: tylko zamiana slotow w COMPACT
                    stateManager.focusSecondary(expand = false)
                }
            }
            onSwipeHorizontal = {
                val state = stateManager.state.value
                when {
                    state.mode == IslandMode.COMPACT -> stateManager.hideTemporarily()
                    state.mode == IslandMode.HIDDEN && state.temporarilyHidden ->
                        stateManager.restoreFromTemporaryHide()
                }
            }
        }

        visualView = view
        touchView = touch
        displayOn.value = isDisplayOn()
        if (shouldShowOverlay(displayOn.value, settingsRepository.settings.value.hideInLandscape, isLandscape.value)) {
            // Start/resume odpala sie w attachOverlay - bez okna Compose ma byc zatrzymany.
            attachOverlay(settingsRepository, stateManager)
        }

        getSystemService(DisplayManager::class.java)
            .registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        displayListenerRegistered = true

        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        startWindowUpdates(settingsRepository, stateManager, displayOn, serviceScope)
        observeModuleToggles(settingsRepository, stateManager, controllers, serviceScope)

        scope = serviceScope
        flashlightController = flashlight
        mediaControllerManager = media
        batteryController = battery
        ringerModeController = ringerMode
        bluetoothController = bluetooth
    }

    // Tap w COMPACT: domyslnie rozwija wyspe, w trybie iOS otwiera aplikacje zrodlowa
    private fun handleCompactTap(
        settings: IslandSettings,
        state: IslandUiState,
        stateManager: IslandStateManager,
    ) {
        if (!settings.tapOpensApp) {
            stateManager.expand()
            return
        }
        when (val primary = state.primary) {
            is IslandEvent.Music -> {
                val controls = primary.controls
                if (controls != null) controls.openSession() else stateManager.expand()
            }
            is IslandEvent.Notification -> {
                try {
                    primary.contentIntent?.send()
                } catch (e: PendingIntent.CanceledException) {
                    // Powiadomienie wycofane - nie ma dokad otwierac
                }
                stateManager.dismissNotification()
                stateManager.collapse()
            }
            // Latarka nie ma ekranu do otwarcia, wiec tap dalej rozwija
            IslandEvent.Flashlight -> stateManager.expand()
            // Baner baterii tez nie ma celu do otwarcia - tap rozwija karte z detalem
            is IslandEvent.Battery -> stateManager.expand()
            // Baner trybu dzwonka: tap w trakcie 2 s rozwija karte z nazwa trybu
            is IslandEvent.RingerMode -> stateManager.expand()
            // Baner sluchawek tez nie ma ekranu do otwarcia - tap rozwija karte z detalem
            is IslandEvent.Bluetooth -> stateManager.expand()
            // Rozmowa: tap otwiera ekran rozmowy (dialer albo komunikator). Symulowana
            // rozmowa nie ma contentIntent, wiec rozwija karte z Odbierz/Odrzuc.
            is IslandEvent.Call -> {
                val intent = primary.contentIntent
                if (intent != null) {
                    sendPendingIntent(intent)
                } else {
                    stateManager.expand()
                }
            }
            // Live activity: tap otwiera aplikacje zegara/nawigacji, a bez celu rozwija karte.
            is IslandEvent.Timer -> {
                val intent = primary.contentIntent
                if (intent != null) {
                    sendPendingIntent(intent)
                } else {
                    stateManager.expand()
                }
            }
            is IslandEvent.Navigation -> {
                val intent = primary.contentIntent
                if (intent != null) {
                    sendPendingIntent(intent)
                } else {
                    stateManager.expand()
                }
            }
            null -> stateManager.expand()
        }
    }

    // Intencje akcji powiadomienia maja krotki czas zycia - po zakonczeniu rozmowy
    // PendingIntent jest anulowany, a przy zmianie uprawnien send() rzuca SecurityException.
    // Serwis ulatwien nie moze zginac przez pojedyncza akcje, wiec lapem kazdy RuntimeException.
    private fun sendPendingIntent(intent: PendingIntent) {
        try {
            intent.send()
        } catch (e: RuntimeException) {
            // Akcja juz nieaktualna albo cel zniknal - nie ma do czego wracac
        }
    }

    // Krotki tick jak na iOS przy akcji powiadomienia; respektuje przelacznik wibracji.
    private fun tickHaptic(settingsRepository: SettingsRepository) {
        if (!settingsRepository.settings.value.hapticsEnabled) return
        visualView?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    // Symulowany timer nie ma intencji: pauza zamraza pozostaly czas, a wznowienie
    // przesuwa punkt odniesienia tak, zeby licznik ruszyl dokladnie od zamrozonej wartosci.
    private fun toggleSimulatedTimerPause(timer: IslandEvent.Timer): IslandEvent.Timer {
        if (timer.isPaused) {
            val remaining = timer.remainingMsWhenPaused ?: 0L
            val now = System.currentTimeMillis()
            return if (timer.isCountDown) {
                timer.copy(
                    isPaused = false,
                    remainingMsWhenPaused = null,
                    targetOrBaseTimeMs = now + remaining,
                )
            } else {
                timer.copy(
                    isPaused = false,
                    remainingMsWhenPaused = null,
                    targetOrBaseTimeMs = now - remaining,
                )
            }
        }
        val remaining = computeTimerDisplayMs(
            targetOrBaseTimeMs = timer.targetOrBaseTimeMs,
            isCountDown = timer.isCountDown,
            isPaused = false,
            remainingMsWhenPaused = null,
            nowMs = System.currentTimeMillis(),
        )
        return timer.copy(isPaused = true, remainingMsWhenPaused = remaining)
    }

    // Otwiera systemowy przelacznik wyjscia audio; kazdy kandydat startuje z wlasnym
    // FLAG_ACTIVITY_NEW_TASK, bo serwis nie ma zadnego taska do odziedziczenia
    private fun openAudioOutput() {
        for (intent in audioOutputIntentCandidates()) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // Panel niedostepny na tym urzadzeniu - probujemy kolejny
            } catch (e: SecurityException) {
                // System zablokowal start z tla - probujemy kolejny
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        releaseOverlay()
        super.onDestroy()
    }

    // onServiceConnected moze przyjsc ponownie bez onDestroy, a wtedy bez sprzatania zostalyby dwa okna
    private fun releaseOverlay() {
        hideIdleHandler.removeCallbacksAndMessages(null)
        bounceGuardUntilMs = 0L
        flashlightController?.unregister()
        flashlightController = null
        mediaControllerManager?.unregister()
        mediaControllerManager = null
        batteryController?.unregister()
        batteryController = null
        ringerModeController?.unregister()
        ringerModeController = null
        bluetoothController?.unregister()
        bluetoothController = null
        scope?.cancel()
        scope = null
        if (displayListenerRegistered) {
            getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
            displayListenerRegistered = false
        }
        detachOverlay(windowManager())
        visualView = null
        touchView = null
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
    }

    // isAttachedToWindow jest true dopiero po pierwszej traversalu, wiec flaga musi byc ustawiana wprost
    private fun attachOverlay(
        settingsRepository: SettingsRepository,
        stateManager: IslandStateManager,
    ) {
        if (overlayAttached) return
        val visual = visualView ?: return
        val touch = touchView ?: return
        val settings = settingsRepository.settings.value
        val bounds = cutout.value
        val state = stateManager.state.value
        val windowManager = windowManager()
        windowManager.addView(visual, buildVisualParams(settings, bounds, state.mode))
        val touchWindow = buildTouchParams(settings, bounds, state)
        touch.splitBoundaryPx = touchWindow.splitBoundaryPx
        windowManager.addView(touch, touchWindow.params)
        overlayAttached = true
        // Compose zyje tylko razem z oknem: po podlaczeniu wznawiamy recomposer, zeby
        // collectAsStateWithLifecycle i timery LaunchedEffect znowu dzialaly (i rysowaly).
        lifecycleOwner?.onStart()
        lifecycleOwner?.onResume()
        syncVisualVisibility(settings, state)
    }

    private fun detachOverlay(windowManager: WindowManager) {
        if (!overlayAttached) return
        visualView?.let { windowManager.removeView(it) }
        touchView?.let { windowManager.removeView(it) }
        overlayAttached = false
        // Ekran zgasl albo wyspa schowana w landscape: pauzujemy Compose,
        // zeby animacje i recomposer nie palily CPU w tle.
        lifecycleOwner?.onPause()
        lifecycleOwner?.onStop()
    }

    // Okno wizualne jest GONE tylko w HIDDEN z ukryta pigulka. Kazdy inny stan natychmiast
    // przywraca VISIBLE - okno nigdy nie moze zostac schowane, gdy wyspa ma byc widoczna.
    // Wylacznie widocznosc: szerokosc i wysokosc okna pozostaja bez zmian (zero resize).
    private fun syncVisualVisibility(settings: IslandSettings, state: IslandUiState) {
        val potentiallyVisible = state.mode != IslandMode.HIDDEN ||
            !(settings.hideWhenIdle || state.temporarilyHidden)
        if (potentiallyVisible) {
            showVisual()
        }
    }

    private fun showVisual() {
        visualView?.visibility = View.VISIBLE
    }

    // Tap w ukryta pigulke: okno wraca od razu, a raport "idle hidden" z poprzedniej
    // klatki nie moze schowac trwajacego bounce'a.
    private fun showVisualTemporarily() {
        showVisual()
        bounceGuardUntilMs = SystemClock.uptimeMillis() + BOUNCE_GUARD_MS
    }

    // Compose zglasza koniec fade-outu; serwis jeszcze raz potwierdza, ze wyspa nadal
    // jest w bezczynnosci, i tylko wtedy chowa warstwe przed SurfaceFlingerem.
    private fun hideIdleVisual(
        settingsRepository: SettingsRepository,
        stateManager: IslandStateManager,
    ) {
        val waitMs = bounceGuardUntilMs - SystemClock.uptimeMillis()
        if (waitMs > 0) {
            // Bounce jeszcze trwa - sprawdzimy ponownie po jego zakonczeniu.
            hideIdleHandler.postDelayed(
                { hideIdleVisual(settingsRepository, stateManager) },
                waitMs,
            )
            return
        }
        val settings = settingsRepository.settings.value
        val state = stateManager.state.value
        val idleHidden = state.mode == IslandMode.HIDDEN &&
            (settings.hideWhenIdle || state.temporarilyHidden)
        if (idleHidden && overlayAttached) {
            visualView?.visibility = View.GONE
        }
    }

    // Wylaczenie modulu w ustawieniach dziala natychmiast: jego aktualnie widoczny
    // stan jest czyszczony jeszcze przed nastepna aktualizacja okna, a kontroler jest
    // odpinany (zadnych receiverow, TorchCallbackow ani listenerow sesji w tle).
    // Ponowne wlaczenie rejestruje kontroler od nowa ze swieza baza (bez starego baneru).
    private fun observeModuleToggles(
        settingsRepository: SettingsRepository,
        stateManager: IslandStateManager,
        controllers: ModuleControllers,
        scope: CoroutineScope,
    ) {
        scope.launch(Dispatchers.Main) {
            var previous = ModuleToggleState.from(settingsRepository.settings.value)
            settingsRepository.settings.collect { settings ->
                val next = ModuleToggleState.from(settings)
                val disabled = modulesDisabled(previous, next)
                clearModules(disabled, stateManager)
                disabled.forEach { module -> controllers.setEnabled(module, false) }
                val enabled = modulesEnabled(previous, next)
                enabled.forEach { module -> controllers.setEnabled(module, true) }
                if (IslandModule.MUSIC in enabled) {
                    controllers.media.refresh()
                }
                previous = next
            }
        }
    }

    private fun startWindowUpdates(
        settingsRepository: SettingsRepository,
        stateManager: IslandStateManager,
        displayOn: StateFlow<Boolean>,
        scope: CoroutineScope,
    ) {
        // Okno wizualne ma staly rozmiar (tyle co rozwinieta wyspa), wiec animacje pigulki nie zmieniaja
        // powierzchni. Wczesniej kazdy updateViewLayout przesuwal okno o kilka klatek w lewo.
        scope.launch(Dispatchers.Main) {
            combine(
                settingsRepository.settings,
                cutout,
                stateManager.state
                    .map {
                        WindowSnapshot(
                            mode = it.mode,
                            temporarilyHidden = it.temporarilyHidden,
                            notification = it.primary is IslandEvent.Notification,
                            battery = it.primary is IslandEvent.Battery,
                            ringer = it.primary is IslandEvent.RingerMode,
                            bluetooth = it.primary is IslandEvent.Bluetooth,
                            call = it.primary is IslandEvent.Call,
                            timer = it.primary is IslandEvent.Timer,
                            navigation = it.primary is IslandEvent.Navigation,
                            hasSecondary = it.secondary != null,
                        )
                    }
                    .distinctUntilChanged(),
            ) { _, _, _ -> Unit }
                .collect {
                    applyWindow(settingsRepository, stateManager)
                }
        }
        // Widocznosc zalezy od ekranu, orientacji i ustawienia hideInLandscape - kazda zmiana
        // doklada lub odpina okno. Musi byc osobno: bez okna nie ma innych emisji, ktore by je przywrocily.
        scope.launch(Dispatchers.Main) {
            combine(
                displayOn,
                isLandscape,
                settingsRepository.settings.map { it.hideInLandscape }.distinctUntilChanged(),
            ) { on, landscape, hideInLandscape ->
                shouldShowOverlay(on, hideInLandscape, landscape)
            }
                .distinctUntilChanged()
                .collect { show ->
                    if (show) {
                        attachOverlay(settingsRepository, stateManager)
                    } else {
                        detachOverlay(windowManager())
                    }
                }
        }
    }

    private fun applyWindow(
        settingsRepository: SettingsRepository,
        stateManager: IslandStateManager,
    ) {
        if (!overlayAttached) return
        val visual = visualView ?: return
        val touch = touchView ?: return
        val windowManager = windowManager()
        val settings = settingsRepository.settings.value
        val bounds = cutout.value
        val state = stateManager.state.value
        // Nowy baner/rozwiniecie natychmiast przywraca okno, zanim Compose zacznie rysowac.
        syncVisualVisibility(settings, state)
        val visualParams = buildVisualParams(settings, bounds, state.mode)
        if (!sameWindow(visual.layoutParams, visualParams)) {
            windowManager.updateViewLayout(visual, visualParams)
        }
        val touchParams = buildTouchParams(settings, bounds, state)
        touch.splitBoundaryPx = touchParams.splitBoundaryPx
        if (!sameWindow(touch.layoutParams, touchParams.params)) {
            windowManager.updateViewLayout(touch, touchParams.params)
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

    // Okno wizualne: staly rozmiar rozwinietej wyspy. W HIDDEN/COMPACT nie przyjmuje dotyku,
    // wiec przezroczysty obszar nie blokuje aplikacji pod spodem.
    private fun buildVisualParams(
        settings: IslandSettings,
        cutout: CutoutBounds?,
        mode: IslandMode,
    ): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val (width, height) = IslandSizes.contentPx(
            IslandMode.EXPANDED,
            IslandSizes.diameterPx(cutout, density),
            settings.widthScale,
            density,
            screenWidthPx = screenWidth,
        ).let { (w, h) ->
            // 2 px zapasu na zaokraglenie dp -> px, zeby krawedz pigulki nie byla przycieta
            w + WINDOW_CONTENT_PAD_PX to h + WINDOW_CONTENT_PAD_PX
        }
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        val flags = if (mode == IslandMode.EXPANDED) {
            baseFlags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        } else {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            place(settings, cutout)
        }
    }

    // Okno dotyku: dokladnie nad widoczna pigulka. Jest przezroczyste, wiec jego animowane
    // przemieszczenia nie sa widoczne, a tap/long-press/swipe trafiaja tylko w pigulke.
    // W Split Pill okno obejmuje tez odczepiony babelek po prawej i jest przesuniete o polowe
    // sumy (odstep + srednica), dzieki czemu pigulka zostaje wysrodkowana na wycieciu.
    private fun buildTouchParams(
        settings: IslandSettings,
        cutout: CutoutBounds?,
        state: IslandUiState,
    ): TouchWindow {
        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val diameter = IslandSizes.diameterPx(cutout, density)
        val (contentWidth, height) = IslandSizes.contentPx(
            state.mode,
            diameter,
            settings.widthScale,
            density,
            notification = state.primary is IslandEvent.Notification,
            battery = state.primary is IslandEvent.Battery,
            ringer = state.primary is IslandEvent.RingerMode,
            bluetooth = state.primary is IslandEvent.Bluetooth,
            call = state.primary is IslandEvent.Call,
            timer = state.primary is IslandEvent.Timer,
            navigation = state.primary is IslandEvent.Navigation,
            screenWidthPx = screenWidth,
        )
        val split = if (state.mode == IslandMode.COMPACT && state.secondary != null) {
            IslandSizes.splitTouchBoundsPx(contentWidth, diameter, density)
        } else {
            null
        }
        val width = split?.totalWidthPx ?: contentWidth
        val minTouch = (MIN_TOUCH_SIZE_DP * density).toInt()
        val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        // Niewidoczna pigulka (hideWhenIdle) nie moze lykac dotkniec przeznaczonych dla aplikacji pod spodem.
        // Gdy wyspa jest tylko tymczasowo schowana, okno dotyku zostaje aktywne, zeby tap ja przywrocil.
        val invisibleIdle = state.mode == IslandMode.HIDDEN &&
            settings.hideWhenIdle &&
            !state.temporarilyHidden
        // W EXPANDED dotyk obsluguje okno wizualne (przyciski muzyki, powiadomienia)
        val flags = if (state.mode == IslandMode.EXPANDED || invisibleIdle) {
            baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            baseFlags
        }
        val params = WindowManager.LayoutParams(
            width.coerceAtLeast(minTouch),
            height.coerceAtLeast(minTouch),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            place(settings, cutout, extraOffsetX = split?.centerOffsetXPx ?: 0)
        }
        return TouchWindow(params, split?.splitBoundaryPx)
    }

    private fun WindowManager.LayoutParams.place(
        settings: IslandSettings,
        cutout: CutoutBounds?,
        extraOffsetX: Int = 0,
    ) {
        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val baseCenterX = cutout?.centerX ?: screenWidth / 2
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        x = baseCenterX - screenWidth / 2 + (settings.offsetX * density).toInt() + extraOffsetX
        y = (cutout?.top ?: 0) + (settings.offsetY * density).toInt()
        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }
}

private const val WINDOW_CONTENT_PAD_PX = 2
private const val MIN_TOUCH_SIZE_DP = 48
private const val MIN_SWIPE_DP = 32
// Bounce trwa 220 ms + fade-in/out po 180 ms; okno zostaje VISIBLE przez caly ten czas.
private const val BOUNCE_GUARD_MS = 600L

// Wlaczanie/wylaczanie kontrolerow modulow w jednym miejscu: rejestracja startowa
// i przelaczniki w ustawieniach uzywaja dokladnie tej samej sciezki.
private class ModuleControllers(
    val flashlight: FlashlightController,
    val media: MediaControllerManager,
    val battery: BatteryController,
    val ringerMode: RingerModeController,
    val bluetooth: BluetoothController,
) {

    fun setEnabled(module: IslandModule, enabled: Boolean) {
        when (module) {
            IslandModule.FLASHLIGHT -> if (enabled) flashlight.register() else flashlight.unregister()
            IslandModule.MUSIC -> if (enabled) media.register() else media.unregister()
            IslandModule.BATTERY -> if (enabled) battery.register() else battery.unregister()
            IslandModule.RINGER -> if (enabled) ringerMode.register() else ringerMode.unregister()
            IslandModule.BLUETOOTH -> if (enabled) bluetooth.register() else bluetooth.unregister()
            else -> Unit
        }
    }
}

// Granica miedzy pigulka a babelkiem w oknie dotyku Split Pill (null = jedno okno bez podzialu)
private data class TouchWindow(
    val params: WindowManager.LayoutParams,
    val splitBoundaryPx: Int?,
)

// Zmiany, ktore moga przestawic okna; secondary wplywa na szerokosc okna dotyku
private data class WindowSnapshot(
    val mode: IslandMode,
    val temporarilyHidden: Boolean,
    val notification: Boolean,
    val battery: Boolean,
    val ringer: Boolean,
    val bluetooth: Boolean,
    val call: Boolean,
    val timer: Boolean,
    val navigation: Boolean,
    val hasSecondary: Boolean,
)

private fun sameWindow(current: ViewGroup.LayoutParams?, next: WindowManager.LayoutParams): Boolean {
    val params = current as? WindowManager.LayoutParams ?: return false
    return params.width == next.width &&
        params.height == next.height &&
        params.x == next.x &&
        params.y == next.y &&
        params.flags == next.flags
}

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

// Przezroczyste okno dotyku dla zwinietych trybow; gesty ida do stateManagera, a bounce do Compose
private class IslandTouchView(context: Context) : View(context) {

    var onTap: (() -> Unit)? = null
    var onLongPress: (() -> Unit)? = null
    var onSecondaryTap: (() -> Unit)? = null
    var onSecondaryLongPress: (() -> Unit)? = null
    var onSwipeHorizontal: (() -> Unit)? = null
    var hapticsEnabled: (() -> Boolean)? = null

    // Ustawiane przez serwis w trybie Split Pill; x > granicy oznacza babelek
    var splitBoundaryPx: Int? = null

    private val minSwipePx = (MIN_SWIPE_DP * context.resources.displayMetrics.density).toInt()

    private val gestures = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                haptic(HapticFeedbackConstants.CLOCK_TICK)
                if (isSecondary(e)) onSecondaryTap?.invoke() else onTap?.invoke()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                haptic(HapticFeedbackConstants.LONG_PRESS)
                if (isSecondary(e)) onSecondaryLongPress?.invoke() else onLongPress?.invoke()
            }

            // Poziomy fling to swipe-hide; pionowy (scroll) i tapy celowo nie lapia sie tutaj
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float,
            ): Boolean {
                if (e1 == null) return false
                val dx = e2.x - e1.x
                val dy = e2.y - e1.y
                if (abs(dx) < minSwipePx || abs(dx) <= abs(dy)) return false
                haptic(HapticFeedbackConstants.CLOCK_TICK)
                onSwipeHorizontal?.invoke()
                return true
            }
        },
    )

    init {
        isClickable = true
    }

    private fun isSecondary(e: MotionEvent): Boolean {
        val boundary = splitBoundaryPx ?: return false
        return e.x > boundary
    }

    private fun haptic(constant: Int) {
        if (hapticsEnabled?.invoke() != true) return
        performHapticFeedback(constant)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestures.onTouchEvent(event)
        return true
    }
}