package com.example.dynamicisland.ui.island

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.dynamicisland.service.CutoutBounds
import com.example.dynamicisland.state.IslandMode
import kotlin.math.min
import kotlin.math.roundToInt

object IslandSizes {
    val CompactSide = 36.dp
    val CompactTextSide = 44.dp
    // Baner baterii miesci etykiete stanu oraz procent z pierscieniem
    val CompactBatterySide = 64.dp
    // Baner trybu dzwonka: ikona w akcentowym kolku + etykieta "Vibrate"
    val CompactRingerSide = 64.dp
    // Baner sluchawek: procent + pierscien baterii (albo etykieta "Connected")
    val CompactBluetoothSide = 68.dp
    // Rozmowa: ikona + zywy licznik (albo badge "Incoming") po lewej
    val CompactCallSide = 68.dp
    // Timer: ikona + zywy odliczany czas monospace po prawej
    val CompactTimerSide = 68.dp
    // Nawigacja: ikona manewru + dystans albo instrukcja
    val CompactNavigationSide = 72.dp
    val CutoutGap = 6.dp
    // Odstep miedzy glowna pigulka a odczepionym babelkiem (Split Pill)
    val SplitGap = 8.dp

    // Rozwiniety tryb rozciaga sie prawie na caly ekran, ale nie dotyka krawedzi
    val ExpandedMargin = 12.dp
    val ExpandedMaxWidth = 420.dp
    val ExpandedWidth = 300.dp
    // Trzy rzedy karty muzyki (okladka + pasek postepu + transport) z zapasem na wieksza czcionke
    val ExpandedHeight = 204.dp
    // Rozwiniety baner rozmowy jest niski jak na iOS: awatar i przyciski w jednym rzedzie.
    // Okno wizualne zostaje na ExpandedHeight, wiec zmiana wysokosci karty nie zmienia okna.
    val ExpandedCallHeight = 96.dp
    // Zywe aktywnosci w jednym rzedzie: timer z przyciskami, nawigacja z dwiema liniami tekstu.
    val ExpandedTimerHeight = 96.dp
    val ExpandedNavigationHeight = 104.dp
    // Karta powiadomienia jest nizsza od pelnej karty, zeby tap pod nia zamykal wyspe.
    // Wersja z akcjami jest wyzsza o rzad kapsulek, ale nadal miesci sie w oknie 204 dp.
    val ExpandedNotificationHeight = 136.dp
    val ExpandedNotificationWithActionsHeight = 176.dp
    // Zaokraglenie rozwinietej wyspy; rozmowa i live activity maja grubszy kapsulowy profil iOS
    val ExpandedRadius = 28.dp
    val ExpandedCallRadius = 42.dp
    private val FallbackDiameter = 36.dp

    // Okno dotyku dla dwoch baniek: pigulka pozostaje wysrodkowana na cutout.centerX,
    // a prostokat dotyku obejmuje pigulke, odstep i babelek po prawej.
    data class SplitTouchBounds(
        val totalWidthPx: Int,
        val centerOffsetXPx: Int,
        val splitBoundaryPx: Int,
    )

    fun diameterPx(cutout: CutoutBounds?, density: Float): Int =
        cutout?.let { min(it.widthPx, it.heightPx) }
            ?: (FallbackDiameter.value * density).roundToInt()

    // Szerokosc rozwinietej wyspy: ekran minus marginesy, ale nie wiecej niz ExpandedMaxWidth
    fun expandedWidthDp(screenWidthDp: Dp): Dp =
        minOf(ExpandedMaxWidth, screenWidthDp - ExpandedMargin * 2)

    // Wysokosc karty w EXPANDED. Rozmowa i live activity to niskie kapsuly iOS, reszta
    // modulow dalej korzysta z pelnej karty. Okno wizualne liczy sie zawsze z ExpandedHeight.
    fun expandedHeightDp(
        call: Boolean = false,
        timer: Boolean = false,
        navigation: Boolean = false,
        notification: Boolean = false,
        notificationActions: Boolean = false,
    ): Dp = when {
        call -> ExpandedCallHeight
        timer -> ExpandedTimerHeight
        navigation -> ExpandedNavigationHeight
        notification && notificationActions -> ExpandedNotificationWithActionsHeight
        notification -> ExpandedNotificationHeight
        else -> ExpandedHeight
    }

    fun expandedRadiusDp(
        call: Boolean = false,
        timer: Boolean = false,
        navigation: Boolean = false,
    ): Dp = if (call || timer || navigation) ExpandedCallRadius else ExpandedRadius

    fun expandedWidthPx(screenWidthPx: Int, density: Float): Int =
        min(
            (ExpandedMaxWidth.value * density).roundToInt(),
            screenWidthPx - (ExpandedMargin.value * density * 2).roundToInt(),
        )

    // Geometria okna dotyku w trybie Split Pill.
    // Pigulka [centerX - mainW/2, centerX + mainW/2], babelek
    // [centerX + mainW/2 + gap, centerX + mainW/2 + gap + diameter].
    fun splitTouchBoundsPx(mainWidthPx: Int, diameterPx: Int, density: Float): SplitTouchBounds {
        val gapPx = (SplitGap.value * density).roundToInt()
        return SplitTouchBounds(
            totalWidthPx = mainWidthPx + gapPx + diameterPx,
            centerOffsetXPx = (gapPx + diameterPx) / 2,
            splitBoundaryPx = mainWidthPx,
        )
    }

    // Szerokosc pola po bokach wyciecia w COMPACT. Jedno zrodlo prawdy dla
    // IslandRoot, CompactContent i okna dotyku w serwisie.
    fun compactSideDp(
        notification: Boolean = false,
        battery: Boolean = false,
        ringer: Boolean = false,
        bluetooth: Boolean = false,
        call: Boolean = false,
        timer: Boolean = false,
        navigation: Boolean = false,
    ): Dp = when {
        // Rozmowa jest nadrzedna nad kazdym banerem, wiec jej szerokosc liczy sie pierwsza
        call -> CompactCallSide
        ringer -> CompactRingerSide
        bluetooth -> CompactBluetoothSide
        battery -> CompactBatterySide
        notification -> CompactTextSide
        timer -> CompactTimerSide
        navigation -> CompactNavigationSide
        else -> CompactSide
    }

    fun contentPx(
        mode: IslandMode,
        diameterPx: Int,
        widthScale: Float,
        density: Float,
        notification: Boolean = false,
        battery: Boolean = false,
        ringer: Boolean = false,
        bluetooth: Boolean = false,
        call: Boolean = false,
        timer: Boolean = false,
        navigation: Boolean = false,
        screenWidthPx: Int? = null,
    ): Pair<Int, Int> =
        when (mode) {
            IslandMode.HIDDEN -> (diameterPx * widthScale).roundToInt() to diameterPx
            IslandMode.COMPACT -> {
                val side = compactSideDp(
                    notification = notification,
                    battery = battery,
                    ringer = ringer,
                    bluetooth = bluetooth,
                    call = call,
                    timer = timer,
                    navigation = navigation,
                )
                (diameterPx * widthScale).roundToInt() + ((side + CutoutGap).value * density * 2).roundToInt() to diameterPx
            }
            IslandMode.EXPANDED -> {
                val width = screenWidthPx
                    ?.let { expandedWidthPx(it, density) }
                    ?: (ExpandedWidth.value * density).roundToInt()
                width to (ExpandedHeight.value * density).roundToInt()
            }
        }
}
