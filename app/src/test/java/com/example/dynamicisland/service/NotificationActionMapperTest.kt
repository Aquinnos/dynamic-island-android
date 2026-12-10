package com.example.dynamicisland.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationActionMapperTest {

    private fun action(
        title: CharSequence?,
        hasIntent: Boolean = true,
        hasRemoteInput: Boolean = false,
    ) = RawNotificationAction(
        title = title,
        hasIntent = hasIntent,
        hasRemoteInput = hasRemoteInput,
    )

    @Test
    fun `blank titles are skipped`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action(null),
                action(""),
                action("   "),
                action("Mark as read"),
            ),
        )

        assertEquals(listOf(3), selected)
    }

    @Test
    fun `actions without an intent are skipped`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Mark as read", hasIntent = false),
                action("Archive"),
            ),
        )

        assertEquals(listOf(1), selected)
    }

    @Test
    fun `remote input actions are skipped`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Reply", hasRemoteInput = true),
                action("Archive"),
            ),
        )

        assertEquals(listOf(1), selected)
    }

    @Test
    fun `duplicate titles are deduplicated case insensitively and trimmed`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Archive"),
                action("  archive  "),
                action("ARCHIVE"),
                action("Delete"),
            ),
        )

        assertEquals(listOf(0, 3), selected)
    }

    @Test
    fun `selection is capped at the default of three actions`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Mark as read"),
                action("Archive"),
                action("Delete"),
                action("Snooze"),
            ),
        )

        assertEquals(listOf(0, 1, 2), selected)
    }

    @Test
    fun `selection respects a custom cap`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Mark as read"),
                action("Archive"),
                action("Delete"),
            ),
            maxCount = 2,
        )

        assertEquals(listOf(0, 1), selected)
    }

    @Test
    fun `a non positive cap selects nothing`() {
        val actions = listOf(action("Mark as read"), action("Archive"))

        assertEquals(emptyList<Int>(), selectNotificationActionIndices(actions, maxCount = 0))
        assertEquals(emptyList<Int>(), selectNotificationActionIndices(actions, maxCount = -1))
    }

    @Test
    fun `selected indices keep the original action order`() {
        val selected = selectNotificationActionIndices(
            listOf(
                action("Archive"),
                action("Reply", hasRemoteInput = true),
                action("Mark as read"),
                action("Delete"),
            ),
        )

        assertEquals(listOf(0, 2, 3), selected)
        assertTrue(selected.zipWithNext().all { (left, right) -> left < right })
    }

    @Test
    fun `no actions selects nothing`() {
        assertEquals(emptyList<Int>(), selectNotificationActionIndices(emptyList()))
    }
}