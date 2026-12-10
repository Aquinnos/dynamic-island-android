package com.example.dynamicisland.ui.island

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun MusicVisualizer(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "musicVisualizer")
    // Odczyt .value tylko w branchu playing: pauza nie invaliduje rysowania co klatke
    val progress = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "visualizerProgress",
    )
    Canvas(modifier.size(width = 18.dp, height = 14.dp)) {
        val fractions = if (playing) {
            val phase = progress.value
            listOf(barFraction(phase), barFraction(phase + 0.33f), barFraction(phase + 0.66f))
        } else {
            listOf(0.3f, 0.45f, 0.3f)
        }
        val barWidth = size.width / 5f
        fractions.forEachIndexed { index, fraction ->
            val barHeight = size.height * fraction
            drawRoundRect(
                color = color,
                topLeft = Offset(index * barWidth * 2f, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

private fun barFraction(phase: Float): Float =
    0.3f + 0.7f * (0.5f + 0.5f * sin(2.0 * PI * phase).toFloat())