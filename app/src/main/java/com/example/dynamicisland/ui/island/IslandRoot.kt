package com.example.dynamicisland.ui.island

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.service.CutoutBounds
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandMode
import com.example.dynamicisland.state.IslandStateManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

private const val BOUNCE_HOLD_MS = 220L

@Composable
fun IslandRoot(
    settingsRepository: SettingsRepository,
    cutout: StateFlow<CutoutBounds?>,
    stateManager: IslandStateManager,
    onFlashlightOff: () -> Unit,
    onNotificationOpen: (IslandEvent.Notification) -> Unit,
    onContentSize: (Int, Int) -> Unit,
) {
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val bounds by cutout.collectAsStateWithLifecycle()
    val state by stateManager.state.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    // Wysoki cutout (np. punch-hole z paskiem statusu) -> kola o srednicy szerokosci wyciecia
    val diameter = with(density) { IslandSizes.diameterPx(bounds, this.density).toDp() }

    var bouncing by remember { mutableStateOf(false) }
    val bounce by animateFloatAsState(
        targetValue = if (bouncing) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessLow),
        label = "islandBounce",
    )
    val scope = rememberCoroutineScope()

    val targetWidth = when (state.mode) {
        IslandMode.HIDDEN -> diameter * settings.widthScale * (1f + 0.5f * bounce)
        IslandMode.COMPACT -> {
            val side = if (state.primary is IslandEvent.Notification) IslandSizes.CompactTextSide else IslandSizes.CompactSide
            diameter * settings.widthScale + (side + IslandSizes.CutoutGap) * 2
        }
        IslandMode.EXPANDED -> IslandSizes.ExpandedWidth
    }
    val targetHeight = when (state.mode) {
        IslandMode.HIDDEN -> diameter * (1f + 0.4f * bounce)
        IslandMode.COMPACT -> diameter
        IslandMode.EXPANDED -> IslandSizes.ExpandedHeight
    }
    val shape = if (state.mode == IslandMode.EXPANDED) {
        RoundedCornerShape(28.dp)
    } else {
        RoundedCornerShape(percent = 50)
    }
    val swipeThresholdPx = with(density) { 40.dp.toPx() }

    Box(
        modifier = Modifier
            .onSizeChanged { onContentSize(it.width, it.height) }
            .clip(shape)
            .background(Color.Black, shape)
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                alignment = Alignment.Center,
            )
            .width(targetWidth)
            .height(targetHeight)
            .pointerInput(state.mode) {
                detectTapGestures(
                    onTap = {
                        when (state.mode) {
                            IslandMode.HIDDEN -> if (!bouncing) {
                                scope.launch {
                                    bouncing = true
                                    delay(BOUNCE_HOLD_MS)
                                    bouncing = false
                                }
                            }
                            IslandMode.COMPACT -> stateManager.expand()
                            IslandMode.EXPANDED -> Unit
                        }
                    },
                    onLongPress = { stateManager.expand() },
                )
            }
            .pointerInput(state.mode) {
                if (state.mode == IslandMode.EXPANDED) {
                    var upDistance = 0f
                    detectVerticalDragGestures(
                        onDragStart = { upDistance = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            upDistance += dragAmount
                            if (upDistance < -swipeThresholdPx) {
                                stateManager.collapse()
                            }
                        },
                    )
                }
            },
    ) {
        when (state.mode) {
            IslandMode.HIDDEN -> Unit
            IslandMode.COMPACT -> CompactContent(state, diameter)
            IslandMode.EXPANDED -> ExpandedContent(state, onFlashlightOff, onNotificationOpen)
        }
    }
}