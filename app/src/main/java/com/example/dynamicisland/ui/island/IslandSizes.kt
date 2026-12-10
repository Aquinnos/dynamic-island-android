package com.example.dynamicisland.ui.island

import androidx.compose.ui.unit.dp
import com.example.dynamicisland.service.CutoutBounds
import com.example.dynamicisland.state.IslandMode
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

object IslandSizes {
    val CompactSide = 36.dp
    val CompactTextSide = 44.dp
    val CutoutGap = 6.dp
    val ExpandedWidth = 300.dp
    val ExpandedHeight = 140.dp
    private val FallbackDiameter = 36.dp

    // Zapas na bounce w HIDDEN: szerokosc rosnie x1.5, wysokosc x1.4
    private const val BOUNCE_HEADROOM_W = 1.6f
    private const val BOUNCE_HEADROOM_H = 1.5f

    fun diameterPx(cutout: CutoutBounds?, density: Float): Int =
        cutout?.let { min(it.widthPx, it.heightPx) }
            ?: (FallbackDiameter.value * density).roundToInt()

    fun contentPx(
        mode: IslandMode,
        diameterPx: Int,
        widthScale: Float,
        density: Float,
        notification: Boolean = false,
    ): Pair<Int, Int> =
        when (mode) {
            IslandMode.HIDDEN -> (diameterPx * widthScale).roundToInt() to diameterPx
            IslandMode.COMPACT -> {
                val side = if (notification) CompactTextSide else CompactSide
                (diameterPx * widthScale).roundToInt() + ((side + CutoutGap).value * density * 2).roundToInt() to diameterPx
            }
            IslandMode.EXPANDED ->
                (ExpandedWidth.value * density).roundToInt() to (ExpandedHeight.value * density).roundToInt()
        }

    // Okno o dokladnym rozmiarze tresci - WRAP_CONTENT powoduje petle pomiaru i liniowe "pelzniecie" animacji
    fun windowPx(
        mode: IslandMode,
        diameterPx: Int,
        widthScale: Float,
        density: Float,
        notification: Boolean = false,
    ): Pair<Int, Int> {
        val (w, h) = contentPx(mode, diameterPx, widthScale, density, notification)
        return if (mode == IslandMode.HIDDEN) {
            ceil(w * BOUNCE_HEADROOM_W).toInt() to ceil(h * BOUNCE_HEADROOM_H).toInt()
        } else {
            w to h
        }
    }
}
