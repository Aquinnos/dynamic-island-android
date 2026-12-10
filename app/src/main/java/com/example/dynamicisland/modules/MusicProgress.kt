package com.example.dynamicisland.modules

// Czyste funkcje postepu utworu - zero zaleznosci od Androida, dzieki czemu testy JVM
// nie potrzebuja Robolectrica, a UI dostaje te sama matematyke co odtwarzacz.

private const val MS_PER_SECOND = 1_000L
private const val MS_PER_MINUTE = 60L * MS_PER_SECOND
private const val MS_PER_HOUR = 60L * MS_PER_MINUTE

// Pozycja odtwarzania "teraz": PlaybackState podaje pozycje tylko w chwili lastPositionUpdateTime,
// wiec miedzy eventami doliczamy uplyw czasu razy predkosc (1.5x, 2x...).
// Zawsze przycieta do 0..durationMs, zeby pasek nigdy nie wyszedl za utwor.
fun interpolatePositionMs(
    positionMs: Long,
    positionUpdatedAtMs: Long,
    nowElapsedMs: Long,
    playbackSpeed: Float,
    isPlaying: Boolean,
    durationMs: Long,
): Long {
    val base = positionMs.coerceAtLeast(0L)
    val projected = if (isPlaying && positionUpdatedAtMs > 0L) {
        val elapsedMs = (nowElapsedMs - positionUpdatedAtMs).coerceAtLeast(0L)
        val speed = playbackSpeed.coerceAtLeast(0f)
        base + (elapsedMs.toDouble() * speed).toLong()
    } else {
        base
    }
    return if (durationMs > 0L) {
        projected.coerceIn(0L, durationMs)
    } else {
        projected.coerceAtLeast(0L)
    }
}

// "0:05", "1:24", "1:02:10" - godziny pojawiaja sie tylko od 60 minut
fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / MS_PER_SECOND
    val hours = totalSeconds / (MS_PER_HOUR / MS_PER_SECOND)
    val minutes = (totalSeconds % (MS_PER_HOUR / MS_PER_SECOND)) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}"
    } else {
        "$minutes:${seconds.twoDigits()}"
    }
}

// "-2:10"; nigdy nie wychodzi na plus ani ponizej "-0:00"
fun formatRemainingTime(positionMs: Long, durationMs: Long): String {
    val duration = durationMs.coerceAtLeast(0L)
    val remaining = (duration - positionMs.coerceAtLeast(0L)).coerceIn(0L, duration)
    return "-${formatTime(remaining)}"
}

private fun Long.twoDigits(): String = if (this < 10L) "0$this" else toString()