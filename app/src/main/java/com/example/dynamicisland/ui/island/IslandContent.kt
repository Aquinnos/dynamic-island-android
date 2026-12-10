package com.example.dynamicisland.ui.island

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.dynamicisland.R
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandUiState

private val DotSize = 10.dp
private val CompactArtSize = 26.dp
private val ExpandedArtSize = 56.dp
private val TransportButtonSize = 36.dp
private val MusicColor = Color(0xFF1DB954)
private val FlashlightColor = Color(0xFFFFD60A)
private val NotificationColor = Color(0xFF0A84FF)

@Composable
fun CompactContent(state: IslandUiState, cutoutDiameter: Dp) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val primary = state.primary
        val isNotification = primary is IslandEvent.Notification
        val side = if (isNotification) IslandSizes.CompactTextSide else IslandSizes.CompactSide
        Box(
            modifier = Modifier.width(side),
            contentAlignment = if (isNotification) Alignment.CenterStart else Alignment.Center,
        ) {
            when {
                primary is IslandEvent.Music -> MusicArt(primary.albumArt, CompactArtSize)
                primary is IslandEvent.Notification -> MusicArt(primary.icon, CompactArtSize, Modifier.padding(start = 6.dp))
                primary != null -> EventDot(primary)
            }
        }
        Spacer(modifier = Modifier.width(cutoutDiameter + IslandSizes.CutoutGap * 2))
        val secondary = state.secondary
        Box(
            modifier = Modifier.width(side),
            contentAlignment = if (isNotification && secondary == null) Alignment.CenterStart else Alignment.Center,
        ) {
            when {
                secondary != null -> EventDot(secondary)
                primary is IslandEvent.Music -> MusicVisualizer(primary.isPlaying, MusicColor)
                primary is IslandEvent.Flashlight -> Text(
                    text = stringResource(R.string.island_flashlight_indicator),
                    style = MaterialTheme.typography.labelSmall,
                    color = FlashlightColor,
                )
                primary is IslandEvent.Notification -> MarqueeText(
                    text = primary.appName,
                    color = NotificationColor,
                    modifier = Modifier.padding(end = 6.dp),
                )
                else -> Spacer(modifier = Modifier.size(DotSize))
            }
        }
    }
}

// Nazwa apki dluzsza niz pole przewija sie tak, by odslaniac slowo od lewej do prawej.
// Canvas zamiast Text: Text z overflow=Clip przycina glify do wlasnej szerokosci,
// wiec przesuniecie offsetem nie odslania ogona slowa
@Composable
private fun MarqueeText(text: String, color: Color, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall.copy(color = color)
    val measurer = rememberTextMeasurer()
    val layout = remember(text, style) {
        measurer.measure(text, style = style, maxLines = 1, softWrap = false)
    }
    val density = LocalDensity.current
    val viewportDp = IslandSizes.CompactTextSide - 6.dp
    val overflowPx = (layout.size.width - with(density) { viewportDp.toPx() }).coerceAtLeast(0f)
    val fraction by rememberInfiniteTransition(label = "marquee").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, delayMillis = 800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "marqueeOffset",
    )
    Canvas(
        modifier = modifier
            .width(viewportDp)
            .height(with(density) { layout.size.height.toDp() })
            .clipToBounds(),
    ) {
        drawText(layout, topLeft = Offset(-overflowPx * fraction, 0f))
    }
}

@Composable
private fun EventDot(event: IslandEvent) {
    Box(
        modifier = Modifier
            .size(DotSize)
            .background(event.accentColor, CircleShape),
    )
}

@Composable
fun ExpandedContent(
    state: IslandUiState,
    onFlashlightOff: () -> Unit,
    onNotificationOpen: (IslandEvent.Notification) -> Unit,
) {
    val event = state.primary ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = event is IslandEvent.Notification) {
                if (event is IslandEvent.Notification) onNotificationOpen(event)
            }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (event is IslandEvent.Music) {
            MusicExpanded(event)
        } else {
            Text(
                text = event.displayLabel(),
                style = MaterialTheme.typography.labelMedium,
                color = event.accentColor,
            )
            Text(
                text = event.displayTitle(),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            event.displaySubtitle()?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB0B0B0),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (event is IslandEvent.Flashlight) {
                Button(onClick = onFlashlightOff) {
                    Text(text = stringResource(R.string.island_flashlight_off_button))
                }
            }
        }
    }
}

@Composable
private fun MusicArt(art: ImageBitmap?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    if (art != null) {
        Image(
            bitmap = art,
            contentDescription = null,
            modifier = modifier.size(size).clip(shape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(modifier = modifier.size(size).clip(shape).background(Color(0xFF2A2A2A)))
    }
}

@Composable
private fun MusicExpanded(event: IslandEvent.Music) {
    val controls = event.controls
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MusicArt(
            art = event.albumArt,
            size = ExpandedArtSize,
            modifier = Modifier.clickable(enabled = controls != null) { controls?.openSession() },
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = event.artist,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB0B0B0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        IconButton(
            onClick = { controls?.previous() },
            enabled = controls != null,
            modifier = Modifier.size(TransportButtonSize),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipPrevious,
                contentDescription = stringResource(R.string.island_music_previous),
                tint = if (controls != null) Color.White else Color.White.copy(alpha = 0.38f),
            )
        }
        IconButton(
            onClick = { controls?.playPause() },
            enabled = controls != null,
            modifier = Modifier.size(TransportButtonSize),
        ) {
            Icon(
                imageVector = if (event.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.island_music_play_pause),
                tint = if (controls != null) Color.White else Color.White.copy(alpha = 0.38f),
            )
        }
        IconButton(
            onClick = { controls?.next() },
            enabled = controls != null,
            modifier = Modifier.size(TransportButtonSize),
        ) {
            Icon(
                imageVector = Icons.Filled.SkipNext,
                contentDescription = stringResource(R.string.island_music_next),
                tint = if (controls != null) Color.White else Color.White.copy(alpha = 0.38f),
            )
        }
    }
}

private val IslandEvent.accentColor: Color
    get() = when (this) {
        is IslandEvent.Music -> MusicColor
        is IslandEvent.Flashlight -> FlashlightColor
        is IslandEvent.Notification -> NotificationColor
    }

@Composable
private fun IslandEvent.displayLabel(): String = when (this) {
    is IslandEvent.Music -> stringResource(R.string.island_music_label)
    is IslandEvent.Flashlight -> stringResource(R.string.island_flashlight_label)
    is IslandEvent.Notification -> appName
}

@Composable
private fun IslandEvent.displayTitle(): String = when (this) {
    is IslandEvent.Music -> title
    is IslandEvent.Flashlight -> stringResource(R.string.island_flashlight_on)
    is IslandEvent.Notification -> title
}

private fun IslandEvent.displaySubtitle(): String? = when (this) {
    is IslandEvent.Music -> artist
    is IslandEvent.Flashlight -> null
    is IslandEvent.Notification -> text
}