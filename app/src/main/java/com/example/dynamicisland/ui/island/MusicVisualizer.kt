package com.example.dynamicisland.ui.island

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private const val WaveBarCount = 6
private const val WAVE_WIDTH_DP = 22f
private const val WAVE_HEIGHT_DP = 14f
private const val WAVE_BAR_WIDTH_DP = 2f

// Szesc paskow jak w iOS: srodek lekko wyzszy, skrajne nizsze, kazdy z wlasna faza,
// dzieki czemu ruch wyglada organicznie, a nie jak trzy zgodne sinusoidy.
private val WaveEnvelope = floatArrayOf(0.62f, 0.86f, 1f, 0.92f, 0.78f, 0.6f)
private val WavePhaseOffset = floatArrayOf(0f, 0.17f, 0.34f, 0.51f, 0.68f, 0.85f)
private const val WaveMinFraction = 0.18f

@Composable
fun MusicVisualizer(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    // Miekkie wygaszenie: pauza laduje paski w niskie kropki zamiast ciac je w jednej klatce
    val amplitude by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = tween(220),
        label = "visualizerAmplitude",
    )
    // Nieskonczona animacja istnieje WYLACZNIE, gdy paski naprawde zyja. W pauzie, po wygaszeniu
    // amplitudy, nie ma aktywnego transition, wiec Choreographer nie wola klatek 60/120 Hz.
    val phase = if (playing || amplitude > 0.01f) {
        val transition = rememberInfiniteTransition(label = "musicVisualizer")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "visualizerProgress",
        ).value
    } else {
        0f
    }
    Canvas(modifier.size(width = WAVE_WIDTH_DP.dp, height = WAVE_HEIGHT_DP.dp)) {
        // Szerokosc paska to dp przeliczone na piksele - surowa wartosc dp jako piksele
        // rozjechalaby odstep i paski nachodzilyby na siebie przy wiekszej gestosci ekranu.
        val barWidth = WAVE_BAR_WIDTH_DP.dp.toPx()
        val gap = waveGapPx(size.width, barWidth)
        for (index in 0 until WaveBarCount) {
            val fraction = WaveMinFraction +
                (barFraction(phase, index) - WaveMinFraction) * amplitude
            val barHeight = size.height * fraction.coerceIn(WaveMinFraction, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

// Wolne miejsce miedzy paskami w pikselach; za waskie plotno daje 0 zamiast ujemnego odstepu.
internal fun waveGapPx(canvasWidthPx: Float, barWidthPx: Float, barCount: Int = WaveBarCount): Float =
    ((canvasWidthPx - barCount * barWidthPx) / (barCount - 1)).coerceAtLeast(0f)

// Dwie nakladajace sie sinusoidy (wolna obwiednia + szybsza fala) daja mniej przewidywalny,
// "oddychajacy" ruch pojedynczego paska
private fun barFraction(phase: Float, index: Int): Float {
    val offset = WavePhaseOffset[index]
    val primary = 0.5f + 0.5f * sin(2.0 * PI * (phase + offset)).toFloat()
    val secondary = 0.5f + 0.5f * sin(2.0 * PI * (phase * 0.61f + offset * 1.7f)).toFloat()
    val shape = 0.72f * primary + 0.28f * secondary
    return WaveEnvelope[index] * (0.35f + 0.65f * shape)
}