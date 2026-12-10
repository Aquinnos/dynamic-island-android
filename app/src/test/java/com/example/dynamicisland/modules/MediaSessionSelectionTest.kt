package com.example.dynamicisland.modules

import org.junit.Assert.assertEquals
import org.junit.Test

// Regresja: wyspa gubila start muzyki, gdy pierwsza sesja z listy nie byla ta grajaca
class MediaSessionSelectionTest {

    private fun snapshot(isPlaying: Boolean = false, hasTitle: Boolean = false) =
        SessionSnapshot(isPlaying = isPlaying, hasTitle = hasTitle)

    @Test
    fun `playing session wins over a stale one listed first`() {
        val sessions = listOf(
            snapshot(isPlaying = false, hasTitle = false),
            snapshot(isPlaying = false, hasTitle = true),
            snapshot(isPlaying = true, hasTitle = true),
        )

        assertEquals(2, pickSessionIndex(sessions))
    }

    @Test
    fun `playing session wins regardless of position`() {
        val sessions = listOf(
            snapshot(isPlaying = true, hasTitle = true),
            snapshot(isPlaying = true, hasTitle = true),
        )

        assertEquals(0, pickSessionIndex(sessions))
    }

    @Test
    fun `paused session with metadata wins over an empty system session`() {
        val sessions = listOf(
            snapshot(isPlaying = false, hasTitle = false),
            snapshot(isPlaying = false, hasTitle = true),
        )

        assertEquals(1, pickSessionIndex(sessions))
    }

    @Test
    fun `first session is used when nothing is playing and nothing has metadata`() {
        val sessions = listOf(
            snapshot(),
            snapshot(),
        )

        assertEquals(0, pickSessionIndex(sessions))
    }

    @Test
    fun `no sessions means no selection`() {
        assertEquals(-1, pickSessionIndex(emptyList()))
    }
}