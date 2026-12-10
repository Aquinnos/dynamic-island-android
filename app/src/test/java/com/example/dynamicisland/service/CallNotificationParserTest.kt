package com.example.dynamicisland.service

import android.app.Notification
import com.example.dynamicisland.state.CallState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNotificationParserTest {

    @Test
    fun `category call is a call notification`() {
        assertTrue(isCallNotification(category = Notification.CATEGORY_CALL, template = null))
    }

    @Test
    fun `call style template is a call notification`() {
        assertTrue(
            isCallNotification(
                category = null,
                template = "android.app.Notification\$CallStyle",
            ),
        )
    }

    @Test
    fun `regular notification is not a call notification`() {
        assertFalse(
            isCallNotification(
                category = Notification.CATEGORY_MESSAGE,
                template = "android.app.Notification\$BigTextStyle",
            ),
        )
        assertFalse(isCallNotification(category = null, template = null))
    }

    @Test
    fun `english answer and decline actions are classified`() {
        val indices = classifyCallActions(listOf("Decline", "Answer"))

        assertEquals(1, indices.answerIndex)
        assertEquals(0, indices.declineIndex)
    }

    @Test
    fun `polish answer and decline actions are classified`() {
        val indices = classifyCallActions(listOf("Odrzuć", "Odbierz"))

        assertEquals(1, indices.answerIndex)
        assertEquals(0, indices.declineIndex)
    }

    @Test
    fun `hang up action is a decline without an answer`() {
        val indices = classifyCallActions(listOf("Hang up"))

        assertNull(indices.answerIndex)
        assertEquals(0, indices.declineIndex)
    }

    @Test
    fun `polish hang up action is a decline`() {
        val indices = classifyCallActions(listOf("Zakończ"))

        assertNull(indices.answerIndex)
        assertEquals(0, indices.declineIndex)
    }

    @Test
    fun `short end keyword does not match inside a longer word`() {
        val indices = classifyCallActions(listOf("Weekend plans"))

        assertNull(indices.answerIndex)
        assertNull(indices.declineIndex)
    }

    @Test
    fun `end call action is a decline`() {
        val indices = classifyCallActions(listOf("Answer", "End call"))

        assertEquals(0, indices.answerIndex)
        assertEquals(1, indices.declineIndex)
    }

    @Test
    fun `unknown actions are ignored`() {
        val indices = classifyCallActions(listOf("Remind me", "Message"))

        assertNull(indices.answerIndex)
        assertNull(indices.declineIndex)
    }

    @Test
    fun `empty actions produce no indices`() {
        val indices = classifyCallActions(emptyList())

        assertNull(indices.answerIndex)
        assertNull(indices.declineIndex)
    }

    @Test
    fun `answer action makes the call incoming`() {
        assertEquals(
            CallState.INCOMING,
            determineCallState(hasAnswerAction = true, usesChronometer = true, isOngoing = true),
        )
    }

    @Test
    fun `chronometer without answer action means ongoing`() {
        assertEquals(
            CallState.ONGOING,
            determineCallState(hasAnswerAction = false, usesChronometer = true, isOngoing = false),
        )
    }

    @Test
    fun `ongoing flag without answer action means ongoing`() {
        assertEquals(
            CallState.ONGOING,
            determineCallState(hasAnswerAction = false, usesChronometer = false, isOngoing = true),
        )
    }

    @Test
    fun `call without answer action or clocks stays incoming`() {
        assertEquals(
            CallState.INCOMING,
            determineCallState(hasAnswerAction = false, usesChronometer = false, isOngoing = false),
        )
    }

    @Test
    fun `short duration is formatted with seconds`() {
        assertEquals("00:05", formatCallDuration(5_000))
    }

    @Test
    fun `minute duration is formatted with zero padded minutes`() {
        assertEquals("01:24", formatCallDuration(84_000))
    }

    @Test
    fun `long duration grows to hours`() {
        assertEquals("1:02:10", formatCallDuration(3_730_000))
    }

    @Test
    fun `negative duration clamps to zero`() {
        assertEquals("00:00", formatCallDuration(-1_000))
    }

    @Test
    fun `zero duration is formatted as zero`() {
        assertEquals("00:00", formatCallDuration(0))
    }
}