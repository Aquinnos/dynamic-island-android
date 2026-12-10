package com.example.dynamicisland.modules

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Wyciaga "zywy" kolor z okladki na czarna pigulke.
// extractVibrantColorArgb jest czystym JVM (bez android.graphics.Color), wiec testy
// nie potrzebuja Robolectrica; Bitmap wchodzi tylko w cienkiej nakladce extractFromBitmap.
object ArtworkColorExtractor {
    // 16x16 = 256 probek: wystarcza do rozpoznania barwy i trwa << 1 ms
    private const val SAMPLE_SIZE = 16
    private const val MIN_ALPHA = 0x80
    // Ponizej progu piksel jest praktycznie czarny i nie odrozni sie od tla wyspy
    private const val MIN_VALUE = 0.15f
    // Szarosc (czern, biel, popiol) nie daje zadnego akcentu
    private const val MIN_SATURATION = 0.16f
    // Docelowa jasnosc: kolor musi byc czytelny na #000000
    private const val TARGET_VALUE = 0.72f

    fun extractVibrantColorArgb(pixels: IntArray): Int? {
        var bestArgb: Int? = null
        var bestScore = 0f
        for (pixel in pixels) {
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < MIN_ALPHA) continue
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            val maxChannel = max(red, max(green, blue))
            if (maxChannel == 0) continue
            val value = maxChannel / 255f
            if (value < MIN_VALUE) continue
            val minChannel = min(red, min(green, blue))
            val saturation = (maxChannel - minChannel) / maxChannel.toFloat()
            if (saturation < MIN_SATURATION) continue
            // Nasycenie wazy najwiecej, jasnosc tylko podbija wynik - akcent ma byc zywy, nie blady
            val score = saturation * (0.35f + 0.65f * value)
            if (score > bestScore) {
                bestScore = score
                bestArgb = boostForBlackBackground(red, green, blue, maxChannel)
            }
        }
        return bestArgb
    }

    fun extractFromBitmap(bitmap: Bitmap): Int? {
        val scaled = try {
            Bitmap.createScaledBitmap(bitmap, SAMPLE_SIZE, SAMPLE_SIZE, false)
        } catch (e: IllegalArgumentException) {
            return null
        } catch (e: IllegalStateException) {
            return null
        }
        return try {
            val pixels = IntArray(SAMPLE_SIZE * SAMPLE_SIZE)
            scaled.getPixels(pixels, 0, SAMPLE_SIZE, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE)
            extractVibrantColorArgb(pixels)
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: IllegalStateException) {
            null
        } finally {
            // createScaledBitmap zwraca ten sam obiekt, gdy rozmiar juz pasuje - nie recyclujemy cudzego
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    // Skaluje kanaly rowno w gore, zachowujac barwe i nasycenie, az kolor bedzie czytelny na czerni
    private fun boostForBlackBackground(red: Int, green: Int, blue: Int, maxChannel: Int): Int {
        val value = maxChannel / 255f
        val scale = if (value < TARGET_VALUE) TARGET_VALUE / value else 1f
        val boostedRed = (red * scale).roundToInt().coerceIn(0, 255)
        val boostedGreen = (green * scale).roundToInt().coerceIn(0, 255)
        val boostedBlue = (blue * scale).roundToInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or (boostedRed shl 16) or (boostedGreen shl 8) or boostedBlue
    }
}