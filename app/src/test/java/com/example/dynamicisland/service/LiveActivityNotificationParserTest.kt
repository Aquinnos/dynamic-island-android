package com.example.dynamicisland.service

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveActivityNotificationParserTest {

    // --- Timer / stopwatch detection ---

    @Test
    fun `chronometer in a clock app is a timer notification`() {
        assertTrue(
            isTimerNotification(
                packageName = "com.google.android.deskclock",
                category = null,
                usesChronometer = true,
                isCountDown = false,
            ),
        )
    }

    @Test
    fun `countdown with the alarm category is a timer notification`() {
        assertTrue(
            isTimerNotification(
                packageName = "com.vendor.unknown",
                category = Notification.CATEGORY_ALARM,
                usesChronometer = false,
                isCountDown = true,
            ),
        )
    }

    @Test
    fun `stopwatch category alone is enough for a third party timer app`() {
        assertTrue(
            isTimerNotification(
                packageName = "com.example.custom.clock",
                category = Notification.CATEGORY_STOPWATCH,
                usesChronometer = true,
                isCountDown = false,
            ),
        )
    }

    @Test
    fun `chronometer in an unrelated app is not a timer notification`() {
        assertFalse(
            isTimerNotification(
                packageName = "com.example.player",
                category = Notification.CATEGORY_TRANSPORT,
                usesChronometer = true,
                isCountDown = false,
            ),
        )
    }

    @Test
    fun `plain notification is not a timer notification`() {
        assertFalse(
            isTimerNotification(
                packageName = "com.google.android.deskclock",
                category = null,
                usesChronometer = false,
                isCountDown = false,
            ),
        )
    }

    // --- Timer action classification (EN + PL) ---

    @Test
    fun `english pause and stop actions are classified`() {
        val indices = classifyTimerActions(listOf("Pause", "Stop"))

        assertEquals(0, indices.pauseResumeIndex)
        assertEquals(1, indices.stopIndex)
    }

    @Test
    fun `polish resume and delete actions are classified`() {
        val indices = classifyTimerActions(listOf("Wznów", "Usuń"))

        assertEquals(0, indices.pauseResumeIndex)
        assertEquals(1, indices.stopIndex)
    }

    @Test
    fun `polish pause and cancel actions are classified`() {
        val indices = classifyTimerActions(listOf("Wstrzymaj", "Anuluj"))

        assertEquals(0, indices.pauseResumeIndex)
        assertEquals(1, indices.stopIndex)
    }

    @Test
    fun `action order does not matter`() {
        val indices = classifyTimerActions(listOf("Zatrzymaj", "Start"))

        assertEquals(1, indices.pauseResumeIndex)
        assertEquals(0, indices.stopIndex)
    }

    @Test
    fun `single reset action only marks stop`() {
        val indices = classifyTimerActions(listOf("Reset"))

        assertNull(indices.pauseResumeIndex)
        assertEquals(0, indices.stopIndex)
    }

    @Test
    fun `reset action is not a stop action`() {
        assertTrue(isTimerResetAction("Reset"))
        assertTrue(isTimerResetAction("Wyzeruj"))
        assertFalse(isTimerResetAction("Stop"))
        assertFalse(isTimerResetAction("Zatrzymaj"))
        assertFalse(isTimerResetAction("Anuluj"))
    }

    @Test
    fun `unlabelled actions are ignored`() {
        val indices = classifyTimerActions(listOf("", "  "))

        assertNull(indices.pauseResumeIndex)
        assertNull(indices.stopIndex)
    }

    // --- Live display time ---

    @Test
    fun `countdown shows the remaining time to the target`() {
        val display = computeTimerDisplayMs(
            targetOrBaseTimeMs = 305_000L,
            isCountDown = true,
            isPaused = false,
            remainingMsWhenPaused = null,
            nowMs = 1_000L,
        )

        assertEquals(304_000L, display)
    }

    @Test
    fun `countdown never goes below zero`() {
        val display = computeTimerDisplayMs(
            targetOrBaseTimeMs = 1_000L,
            isCountDown = true,
            isPaused = false,
            remainingMsWhenPaused = null,
            nowMs = 9_000L,
        )

        assertEquals(0L, display)
    }

    @Test
    fun `stopwatch shows the elapsed time since the base`() {
        val display = computeTimerDisplayMs(
            targetOrBaseTimeMs = 1_000L,
            isCountDown = false,
            isPaused = false,
            remainingMsWhenPaused = null,
            nowMs = 33_000L,
        )

        assertEquals(32_000L, display)
    }

    @Test
    fun `paused timer keeps the frozen remaining time`() {
        val display = computeTimerDisplayMs(
            targetOrBaseTimeMs = 999_000L,
            isCountDown = true,
            isPaused = true,
            remainingMsWhenPaused = 42_000L,
            nowMs = 1_000L,
        )

        assertEquals(42_000L, display)
    }

    @Test
    fun `paused timer without a frozen value falls back to the base`() {
        val display = computeTimerDisplayMs(
            targetOrBaseTimeMs = 10_000L,
            isCountDown = false,
            isPaused = true,
            remainingMsWhenPaused = null,
            nowMs = 16_000L,
        )

        assertEquals(6_000L, display)
    }

    // --- Duration formatting ---

    @Test
    fun `timer duration formats minutes and seconds`() {
        assertEquals("04:32", formatTimerDuration(272_000L))
    }

    @Test
    fun `timer duration keeps two digit seconds`() {
        assertEquals("00:09", formatTimerDuration(9_000L))
    }

    @Test
    fun `timer duration adds hours for long timers`() {
        assertEquals("1:05:12", formatTimerDuration(3_912_000L))
    }

    // --- Android 15+ promoted (metric) timers ---

    @Test
    fun `promoted countdown metric in a clock app is a timer notification`() {
        assertTrue(
            isPromotedTimerNotification(
                packageName = "com.google.android.deskclock",
                category = null,
                timer = PromotedTimer(
                    isCountDown = true,
                    zeroElapsedRealtimeMs = 1_407_757_012L,
                    label = "5m timer",
                ),
            ),
        )
    }

    @Test
    fun `promoted metric in a non clock app is not a timer notification`() {
        assertFalse(
            isPromotedTimerNotification(
                packageName = "com.example.delivery",
                category = null,
                timer = PromotedTimer(isCountDown = true, zeroElapsedRealtimeMs = 1_407_757_012L),
            ),
        )
    }

    @Test
    fun `a paused promoted metric in a clock app is still a timer notification`() {
        assertTrue(
            isPromotedTimerNotification(
                packageName = "com.google.android.deskclock",
                category = null,
                timer = PromotedTimer(
                    isCountDown = true,
                    zeroElapsedRealtimeMs = null,
                    pausedRemainingMs = 356_044L,
                    label = "Timer paused",
                ),
            ),
        )
    }

    @Test
    fun `a running timer beats a paused one`() {
        val selected = selectPromotedTimer(
            listOf(
                PromotedTimer(
                    isCountDown = true,
                    zeroElapsedRealtimeMs = null,
                    pausedRemainingMs = 356_044L,
                    label = "Timer paused",
                ),
                PromotedTimer(isCountDown = true, zeroElapsedRealtimeMs = 1_407_900_000L),
            ),
        )

        assertEquals(1_407_900_000L, selected?.zeroElapsedRealtimeMs)
    }

    @Test
    fun `missing metric is not a promoted timer`() {
        assertFalse(
            isPromotedTimerNotification(
                packageName = "com.google.android.deskclock",
                category = null,
                timer = null,
            ),
        )
    }

    @Test
    fun `promoted countdown target converts to the wall clock`() {
        val target = targetWallClockMs(
            zeroElapsedRealtimeMs = 1_407_757_012L,
            nowElapsedMs = 1_407_457_012L,
            nowWallMs = 1_796_918_000_000L,
        )

        // 300 s pozostalo na liczniku, wiec cel w zegarze sciennym to teraz + 300 s
        assertEquals(1_796_918_300_000L, target)
    }

    @Test
    fun `promoted stopwatch base converts to the wall clock in the past`() {
        val base = targetWallClockMs(
            zeroElapsedRealtimeMs = 1_407_457_012L,
            nowElapsedMs = 1_407_757_012L,
            nowWallMs = 1_796_918_000_000L,
        )

        assertEquals(1_796_917_700_000L, base)
        assertEquals(300_000L, 1_796_918_000_000L - base)
    }

    @Test
    fun `several timers pick the one ending soonest`() {
        val selected = selectPromotedTimer(
            listOf(
                PromotedTimer(isCountDown = true, zeroElapsedRealtimeMs = 1_407_900_000L),
                PromotedTimer(isCountDown = true, zeroElapsedRealtimeMs = 1_407_800_000L),
            ),
        )

        assertEquals(1_407_800_000L, selected?.zeroElapsedRealtimeMs)
    }

    @Test
    fun `a stopwatch never wins over a running timer`() {
        val selected = selectPromotedTimer(
            listOf(
                PromotedTimer(isCountDown = false, zeroElapsedRealtimeMs = 1_400_000_000L),
                PromotedTimer(isCountDown = true, zeroElapsedRealtimeMs = 1_407_900_000L),
            ),
        )

        assertEquals(1_407_900_000L, selected?.zeroElapsedRealtimeMs)
        assertTrue(selected?.isCountDown == true)
    }

    @Test
    fun `a lone stopwatch is still selected`() {
        val selected = selectPromotedTimer(
            listOf(PromotedTimer(isCountDown = false, zeroElapsedRealtimeMs = 1_400_000_000L)),
        )

        assertEquals(1_400_000_000L, selected?.zeroElapsedRealtimeMs)
    }

    @Test
    fun `no metrics selects nothing`() {
        assertNull(selectPromotedTimer(emptyList()))
    }

    // --- Navigation detection ---

    @Test
    fun `navigation category is enough for any app`() {
        assertTrue(
            isNavigationNotification(
                packageName = "com.example.custom.nav",
                category = Notification.CATEGORY_NAVIGATION,
                isOngoing = false,
            ),
        )
    }

    @Test
    fun `ongoing maps notification is navigation`() {
        assertTrue(
            isNavigationNotification(
                packageName = "com.google.android.apps.maps",
                category = null,
                isOngoing = true,
            ),
        )
    }

    @Test
    fun `ongoing waze notification is navigation`() {
        assertTrue(
            isNavigationNotification(packageName = "com.waze", category = null, isOngoing = true),
        )
    }

    @Test
    fun `ongoing notification from an unknown app is not navigation`() {
        assertFalse(
            isNavigationNotification(
                packageName = "com.example.chat",
                category = null,
                isOngoing = true,
            ),
        )
    }

    @Test
    fun `known navigation app without an ongoing notification is not navigation`() {
        assertFalse(
            isNavigationNotification(
                packageName = "com.google.android.apps.maps",
                category = null,
                isOngoing = false,
            ),
        )
    }

    // --- Navigation text parsing ---

    @Test
    fun `navigation texts expose instruction distance and eta`() {
        val parsed = parseNavigationTexts(
            title = "Turn right onto Marszałkowska",
            text = "250 m",
            subText = "12 min",
        )

        assertEquals("Turn right onto Marszałkowska", parsed.instruction)
        assertEquals("250 m", parsed.distance)
        assertEquals("12 min", parsed.eta)
    }

    @Test
    fun `distance embedded in the title is separated from the instruction`() {
        val parsed = parseNavigationTexts(
            title = "250 m",
            text = "Turn left onto Main St",
            subText = null,
        )

        assertEquals("Turn left onto Main St", parsed.instruction)
        assertEquals("250 m", parsed.distance)
        assertNull(parsed.eta)
    }

    @Test
    fun `kilometre distance is parsed`() {
        val parsed = parseNavigationTexts(
            title = "1.2 km · Continue on A2",
            text = "",
            subText = null,
        )

        assertEquals("1.2 km", parsed.distance)
        assertEquals("Continue on A2", parsed.instruction)
    }

    @Test
    fun `imperial distance is parsed`() {
        assertEquals(
            "500 ft",
            parseNavigationTexts(title = "Turn right", text = "500 ft", subText = null).distance,
        )
        assertEquals(
            "0.4 mi",
            parseNavigationTexts(title = "Turn right", text = "0.4 mi", subText = null).distance,
        )
    }

    @Test
    fun `navigation without a distance keeps a clean instruction`() {
        val parsed = parseNavigationTexts(
            title = "Turn right",
            text = "Warszawa",
            subText = null,
        )

        assertEquals("Turn right", parsed.instruction)
        assertNull(parsed.distance)
        assertEquals("Warszawa", parsed.eta)
    }

    @Test
    fun `eta falls back to the secondary text line`() {
        val parsed = parseNavigationTexts(
            title = "Turn right",
            text = "12 min · 3.4 km",
            subText = null,
        )

        assertEquals("12 min · 3.4 km", parsed.eta)
        assertEquals("3.4 km", parsed.distance)
    }
}