package com.example.dynamicisland.ui.island

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.service.CutoutBounds
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandMode
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.NotificationAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

private const val BOUNCE_HOLD_MS = 220L

// Jeden spring dla szerokosci, wysokosci i promienia - ksztalt i rozmiar zmieniaja sie razem
private val IslandSpring = spring<Dp>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

// Slabszy spring dla babelka: lekko sprężysty, ale bez dlugiego kołysania
private val SplitSpring = spring<Dp>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)

@Composable
fun IslandRoot(
    settingsRepository: SettingsRepository,
    cutout: StateFlow<CutoutBounds?>,
    stateManager: IslandStateManager,
    bounceTaps: StateFlow<Int>,
    onFlashlightOff: () -> Unit,
    onNotificationOpen: (IslandEvent.Notification) -> Unit,
    onNotificationDismiss: (IslandEvent.Notification) -> Unit,
    onNotificationAction: (IslandEvent.Notification, NotificationAction) -> Unit,
    onAudioOutputClick: () -> Unit,
    onCallAnswer: () -> Unit,
    onCallDecline: () -> Unit,
    onCallOpen: () -> Unit,
    onTimerPauseResume: () -> Unit,
    onTimerStop: () -> Unit,
    onTimerOpen: () -> Unit,
    onNavigationOpen: () -> Unit,
    // Zgloszenie do serwisu, ze fade-out pigulki sie skonczyl i okno moze byc GONE.
    onIdleFullyHidden: () -> Unit,
) {
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val bounds by cutout.collectAsStateWithLifecycle()
    val state by stateManager.state.collectAsStateWithLifecycle()
    val tapCount by bounceTaps.collectAsStateWithLifecycle()
    val view = LocalView.current
    val density = LocalDensity.current
    // Wysoki cutout (np. punch-hole z paskiem statusu) -> kola o srednicy szerokosci wyciecia
    val diameter = with(density) { IslandSizes.diameterPx(bounds, this.density).toDp() }

    var bouncing by remember { mutableStateOf(false) }
    val bounce by animateFloatAsState(
        targetValue = if (bouncing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow),
        label = "islandBounce",
    )
    // Tap w HIDDEN przychodzi z okna dotyku (Compose nie dostaje dotkniec w zwinietych trybach)
    LaunchedEffect(tapCount) {
        if (tapCount == 0) return@LaunchedEffect
        bouncing = true
        delay(BOUNCE_HOLD_MS)
        bouncing = false
    }

    val isNotification = state.primary is IslandEvent.Notification
    val isBattery = state.primary is IslandEvent.Battery
    val isRinger = state.primary is IslandEvent.RingerMode
    val isBluetooth = state.primary is IslandEvent.Bluetooth
    val isCall = state.primary is IslandEvent.Call
    val isTimer = state.primary is IslandEvent.Timer
    val isNavigation = state.primary is IslandEvent.Navigation
    val hasNotificationActions = (state.primary as? IslandEvent.Notification)
        ?.actions
        ?.isNotEmpty() == true
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val targetWidth = when (state.mode) {
        IslandMode.HIDDEN -> diameter * settings.widthScale
        IslandMode.COMPACT -> {
            val side = IslandSizes.compactSideDp(
                notification = isNotification,
                battery = isBattery,
                ringer = isRinger,
                bluetooth = isBluetooth,
                call = isCall,
                timer = isTimer,
                navigation = isNavigation,
            )
            diameter * settings.widthScale + (side + IslandSizes.CutoutGap) * 2
        }
        IslandMode.EXPANDED -> IslandSizes.expandedWidthDp(screenWidth)
    }
    val targetHeight = when (state.mode) {
        IslandMode.HIDDEN -> diameter
        IslandMode.COMPACT -> diameter
        IslandMode.EXPANDED -> IslandSizes.expandedHeightDp(
            call = isCall,
            timer = isTimer,
            navigation = isNavigation,
            notification = isNotification,
            notificationActions = hasNotificationActions,
        )
    }
    // W HIDDEN/COMPACT pigulka jest kapsula (promien = polowa srednicy), w EXPANDED lagodnie
    // przechodzi w 28.dp, a rozmowa i live activity w grubsza kapsule iOS (42.dp).
    val targetRadius = when (state.mode) {
        IslandMode.EXPANDED -> IslandSizes.expandedRadiusDp(
            call = isCall,
            timer = isTimer,
            navigation = isNavigation,
        )
        else -> diameter / 2
    }

    val animatedWidth by animateDpAsState(targetWidth, IslandSpring, label = "islandWidth")
    val animatedHeight by animateDpAsState(targetHeight, IslandSpring, label = "islandHeight")
    val animatedRadius by animateDpAsState(targetRadius, IslandSpring, label = "islandRadius")
    val shape = RoundedCornerShape(animatedRadius)

    val swipeThresholdPx = with(density) { 40.dp.toPx() }

    // hideWhenIdle wygasza pigulke w HIDDEN; swipe-hide robi to samo niezaleznie od ustawienia
    val visible = !(
        state.mode == IslandMode.HIDDEN &&
            (settings.hideWhenIdle || state.temporarilyHidden) &&
            !bouncing
    )
    val pillAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(180),
        label = "pillAlpha",
    )

    // Okno wizualne zostaje VISIBLE do konca fade-outu; gdy pigulka jest calkiem przezroczysta
    // i nie trwa bounce, serwis chowa je (GONE) i SurfaceFlinger przestaje komponowac warstwe.
    val idleFullyHidden = state.mode == IslandMode.HIDDEN && !visible && !bouncing && pillAlpha == 0f
    LaunchedEffect(idleFullyHidden) {
        if (idleFullyHidden) onIdleFullyHidden()
    }

    // Split Pill: drugi, odczepiony babelek po prawej stronie glownej pigulki.
    // Ostatni niepusty secondary trzymamy dluzej, zeby ikona nie zniknela w trakcie animacji powrotu.
    val secondaryEvent = state.secondary
    var lastSecondary by remember { mutableStateOf<IslandEvent?>(null) }
    LaunchedEffect(secondaryEvent) {
        if (secondaryEvent != null) lastSecondary = secondaryEvent
    }
    val bubbleEvent = secondaryEvent ?: lastSecondary
    val bubbleVisible = state.mode == IslandMode.COMPACT && secondaryEvent != null
    val bubbleOffset by animateDpAsState(
        targetValue = if (bubbleVisible) {
            animatedWidth / 2 + IslandSizes.SplitGap + diameter / 2
        } else {
            0.dp
        },
        animationSpec = SplitSpring,
        label = "splitOffset",
    )
    val bubbleScale by animateFloatAsState(
        targetValue = if (bubbleVisible) 1f else 0.4f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "splitScale",
    )
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (bubbleVisible) 1f else 0f,
        animationSpec = tween(160),
        label = "splitAlpha",
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // Karta rozmowy jest nizsza od stalej wysokosci okna wizualnego, wiec przezroczysty
        // pas pod nia tez zamyka wyspe - tap w pustke nie moze zostawic karty otwartej.
        if (state.mode == IslandMode.EXPANDED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = animatedHeight)
                    .pointerInput(Unit) {
                        detectTapGestures { stateManager.collapse() }
                    },
            )
        }
        // Rysowany PRZED pigulka, wiec wychodzi zza jej prawej krawedzi
        Box(
            modifier = Modifier
                .offset(x = bubbleOffset)
                .size(diameter)
                .graphicsLayer {
                    scaleX = bubbleScale
                    scaleY = bubbleScale
                    alpha = bubbleAlpha * pillAlpha
                }
                .clip(CircleShape)
                .background(Color.Black, CircleShape)
                .border(0.75.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            bubbleEvent?.let { event -> SecondaryBubbleContent(event, bubbleSize = diameter) }
        }
        Box(
            modifier = Modifier
                .width(animatedWidth)
                .height(animatedHeight)
                // Bounce tylko skaluje warstwe graficzna: zero layout passow i zero zmian rozmiaru okna.
                // Okno wizualne ma staly rozmiar rozwinietej wyspy, wiec odbicie zawsze sie w nim miesci,
                // a origin Y = 0 trzyma gorna krawedz pigulki na miejscu.
                .graphicsLayer {
                    scaleX = 1f + 0.5f * bounce
                    scaleY = 1f + 0.4f * bounce
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    alpha = pillAlpha
                }
                .clip(shape)
                .background(Color.Black, shape)
                // Jasna krawedz: czarna pigulka pozostaje widoczna na ciemnym tle
                .border(0.75.dp, Color.White.copy(alpha = 0.12f), shape)
                .pointerInput(state.mode) {
                    if (state.mode == IslandMode.EXPANDED) {
                        var upDistance = 0f
                        var collapsed = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                upDistance = 0f
                                collapsed = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                if (!collapsed) {
                                    upDistance += dragAmount
                                    if (upDistance < -swipeThresholdPx) {
                                        collapsed = true
                                        if (settings.hapticsEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                        stateManager.collapse()
                                    }
                                }
                            },
                        )
                    }
                },
        ) {
            AnimatedContent(
                targetState = state.mode,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    (fadeIn(animationSpec = tween(140)) +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(160)))
                        .togetherWith(fadeOut(animationSpec = tween(90)))
                },
                label = "islandContent",
            ) { mode ->
                when (mode) {
                    IslandMode.HIDDEN -> Unit
                    IslandMode.COMPACT -> CompactContent(state, diameter)
                    IslandMode.EXPANDED -> ExpandedContent(
                        state,
                        onFlashlightOff,
                        onNotificationOpen,
                        onNotificationDismiss,
                        onNotificationAction,
                        onAudioOutputClick,
                        onCallAnswer,
                        onCallDecline,
                        onCallOpen,
                        onTimerPauseResume,
                        onTimerStop,
                        onTimerOpen,
                        onNavigationOpen,
                    )
                }
            }
        }
    }
}