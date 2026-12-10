package com.example.dynamicisland.ui.island

import androidx.compose.ui.unit.dp
import com.example.dynamicisland.service.CutoutBounds
import com.example.dynamicisland.state.IslandMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandSizesTest {

    private val density = 2f
    private val cutout = CutoutBounds(widthPx = 100, heightPx = 60, centerX = 50, top = 0)

    @Test
    fun `diameter is smaller cutout dimension`() {
        assertEquals(60, IslandSizes.diameterPx(cutout, density))
    }

    @Test
    fun `diameter falls back to 36 dp without a cutout`() {
        assertEquals((36 * density).toInt(), IslandSizes.diameterPx(null, density))
    }

    @Test
    fun `hidden content is a circle scaled by width scale`() {
        assertEquals(60 to 60, IslandSizes.contentPx(IslandMode.HIDDEN, 60, 1f, density))
        assertEquals(90 to 60, IslandSizes.contentPx(IslandMode.HIDDEN, 60, 1.5f, density))
    }

    @Test
    fun `compact content adds side slots around the cutout`() {
        val plain = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density)
        val text = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, notification = true)

        assertEquals(228 to 60, plain)
        // Powiadomienie potrzebuje szerszego pola na marquee z nazwa apki
        assertEquals(260 to 60, text)
        assertTrue(text.first > plain.first)
    }

    @Test
    fun `battery compact content uses the wider battery slot`() {
        val battery = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, battery = true)

        // 60 px srednicy + 2 * (64 dp + 6 dp) przy density 2 = 340 px
        assertEquals(340 to 60, battery)
        assertEquals(IslandSizes.CompactBatterySide, IslandSizes.compactSideDp(battery = true))
    }

    @Test
    fun `battery slot is wider than the notification slot`() {
        assertTrue(
            IslandSizes.compactSideDp(battery = true) > IslandSizes.compactSideDp(notification = true),
        )
    }

    @Test
    fun `ringer compact content uses the ringer slot`() {
        val ringer = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, ringer = true)

        // Etykieta "Vibrate" + ikona wymagaja pola tak szerokiego jak baner baterii
        assertEquals(340 to 60, ringer)
        assertEquals(IslandSizes.CompactRingerSide, IslandSizes.compactSideDp(ringer = true))
    }

    @Test
    fun `ringer slot outranks battery and notification slots`() {
        assertTrue(
            IslandSizes.compactSideDp(ringer = true) >= IslandSizes.compactSideDp(battery = true),
        )
        assertTrue(
            IslandSizes.compactSideDp(ringer = true) > IslandSizes.compactSideDp(notification = true),
        )
    }

    @Test
    fun `bluetooth compact content uses the wider bluetooth slot`() {
        val bluetooth = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, bluetooth = true)

        // 60 px srednicy + 2 * (68 dp + 6 dp) przy density 2 = 356 px
        assertEquals(356 to 60, bluetooth)
        assertEquals(IslandSizes.CompactBluetoothSide, IslandSizes.compactSideDp(bluetooth = true))
    }

    @Test
    fun `bluetooth slot is wider than the battery slot`() {
        assertTrue(
            IslandSizes.compactSideDp(bluetooth = true) > IslandSizes.compactSideDp(battery = true),
        )
    }

    @Test
    fun `compact side falls back to the plain slot`() {
        assertEquals(IslandSizes.CompactSide, IslandSizes.compactSideDp())
        assertEquals(IslandSizes.CompactTextSide, IslandSizes.compactSideDp(notification = true))
    }

    @Test
    fun `call compact content uses the call slot`() {
        val call = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, call = true)

        // 60 px srednicy + 2 * (68 dp + 6 dp) przy density 2 = 356 px
        assertEquals(356 to 60, call)
        assertEquals(IslandSizes.CompactCallSide, IslandSizes.compactSideDp(call = true))
    }

    @Test
    fun `expanded call banner is a short ios capsule`() {
        assertEquals(96.dp, IslandSizes.expandedHeightDp(call = true))
        assertEquals(IslandSizes.ExpandedCallHeight, IslandSizes.expandedHeightDp(call = true))
        assertTrue(IslandSizes.expandedHeightDp(call = true) < IslandSizes.expandedHeightDp())
        assertEquals(IslandSizes.ExpandedHeight, IslandSizes.expandedHeightDp())
    }

    @Test
    fun `call banner uses the thicker ios corner radius`() {
        assertEquals(42.dp, IslandSizes.expandedRadiusDp(call = true))
        assertEquals(IslandSizes.ExpandedRadius, IslandSizes.expandedRadiusDp())
        assertTrue(IslandSizes.expandedRadiusDp(call = true) > IslandSizes.expandedRadiusDp())
    }

    @Test
    fun `the visual window keeps the full expanded height for calls`() {
        // Okno wizualne liczy sie zawsze z ExpandedHeight - krotszy baner rozmowy
        // nie moze zmieniac powierzchni okna.
        val expanded = IslandSizes.contentPx(IslandMode.EXPANDED, 60, 1f, density, call = true, screenWidthPx = 1080)

        assertEquals(840 to 408, expanded)
    }

    @Test
    fun `call slot is wide enough for the live duration`() {
        assertTrue(
            IslandSizes.compactSideDp(call = true) > IslandSizes.compactSideDp(notification = true),
        )
        // Aktywna rozmowa jest nadrzedna, wiec jej szerokosc wygrywa z kazdym banerem
        assertEquals(
            IslandSizes.CompactCallSide,
            IslandSizes.compactSideDp(call = true, ringer = true, bluetooth = true, battery = true),
        )
    }

    @Test
    fun `timer compact content uses the timer slot`() {
        val timer = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, timer = true)

        // 60 px srednicy + 2 * (68 dp + 6 dp) przy density 2 = 356 px
        assertEquals(356 to 60, timer)
        assertEquals(IslandSizes.CompactTimerSide, IslandSizes.compactSideDp(timer = true))
    }

    @Test
    fun `navigation compact content uses the navigation slot`() {
        val navigation = IslandSizes.contentPx(IslandMode.COMPACT, 60, 1f, density, navigation = true)

        // 60 px srednicy + 2 * (72 dp + 6 dp) przy density 2 = 372 px
        assertEquals(372 to 60, navigation)
        assertEquals(IslandSizes.CompactNavigationSide, IslandSizes.compactSideDp(navigation = true))
        assertTrue(IslandSizes.CompactNavigationSide > IslandSizes.CompactTimerSide)
    }

    @Test
    fun `timer and navigation expanded capsules are short ios cards`() {
        assertEquals(96.dp, IslandSizes.expandedHeightDp(timer = true))
        assertEquals(104.dp, IslandSizes.expandedHeightDp(navigation = true))
        assertTrue(IslandSizes.expandedHeightDp(timer = true) < IslandSizes.expandedHeightDp())
        assertTrue(IslandSizes.expandedHeightDp(navigation = true) < IslandSizes.expandedHeightDp())
        assertEquals(42.dp, IslandSizes.expandedRadiusDp(timer = true))
        assertEquals(42.dp, IslandSizes.expandedRadiusDp(navigation = true))
    }

    @Test
    fun `the visual window stays fixed for live activity capsules`() {
        val timer = IslandSizes.contentPx(
            IslandMode.EXPANDED,
            60,
            1f,
            density,
            timer = true,
            screenWidthPx = 1080,
        )
        val navigation = IslandSizes.contentPx(
            IslandMode.EXPANDED,
            60,
            1f,
            density,
            navigation = true,
            screenWidthPx = 1080,
        )

        assertEquals(840 to 408, timer)
        assertEquals(840 to 408, navigation)
        assertEquals(408, (IslandSizes.ExpandedHeight.value * density).toInt())
    }

    @Test
    fun `call slot still outranks the live activity slots`() {
        assertEquals(
            IslandSizes.CompactCallSide,
            IslandSizes.compactSideDp(call = true, timer = true, navigation = true),
        )
    }

    @Test
    fun `expanded content is nearly the screen width`() {
        val expanded = IslandSizes.contentPx(
            IslandMode.EXPANDED,
            60,
            1f,
            density,
            screenWidthPx = 1080,
        )

        // 420 dp clamp na szerokosc, 204 dp wysokosci
        assertEquals(840 to 408, expanded)
    }

    @Test
    fun `expanded width follows the screen on narrow displays`() {
        assertEquals(652, IslandSizes.expandedWidthPx(700, density))
    }

    @Test
    fun `expanded width is capped on wide displays`() {
        assertEquals(840, IslandSizes.expandedWidthPx(1400, density))
    }

    @Test
    fun `expanded width in dp keeps screen margins`() {
        assertEquals(336.dp, IslandSizes.expandedWidthDp(360.dp))
        assertEquals(IslandSizes.ExpandedMaxWidth, IslandSizes.expandedWidthDp(500.dp))
    }

    @Test
    fun `split touch bounds cover main pill, gap and bubble`() {
        val bounds = IslandSizes.splitTouchBoundsPx(mainWidthPx = 228, diameterPx = 60, density = 2f)

        // 8 dp odstepu przy density 2 = 16 px
        assertEquals(228 + 16 + 60, bounds.totalWidthPx)
        assertEquals((16 + 60) / 2, bounds.centerOffsetXPx)
        assertEquals(228, bounds.splitBoundaryPx)
    }

    @Test
    fun `split touch center keeps the main pill on the cutout center`() {
        val mainWidth = 228
        val diameter = 60
        val bounds = IslandSizes.splitTouchBoundsPx(mainWidth, diameter, 2f)

        // Prostokat jest przesuniety w prawo o polowe (odstep + babelek), wiec jego srodek
        // wypada dokladnie w polowie szerokosci pigulki - pigulka zostaje na centerX.
        assertEquals(bounds.totalWidthPx / 2, mainWidth / 2 + bounds.centerOffsetXPx)
        // Lokalne x > boundary to juz babelek: jego lewa krawedz lezy o odstep dalej,
        // a babelek konczy sie dokladnie na prawej krawedzi prostokata dotyku.
        val bubbleLeft = bounds.splitBoundaryPx + 16
        assertEquals(mainWidth + 16, bubbleLeft)
        assertEquals(bounds.totalWidthPx - diameter, bubbleLeft)
    }

    @Test
    fun `expanded notification is a short card with and without actions`() {
        assertEquals(136.dp, IslandSizes.expandedHeightDp(notification = true))
        assertEquals(
            176.dp,
            IslandSizes.expandedHeightDp(notification = true, notificationActions = true),
        )
        // Obie wersje mieszcza sie w stalym oknie wizualnym i zostawiaja miejsce na tap pod karta.
        assertTrue(IslandSizes.expandedHeightDp(notification = true) < IslandSizes.ExpandedHeight)
        assertTrue(
            IslandSizes.expandedHeightDp(notification = true, notificationActions = true) <=
                IslandSizes.ExpandedHeight,
        )
        assertEquals(
            IslandSizes.ExpandedNotificationHeight,
            IslandSizes.expandedHeightDp(notification = true),
        )
        assertEquals(
            IslandSizes.ExpandedNotificationWithActionsHeight,
            IslandSizes.expandedHeightDp(notification = true, notificationActions = true),
        )
        assertEquals(28.dp, IslandSizes.ExpandedRadius)
    }

    @Test
    fun `the visual window stays fixed for notification cards`() {
        val window = IslandSizes.contentPx(
            IslandMode.EXPANDED,
            60,
            1f,
            density,
            notification = true,
            screenWidthPx = 1080,
        )

        // Okno wizualne liczy sie zawsze z ExpandedHeight - krotsza karta powiadomienia
        // (z akcjami lub bez) nie zmienia powierzchni okna.
        assertEquals(840 to 408, window)
        assertEquals(408, (IslandSizes.ExpandedHeight.value * density).toInt())
        assertTrue(IslandSizes.expandedHeightDp(notification = true) < IslandSizes.ExpandedHeight)
        assertTrue(
            IslandSizes.expandedHeightDp(notification = true, notificationActions = true) <
                IslandSizes.ExpandedHeight,
        )
    }
}