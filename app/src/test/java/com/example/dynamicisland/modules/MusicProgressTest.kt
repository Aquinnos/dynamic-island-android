package com.example.dynamicisland.modules

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicProgressTest {

    @Test
    fun `playing position advances with elapsed time`() {
        val position = interpolatePositionMs(
            positionMs = 1_000L,
            positionUpdatedAtMs = 5_000L,
            nowElapsedMs = 7_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 10_000L,
        )

        assertEquals(3_000L, position)
    }

    @Test
    fun `paused position never advances`() {
        val position = interpolatePositionMs(
            positionMs = 1_000L,
            positionUpdatedAtMs = 5_000L,
            nowElapsedMs = 9_000L,
            playbackSpeed = 1f,
            isPlaying = false,
            durationMs = 10_000L,
        )

        assertEquals(1_000L, position)
    }

    @Test
    fun `playback speed 1_5x advances faster`() {
        val position = interpolatePositionMs(
            positionMs = 1_000L,
            positionUpdatedAtMs = 5_000L,
            nowElapsedMs = 7_000L,
            playbackSpeed = 1.5f,
            isPlaying = true,
            durationMs = 10_000L,
        )

        assertEquals(4_000L, position)
    }

    @Test
    fun `position never passes the track duration`() {
        val position = interpolatePositionMs(
            positionMs = 9_000L,
            positionUpdatedAtMs = 5_000L,
            nowElapsedMs = 8_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 10_000L,
        )

        assertEquals(10_000L, position)
    }

    @Test
    fun `position is clamped to zero for negative input`() {
        val position = interpolatePositionMs(
            positionMs = -2_000L,
            positionUpdatedAtMs = 0L,
            nowElapsedMs = 8_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 10_000L,
        )

        assertEquals(0L, position)
    }

    @Test
    fun `unknown duration only keeps the position non negative`() {
        val position = interpolatePositionMs(
            positionMs = 1_000L,
            positionUpdatedAtMs = 5_000L,
            nowElapsedMs = 7_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 0L,
        )

        assertEquals(3_000L, position)
    }

    @Test
    fun `missing update timestamp disables interpolation`() {
        val position = interpolatePositionMs(
            positionMs = 4_200L,
            positionUpdatedAtMs = 0L,
            nowElapsedMs = 60_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 214_000L,
        )

        assertEquals(4_200L, position)
    }

    @Test
    fun `clock going backwards does not move the position`() {
        val position = interpolatePositionMs(
            positionMs = 4_200L,
            positionUpdatedAtMs = 9_000L,
            nowElapsedMs = 8_000L,
            playbackSpeed = 1f,
            isPlaying = true,
            durationMs = 214_000L,
        )

        assertEquals(4_200L, position)
    }

    @Test
    fun `paused position above duration is clamped`() {
        val position = interpolatePositionMs(
            positionMs = 500_000L,
            positionUpdatedAtMs = 0L,
            nowElapsedMs = 1_000L,
            playbackSpeed = 1f,
            isPlaying = false,
            durationMs = 214_000L,
        )

        assertEquals(214_000L, position)
    }

    @Test
    fun `time formats minutes and seconds`() {
        assertEquals("0:00", formatTime(0L))
        assertEquals("0:05", formatTime(5_000L))
        assertEquals("1:24", formatTime(84_000L))
        assertEquals("0:59", formatTime(59_999L))
    }

    @Test
    fun `time adds hours only above one hour`() {
        assertEquals("59:59", formatTime(3_599_000L))
        assertEquals("1:02:10", formatTime(3_730_000L))
    }

    @Test
    fun `negative time clamps to zero`() {
        assertEquals("0:00", formatTime(-5_000L))
    }

    @Test
    fun `remaining time is counted down with a minus sign`() {
        assertEquals("-2:10", formatRemainingTime(positionMs = 50_000L, durationMs = 180_000L))
        assertEquals("-0:05", formatRemainingTime(positionMs = 175_000L, durationMs = 180_000L))
    }

    @Test
    fun `remaining time never goes positive`() {
        assertEquals("-0:00", formatRemainingTime(positionMs = 200_000L, durationMs = 180_000L))
        assertEquals("-0:00", formatRemainingTime(positionMs = 0L, durationMs = 0L))
    }

    @Test
    fun `remaining time for unknown position keeps the full duration`() {
        assertEquals("-3:00", formatRemainingTime(positionMs = -10_000L, durationMs = 180_000L))
    }
}