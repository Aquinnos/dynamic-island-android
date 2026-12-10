package com.example.dynamicisland.ui.island

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dynamicisland.R
import com.example.dynamicisland.modules.formatRemainingTime
import com.example.dynamicisland.modules.formatTime
import com.example.dynamicisland.modules.interpolatePositionMs
import com.example.dynamicisland.service.computeTimerDisplayMs
import com.example.dynamicisland.service.formatCallDuration
import com.example.dynamicisland.service.formatTimerDuration
import com.example.dynamicisland.state.CallState
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandUiState
import com.example.dynamicisland.state.NotificationAction
import com.example.dynamicisland.state.RingerState
import kotlinx.coroutines.delay
import kotlin.math.abs

private val DotSize = 10.dp
private val CompactArtSize = 26.dp
private val ExpandedArtSize = 56.dp
private val CompactBatteryRingSize = 20.dp
private val ExpandedBatteryRingSize = 56.dp
private val TransportButtonSize = 48.dp
private val TransportIconSize = 30.dp
private val AudioOutputButtonSize = 40.dp
private val SeekBarTouchHeight = 24.dp
private val SeekBarTrackHeight = 4.dp
private val SeekBarActiveTrackHeight = 6.dp
private val MusicCorners = RoundedCornerShape(12.dp)
private val MusicColor = Color(0xFF1DB954)
private val FlashlightColor = Color(0xFFFFD60A)
private val NotificationColor = Color(0xFF0A84FF)
private val BatteryGreen = Color(0xFF30D158)
private val BatteryAmber = Color(0xFFFF9F0A)
private val BatteryRed = Color(0xFFFF453A)
private val BatteryChargingColor = BatteryGreen
private val BatteryLowColor = BatteryRed
// Akcent sluchawek: iOS-owe miekkie niebieskie, zeby baner nie zlewaj sie z powiadomieniami
private val BluetoothAccentColor = Color(0xFF0A84FF)
// iOS: cichy = czerwien, wibracja = bursztyn, dzwonek = biel
private val RingerSilentColor = Color(0xFFFF453A)
private val RingerVibrateColor = Color(0xFFFF9F0A)
private val RingerNormalColor = Color.White
private val BatteryTrackColor = Color.White.copy(alpha = 0.18f)
private val MutedTextColor = Color(0xFF9E9E9E)
private val InactiveTickColor = Color.White.copy(alpha = 0.22f)
// iOS: zielony przycisk Odbierz, czerwony Odrzuc/Zakoncz
private val CallGreen = Color(0xFF30D158)
private val CallRed = Color(0xFFFF453A)
private val CallAvatarBackground = Color(0xFF2A2A2A)
private val CompactCallIconSize = 16.dp
// Badge "Incoming" musi zmiescic sie z ikona w 68 dp, wiec ikona i tekst sa ciut mniejsze
private val CompactCallBadgeIconSize = 14.dp
private val CompactCallBadgeFontSize = 8.sp
private val CallAvatarSize = 48.dp
private val CallActionButtonSize = 48.dp
private val CallActionIconSize = 22.dp
// Live activities: iOS-owy pomarancz timera i zielen nawigacji
private val TimerColor = Color(0xFFFF9F0A)
private val NavigationColor = Color(0xFF30D158)
private val TimerStopButtonColor = Color(0xFF2C2C2E)
private val TimerActionButtonSize = 46.dp
private val TimerActionIconSize = 22.dp
private val NavigationBadgeSize = 48.dp
private val NavigationBadgeColor = NavigationColor.copy(alpha = 0.20f)
// Rozwinięta karta powiadomienia: ikona apki, cicha etykieta i kapsulkowe akcje w stylu iOS
private val NotificationIconSize = 36.dp
private val NotificationIconShape = RoundedCornerShape(10.dp)
private val NotificationDismissSize = 32.dp
private val NotificationActionHeight = 34.dp
private val NotificationBodyColor = Color(0xFFD0D0D0)
private val NotificationDismissBackground = Color.White.copy(alpha = 0.14f)
private val NotificationActionBackground = Color.White.copy(alpha = 0.16f)

// Co ile odswiezamy pozycje utworu; 500 ms to kompromis miedzy plynnoscia a zuzyciem baterii
private const val PROGRESS_TICK_MS = 500L
// Licznik rozmowy wystarczy raz na sekunde - tak samo pokazuje go dialer
private const val CALL_TICK_MS = 1_000L
// Timer na wyspie tyka dwa razy na sekunde, jak na iOS, zeby nie wygladal na zamrozony
private const val TIMER_TICK_MS = 500L
// Po seeku trzymamy pasek tam, gdzie uzytkownik go upuscil, dopoki odtwarzacz nie odpowie
private const val SEEK_CONFIRM_TIMEOUT_MS = 2_000L

@Composable
fun CompactContent(state: IslandUiState, cutoutDiameter: Dp) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val primary = state.primary
        val isNotification = primary is IslandEvent.Notification
        val isBattery = primary is IslandEvent.Battery
        val isRinger = primary is IslandEvent.RingerMode
        val isBluetooth = primary is IslandEvent.Bluetooth
        val isCall = primary is IslandEvent.Call
        val isTimer = primary is IslandEvent.Timer
        val isNavigation = primary is IslandEvent.Navigation
        val side = IslandSizes.compactSideDp(
            notification = isNotification,
            battery = isBattery,
            ringer = isRinger,
            bluetooth = isBluetooth,
            call = isCall,
            timer = isTimer,
            navigation = isNavigation,
        )
        Box(
            modifier = Modifier.width(side),
            // Ikona dzwonka i badge sluchawek siedza przy zewnetrznej krawedzi, z dala od aparatu;
            // licznik rozmowy, timer i nawigacja tez uciekaja do krawedzi.
            contentAlignment = if (isNotification || isRinger || isBluetooth || isCall || isTimer || isNavigation) {
                Alignment.CenterStart
            } else {
                Alignment.Center
            },
        ) {
            when {
                primary is IslandEvent.Music -> MusicArt(primary.albumArt, CompactArtSize)
                primary is IslandEvent.Notification -> MusicArt(primary.icon, CompactArtSize, Modifier.padding(start = 6.dp))
                primary is IslandEvent.Call -> CallCompactLeft(primary, Modifier.padding(start = 6.dp))
                primary is IslandEvent.Timer -> Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = TimerColor,
                    modifier = Modifier.padding(start = 6.dp).size(CompactArtSize),
                )
                primary is IslandEvent.Navigation -> NavigationCompactIcon(
                    navigation = primary,
                    modifier = Modifier.padding(start = 6.dp),
                )
                primary is IslandEvent.Flashlight -> Icon(
                    imageVector = Icons.Filled.FlashlightOn,
                    contentDescription = null,
                    tint = FlashlightColor,
                    modifier = Modifier.size(CompactArtSize),
                )
                primary is IslandEvent.Battery -> BatteryCompactLabel(primary)
                primary is IslandEvent.RingerMode -> RingerBell(
                    state = primary.state,
                    size = CompactArtSize,
                    modifier = Modifier.padding(start = 6.dp),
                    withAccent = true,
                )
                primary is IslandEvent.Bluetooth -> BluetoothBadge(
                    size = CompactArtSize,
                    modifier = Modifier.padding(start = 6.dp),
                )
                primary != null -> EventDot(primary)
            }
        }
        Spacer(modifier = Modifier.width(cutoutDiameter + IslandSizes.CutoutGap * 2))
        // Drugi modul ma teraz wlasny babelek, wiec prawa strona zawsze pokazuje pelny
        // wskaznik glownego zdarzenia (wizualizer / ON / marquee z nazwa apki).
        Box(
            modifier = Modifier.width(side),
            // Etykieta trybu dzwonka i wskaznik sluchawek tez uciekaja od aparatu, do zewnetrznej krawedzi
            contentAlignment = when {
                isNotification -> Alignment.CenterStart
                isRinger -> Alignment.CenterEnd
                isBluetooth -> Alignment.CenterEnd
                isCall -> Alignment.CenterEnd
                isTimer -> Alignment.CenterEnd
                isNavigation -> Alignment.CenterEnd
                else -> Alignment.Center
            },
        ) {
            when {
                primary is IslandEvent.Music -> MusicVisualizer(primary.isPlaying, primary.accent)
                primary is IslandEvent.Call -> CallCompactRight(primary, Modifier.padding(end = 6.dp))
                primary is IslandEvent.Timer -> Text(
                    text = rememberTimerDuration(primary),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = TimerColor,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp),
                )
                primary is IslandEvent.Navigation -> Text(
                    text = primary.distance ?: primary.instruction,
                    style = MaterialTheme.typography.labelSmall,
                    color = NavigationColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 6.dp),
                )
                primary is IslandEvent.Flashlight -> Text(
                    text = stringResource(R.string.island_flashlight_indicator),
                    style = MaterialTheme.typography.labelSmall,
                    color = FlashlightColor,
                )
                primary is IslandEvent.Notification -> MarqueeText(
                    text = primary.appName,
                    color = NotificationColor,
                    modifier = Modifier.padding(end = 6.dp),
                )
                primary is IslandEvent.Battery -> BatteryCompactIndicator(primary)
                primary is IslandEvent.RingerMode -> Text(
                    text = stringResource(primary.state.labelRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = primary.state.ringerColor,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 6.dp),
                )
                primary is IslandEvent.Bluetooth -> BluetoothCompactIndicator(primary)
                else -> Spacer(modifier = Modifier.size(DotSize))
            }
        }
    }
}

// Lewe pole pigulki rozmowy: zielona sluchawka + zywy licznik (albo badge "Incoming")
@Composable
private fun CallCompactLeft(call: IslandEvent.Call, modifier: Modifier = Modifier) {
    // Trwajaca rozmowa ma wiecej miejsca na licznik, wiec ikona wraca do pelnego rozmiaru
    val incoming = call.callState != CallState.ONGOING
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (incoming) 2.dp else 4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            tint = CallGreen,
            modifier = Modifier.size(if (incoming) CompactCallBadgeIconSize else CompactCallIconSize),
        )
        if (incoming) {
            Text(
                text = stringResource(R.string.island_call_incoming_badge),
                // Mniejsza czcionka bez letterSpacing, zeby slowo zmiescilo sie obok sluchawki
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = CompactCallBadgeFontSize,
                    letterSpacing = 0.sp,
                ),
                color = CallGreen,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
            )
        } else {
            Text(
                text = rememberCallDuration(call.startedAtMs),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = CallGreen,
                maxLines = 1,
            )
        }
    }
}

// Prawe pole pigulki rozmowy: zywy wizualizer dla trwajacej rozmowy, pulsowanie dla przychodzacej
@Composable
private fun CallCompactRight(call: IslandEvent.Call, modifier: Modifier = Modifier) {
    if (call.callState == CallState.ONGOING) {
        MusicVisualizer(playing = true, color = CallGreen, modifier = modifier)
    } else {
        CallPulse(modifier)
    }
}

@Composable
private fun CallPulse(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "callPulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "callPulseAlpha",
    )
    Box(
        modifier = modifier
            .size(CompactCallIconSize + 6.dp)
            .graphicsLayer { alpha = pulseAlpha }
            .background(CallGreen.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            tint = CallGreen,
            modifier = Modifier.size(CompactCallIconSize * 0.75f),
        )
    }
}

// Zywy licznik rozmowy: odswiezany co sekunde zegarem systemowym, wiec przezywa
// rekompozycje i nie gubi czasu, gdy karta jest zwijana i rozwijana.
@Composable
private fun rememberCallDuration(startedAtMs: Long?): String {
    var nowMs by remember(startedAtMs) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMs) {
        if (startedAtMs == null) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(CALL_TICK_MS)
        }
    }
    return formatCallDuration(startedAtMs?.let { nowMs - it } ?: 0L)
}

// Zywy licznik timera: odswiezany co 500 ms zegarem systemowym, zeby przezywal
// rekompozycje i nie gubil czasu, gdy karta jest zwijana i rozwijana. Pauza
// zatrzymuje tykanie, a wyswietlany czas bierze sie z zamrozonej wartosci.
@Composable
private fun rememberTimerDuration(timer: IslandEvent.Timer): String {
    var nowMs by remember(timer.targetOrBaseTimeMs, timer.isPaused) {
        mutableStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(
        timer.targetOrBaseTimeMs,
        timer.isCountDown,
        timer.isPaused,
        timer.remainingMsWhenPaused,
    ) {
        if (timer.isPaused) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(TIMER_TICK_MS)
        }
    }
    return formatTimerDuration(
        computeTimerDisplayMs(
            targetOrBaseTimeMs = timer.targetOrBaseTimeMs,
            isCountDown = timer.isCountDown,
            isPaused = timer.isPaused,
            remainingMsWhenPaused = timer.remainingMsWhenPaused,
            nowMs = nowMs,
        ),
    )
}

// Ikona manewru z powiadomienia nawigacji; bez niej zielona strzalka w prawo.
@Composable
private fun NavigationCompactIcon(
    navigation: IslandEvent.Navigation,
    modifier: Modifier = Modifier,
) {
    val icon = navigation.maneuverIcon
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = modifier.size(CompactArtSize).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Icon(
            imageVector = Icons.Filled.TurnRight,
            contentDescription = null,
            tint = NavigationColor,
            modifier = modifier.size(CompactArtSize),
        )
    }
}

// Zawartosc odczepionego babelka (Split Pill): okragle album art albo ikona modulu
@Composable
fun SecondaryBubbleContent(event: IslandEvent, bubbleSize: Dp) {
    val artSize = bubbleSize * 0.72f
    val iconSize = bubbleSize * 0.5f
    when (event) {
        is IslandEvent.Music -> {
            val art = event.albumArt
            if (art != null) {
                Image(
                    bitmap = art,
                    contentDescription = null,
                    modifier = Modifier.size(artSize).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = event.accent,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        is IslandEvent.Flashlight -> Icon(
            imageVector = Icons.Filled.FlashlightOn,
            contentDescription = null,
            tint = FlashlightColor,
            modifier = Modifier.size(iconSize),
        )
        is IslandEvent.RingerMode -> RingerBell(
            state = event.state,
            size = iconSize,
        )
        is IslandEvent.Notification -> {
            val icon = event.icon
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = null,
                    modifier = Modifier.size(artSize).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = NotificationColor,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        is IslandEvent.Battery -> BatteryRing(
            battery = event,
            diameter = iconSize,
            strokeWidth = iconSize * 0.14f,
            showBolt = true,
        )
        is IslandEvent.Bluetooth -> Icon(
            imageVector = Icons.Filled.Headphones,
            contentDescription = null,
            tint = BluetoothAccentColor,
            modifier = Modifier.size(iconSize),
        )
        is IslandEvent.Call -> Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = null,
            tint = CallGreen,
            modifier = Modifier.size(iconSize),
        )
        is IslandEvent.Timer -> Icon(
            imageVector = Icons.Filled.Timer,
            contentDescription = null,
            tint = TimerColor,
            modifier = Modifier.size(iconSize),
        )
        is IslandEvent.Navigation -> Icon(
            imageVector = Icons.Filled.Navigation,
            contentDescription = null,
            tint = NavigationColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

// Nazwa apki dluzsza niz pole przewija sie tak, by odslaniac slowo od lewej do prawej.
// Canvas zamiast Text: Text z overflow=Clip przycina glify do wlasnej szerokosci,
// wiec przesuniecie offsetem nie odslania ogona slowa
@Composable
private fun MarqueeText(text: String, color: Color, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelSmall.copy(color = color)
    val measurer = rememberTextMeasurer()
    val layout = remember(text, style) {
        measurer.measure(text, style = style, maxLines = 1, softWrap = false)
    }
    val density = LocalDensity.current
    val viewportDp = IslandSizes.CompactTextSide - 6.dp
    val overflowPx = (layout.size.width - with(density) { viewportDp.toPx() }).coerceAtLeast(0f)
    // Nieskonczona animacja startuje tylko gdy tekst naprawde nie miesci sie w polu
    val fraction = if (overflowPx > 0f) {
        val transition = rememberInfiniteTransition(label = "marquee")
        val offset by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, delayMillis = 800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "marqueeOffset",
        )
        offset
    } else {
        0f
    }
    Canvas(
        modifier = modifier
            .width(viewportDp)
            .height(with(density) { layout.size.height.toDp() })
            .clipToBounds(),
    ) {
        drawText(layout, topLeft = Offset(-overflowPx * fraction, 0f))
    }
}

@Composable
private fun EventDot(event: IslandEvent) {
    Box(
        modifier = Modifier
            .size(DotSize)
            .background(event.accentColor, CircleShape),
    )
}

// Lewe pole pigulki: krotka etykieta stanu ("Charging" / "Low").
@Composable
private fun BatteryCompactLabel(battery: IslandEvent.Battery) {
    Text(
        text = stringResource(
            if (battery.isCharging) R.string.island_battery_charging else R.string.island_battery_low,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = battery.batteryColor,
        maxLines = 1,
    )
}

// Prawe pole pigulki: procent + animowany pierscien.
@Composable
private fun BatteryCompactIndicator(battery: IslandEvent.Battery) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.island_battery_percent, battery.level),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color.White,
            maxLines = 1,
        )
        BatteryRing(
            battery = battery,
            diameter = CompactBatteryRingSize,
            strokeWidth = 2.5.dp,
            showBolt = true,
        )
    }
}

// Pierscien postepu baterii: ciemny tor + kolorowy luk animowany do poziomu naladowania.
// W srodku delikatna kropka, a przy ladowaniu mala błyskawica.
@Composable
private fun BatteryRing(
    battery: IslandEvent.Battery,
    diameter: Dp,
    strokeWidth: Dp,
    showBolt: Boolean,
    modifier: Modifier = Modifier,
) {
    val color = battery.batteryColor
    AnimatedProgressRing(
        fraction = battery.level.coerceIn(0, 100) / 100f,
        color = color,
        diameter = diameter,
        strokeWidth = strokeWidth,
        modifier = modifier,
    ) { stroke ->
        if (showBolt && battery.isCharging) {
            drawBatteryBolt(color, size.center, size.minDimension * 0.18f)
        } else {
            // Kropka w srodku pierscienia zamiast ikony - czytelna nawet przy 20 dp
            drawCircle(color = color, radius = stroke * 0.55f, center = size.center)
        }
    }
}

// Wspolny styl pierscienia (bateria i sluchawki): tor + animowany luk + dekoracja srodka.
// Animatable startuje od zera, wiec pierwsze pojawienie sie to plynne "naladowanie" luku.
@Composable
private fun AnimatedProgressRing(
    fraction: Float,
    color: Color,
    diameter: Dp,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
    drawCenter: DrawScope.(strokePx: Float) -> Unit = { stroke ->
        drawCircle(color = color, radius = stroke * 0.55f, center = size.center)
    },
) {
    val target = fraction.coerceIn(0f, 1f)
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(target) {
        sweep.animateTo(target, animationSpec = tween(durationMillis = 600))
    }
    Canvas(modifier = modifier.size(diameter)) {
        val stroke = strokeWidth.toPx()
        val inset = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = BatteryTrackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke),
        )
        if (sweep.value > 0f) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * sweep.value,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        drawCenter(stroke)
    }
}

// Kolor baterii sluchawek w stylu iOS: zielen, bursztyn, czerwien
private fun bluetoothBatteryColor(percent: Int): Color = when {
    percent >= 50 -> BatteryGreen
    percent >= 21 -> BatteryAmber
    else -> BatteryRed
}

@Composable
private fun BluetoothBadge(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(BluetoothAccentColor.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Headphones,
            contentDescription = null,
            tint = BluetoothAccentColor,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

// Prawe pole pigulki sluchawek: procent + animowany pierscien albo krotkie "Connected".
@Composable
private fun BluetoothCompactIndicator(event: IslandEvent.Bluetooth) {
    val percent = event.batteryPercent
    if (percent == null) {
        Text(
            text = stringResource(R.string.island_bluetooth_connected),
            style = MaterialTheme.typography.labelSmall,
            color = BluetoothAccentColor,
            maxLines = 1,
            modifier = Modifier.padding(end = 6.dp),
        )
        return
    }
    Row(
        modifier = Modifier.padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.island_battery_percent, percent),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = Color.White,
            maxLines = 1,
        )
        AnimatedProgressRing(
            fraction = percent / 100f,
            color = bluetoothBatteryColor(percent),
            diameter = CompactBatteryRingSize,
            strokeWidth = 2.5.dp,
        )
    }
}

private fun DrawScope.drawBatteryBolt(
    color: Color,
    center: Offset,
    halfWidth: Float,
) {
    val w = halfWidth
    val h = halfWidth * 2.2f
    val path = Path().apply {
        moveTo(center.x + w * 0.25f, center.y - h / 2f)
        lineTo(center.x - w * 0.55f, center.y + h * 0.1f)
        lineTo(center.x - w * 0.05f, center.y + h * 0.1f)
        lineTo(center.x - w * 0.25f, center.y + h / 2f)
        lineTo(center.x + w * 0.55f, center.y - h * 0.1f)
        lineTo(center.x + w * 0.05f, center.y - h * 0.1f)
        close()
    }
    drawPath(path, color)
}

// Rozwiniety baner baterii: duzy pierscien z procentem i etykieta stanu.
@Composable
private fun BatteryExpanded(event: IslandEvent.Battery) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BatteryRing(
            battery = event,
            diameter = ExpandedBatteryRingSize,
            strokeWidth = 5.dp,
            showBolt = true,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.island_battery_percent, event.level),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        Text(
            text = stringResource(
                if (event.isCharging) R.string.island_battery_charging else R.string.island_battery_low_title,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = event.batteryColor,
        )
    }
}

// iOS-style bell shake: krotka, tlumiona oscylacja przy kazdej zmianie trybu
private val RingerShakeAngles = listOf(-18f, 15f, -10f, 6f, 0f)

@Composable
private fun RingerBell(
    state: RingerState,
    size: Dp,
    modifier: Modifier = Modifier,
    withAccent: Boolean = false,
) {
    // Animatable zamiast animateFloatAsState: kolejne klatki maja byc sekwencja,
    // a nie jednym przejsciem do wartosci docelowej.
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(state) {
        for (angle in RingerShakeAngles) {
            rotation.animateTo(
                targetValue = angle,
                animationSpec = tween(durationMillis = 70, easing = LinearEasing),
            )
        }
    }
    val accentShape = if (withAccent) {
        Modifier.background(state.ringerColor.copy(alpha = 0.16f), CircleShape)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = rotation.value }
            .then(accentShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = state.ringerIcon,
            contentDescription = null,
            tint = state.ringerColor,
            // W kolku ikona musi byc mniejsza, zeby akcent byl widoczny dookola
            modifier = Modifier.size(size * if (withAccent) 0.62f else 0.8f),
        )
    }
}

// Rozwiniety baner trybu dzwonka: duzy dzwonek + lokalna nazwa trybu.
@Composable
private fun RingerExpanded(event: IslandEvent.RingerMode) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RingerBell(
            state = event.state,
            size = ExpandedBatteryRingSize,
            withAccent = true,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(event.state.labelRes),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        Text(
            text = stringResource(R.string.island_ringer_label),
            style = MaterialTheme.typography.bodySmall,
            color = event.state.ringerColor,
        )
    }
}

// Rozwiniety baner sluchawek w stylu AirPods: duzy badge, nazwa urzadzenia
// i pierscien baterii z procentem po prawej.
@Composable
private fun BluetoothExpanded(event: IslandEvent.Bluetooth) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BluetoothBadge(size = ExpandedBatteryRingSize)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.deviceName,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.island_bluetooth_connected),
                style = MaterialTheme.typography.bodySmall,
                color = BluetoothAccentColor,
            )
        }
        val percent = event.batteryPercent
        if (percent != null) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedProgressRing(
                    fraction = percent / 100f,
                    color = bluetoothBatteryColor(percent),
                    diameter = ExpandedBatteryRingSize,
                    strokeWidth = 5.dp,
                )
                Text(
                    text = stringResource(R.string.island_battery_percent, percent),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White,
                )
            }
        }
    }
}

// Rozwiniety baner rozmowy w stylu iOS: jeden poziomy rzad - awatar, dzwoniacy z licznikiem
// i okragle przyciski Odrzuc/Odbierz po prawej. Karta ma tylko 96 dp, wiec zero pustki.
@Composable
private fun CallExpanded(
    call: IslandEvent.Call,
    onCallAnswer: () -> Unit,
    onCallDecline: () -> Unit,
    onCallOpen: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.island_call_open)) { onCallOpen() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CallAvatar(call = call, size = CallAvatarSize)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.callerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CallStatus(call)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Realne powiadomienie pokazuje tylko te akcje, ktore naprawde dostarczylo,
            // zeby czerwony przycisk nie udawal rozlaczenia.
            if (call.isSimulated || call.declineOrHangupIntent != null) {
                CallActionButton(
                    color = CallRed,
                    icon = Icons.Filled.CallEnd,
                    contentDescription = stringResource(
                        if (call.callState == CallState.INCOMING) {
                            R.string.island_call_decline
                        } else {
                            R.string.island_call_hang_up
                        },
                    ),
                    onClick = onCallDecline,
                )
            }
            if (call.callState == CallState.INCOMING && (call.isSimulated || call.answerIntent != null)) {
                CallActionButton(
                    color = CallGreen,
                    icon = Icons.Filled.Call,
                    contentDescription = stringResource(R.string.island_call_answer),
                    onClick = onCallAnswer,
                )
            }
        }
    }
}

@Composable
private fun CallStatus(call: IslandEvent.Call) {
    if (call.callState == CallState.ONGOING) {
        Text(
            text = rememberCallDuration(call.startedAtMs),
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = CallGreen,
            maxLines = 1,
        )
        return
    }
    // Jedna linia jak na iOS: podtytul aplikacji, a bez niego lokalne "Incoming call"
    val subtitle = call.subtitle?.takeIf { it.isNotBlank() }
    Text(
        text = subtitle ?: stringResource(R.string.island_call_incoming),
        style = MaterialTheme.typography.bodySmall,
        color = if (subtitle == null) CallGreen else MutedTextColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

// Awatar rozmowcy: zdjecie z powiadomienia, inicjal imienia albo cicha ikona osoby
@Composable
private fun CallAvatar(call: IslandEvent.Call, size: Dp) {
    val avatar = call.avatar
    if (avatar != null) {
        Image(
            bitmap = avatar,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
        return
    }
    val initial = call.callerName.trim().firstOrNull()?.uppercaseChar()?.toString()
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(CallAvatarBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (initial != null) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(size * 0.5f),
            )
        }
    }
}

@Composable
private fun CallActionButton(
    color: Color,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    // Box pilnuje okraglego tla i przyciecia rwania, a etykieta siedzi na wezle
    // klikalnym (IconButton), zeby TalkBack czytal przycisk, a nie sama ikone.
    Box(
        modifier = Modifier
            .size(CallActionButtonSize)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .semantics { this.contentDescription = contentDescription },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(CallActionIconSize),
            )
        }
    }
}

// Kapsulka timera w stylu iOS: po lewej okragle Pauza/Wznow i Stop, po prawej
// etykieta oraz duzy, zywy monospace z odliczaniem.
@Composable
private fun TimerExpanded(
    timer: IslandEvent.Timer,
    onPauseResume: () -> Unit,
    onStop: () -> Unit,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Realne powiadomienie pokazuje tylko akcje, ktore naprawde dostarczylo.
            if (timer.isSimulated || timer.pauseResumeIntent != null) {
                TimerActionButton(
                    color = TimerColor,
                    icon = if (timer.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(
                        if (timer.isPaused) R.string.island_timer_resume else R.string.island_timer_pause,
                    ),
                    onClick = onPauseResume,
                )
            }
            if (timer.isSimulated || timer.stopIntent != null) {
                TimerActionButton(
                    color = TimerStopButtonColor,
                    icon = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.island_timer_stop),
                    onClick = onStop,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClickLabel = stringResource(R.string.island_timer_open)) { onOpen() },
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = timer.label,
                style = MaterialTheme.typography.bodySmall,
                color = MutedTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = rememberTimerDuration(timer),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                ),
                color = TimerColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TimerActionButton(
    color: Color,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(TimerActionButtonSize)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .semantics { this.contentDescription = contentDescription },
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(TimerActionIconSize),
            )
        }
    }
}

// Kapsulka nawigacji w stylu iOS: ikona manewru w ciemnozielonym kolku, a po prawej
// pogrubiony dystans, instrukcja w 1-2 liniach i wyciszona ETA.
@Composable
private fun NavigationExpanded(
    navigation: IslandEvent.Navigation,
    onOpen: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClickLabel = stringResource(R.string.island_navigation_open)) { onOpen() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(NavigationBadgeSize)
                .clip(CircleShape)
                .background(NavigationBadgeColor),
            contentAlignment = Alignment.Center,
        ) {
            val maneuver = navigation.maneuverIcon
            if (maneuver != null) {
                Image(
                    bitmap = maneuver,
                    contentDescription = null,
                    modifier = Modifier.size(NavigationBadgeSize * 0.62f).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Navigation,
                    contentDescription = null,
                    tint = NavigationColor,
                    modifier = Modifier.size(NavigationBadgeSize * 0.58f),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = navigation.distance ?: navigation.instruction,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = NavigationColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (navigation.distance != null) {
                Text(
                    text = navigation.instruction,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            navigation.eta?.takeIf { it.isNotBlank() }?.let { eta ->
                Text(
                    text = eta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// Rozwinięta karta powiadomienia w stylu iOS: ikona apki i tytul, cicha tresc,
// okragly X oraz do trzech kapsulkowych akcji. Naglowek i tresc otwieraja powiadomienie.
@Composable
private fun NotificationExpanded(
    event: IslandEvent.Notification,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onAction: (NotificationAction) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.island_notification_open)) { onOpen() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            NotificationAppIcon(event.icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.appName,
                    style = MaterialTheme.typography.labelSmall,
                    color = NotificationColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NotificationDismissButton(onDismiss)
        }
        Text(
            text = event.text,
            style = MaterialTheme.typography.bodySmall,
            color = NotificationBodyColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.island_notification_open)) { onOpen() },
        )
        if (event.actions.isNotEmpty()) {
            // Spacer wypycha akcje na dol karty, zeby 1-3 kapsulki nie skakaly pod tekstem.
            Spacer(modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                event.actions.forEach { action ->
                    NotificationActionButton(
                        action = action,
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(action) },
                    )
                }
            }
        }
    }
}

// Ikona aplikacji z powiadomienia; bez niej niebieski badge z dzwonkiem.
@Composable
private fun NotificationAppIcon(icon: ImageBitmap?) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier.size(NotificationIconSize).clip(NotificationIconShape),
            contentScale = ContentScale.Crop,
        )
        return
    }
    Box(
        modifier = Modifier
            .size(NotificationIconSize)
            .clip(NotificationIconShape)
            .background(NotificationColor.copy(alpha = 0.20f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Notifications,
            contentDescription = null,
            tint = NotificationColor,
            modifier = Modifier.size(NotificationIconSize * 0.55f),
        )
    }
}

@Composable
private fun NotificationDismissButton(onClick: () -> Unit) {
    val label = stringResource(R.string.island_notification_dismiss)
    Box(
        modifier = Modifier
            .size(NotificationDismissSize)
            .clip(CircleShape)
            .background(NotificationDismissBackground),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = label },
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

// Kapsulka akcji: rowne udzialy szerokosci dla 1-3 przyciskow i przyciecie dlugiego tytulu.
@Composable
private fun NotificationActionButton(
    action: NotificationAction,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(NotificationActionHeight)
            .clip(RoundedCornerShape(50))
            .background(NotificationActionBackground)
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = action.title,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExpandedContent(
    state: IslandUiState,
    onFlashlightOff: () -> Unit,
    onNotificationOpen: (IslandEvent.Notification) -> Unit,
    onNotificationDismiss: (IslandEvent.Notification) -> Unit,
    onNotificationAction: (IslandEvent.Notification, NotificationAction) -> Unit,
    onAudioOutputClick: () -> Unit,
    onCallAnswer: () -> Unit,
    onCallDecline: () -> Unit,
    onCallOpen: () -> Unit,
    onTimerPauseResume: () -> Unit,
    onTimerStop: () -> Unit,
    onTimerOpen: () -> Unit,
    onNavigationOpen: () -> Unit,
) {
    val event = state.primary ?: return
    val isCall = event is IslandEvent.Call
    val isNotification = event is IslandEvent.Notification
    // Rozmowa, live activity i powiadomienie to niskie kapsuly, wiec maja ciasniejszy oddech.
    val isCapsule = isCall ||
        event is IslandEvent.Timer ||
        event is IslandEvent.Navigation ||
        isNotification
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(enabled = isNotification) {
                if (event is IslandEvent.Notification) onNotificationOpen(event)
            }
            .padding(
                horizontal = if (isCapsule) 16.dp else 20.dp,
                vertical = if (isCapsule) 12.dp else 18.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isCall) {
            CallExpanded(event, onCallAnswer, onCallDecline, onCallOpen)
        } else if (event is IslandEvent.Timer) {
            TimerExpanded(event, onTimerPauseResume, onTimerStop, onTimerOpen)
        } else if (event is IslandEvent.Navigation) {
            NavigationExpanded(event, onNavigationOpen)
        } else if (event is IslandEvent.Music) {
            MusicExpanded(event, onAudioOutputClick)
        } else if (event is IslandEvent.Notification) {
            NotificationExpanded(
                event = event,
                onOpen = { onNotificationOpen(event) },
                onDismiss = { onNotificationDismiss(event) },
                onAction = { action -> onNotificationAction(event, action) },
            )
        } else if (event is IslandEvent.Battery) {
            BatteryExpanded(event)
        } else if (event is IslandEvent.RingerMode) {
            RingerExpanded(event)
        } else if (event is IslandEvent.Bluetooth) {
            BluetoothExpanded(event)
        } else {
            Text(
                text = event.displayLabel(),
                style = MaterialTheme.typography.labelMedium,
                color = event.accentColor,
            )
            Text(
                text = event.displayTitle(),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            event.displaySubtitle()?.let { subtitle ->
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB0B0B0),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (event is IslandEvent.Flashlight) {
                Button(onClick = onFlashlightOff) {
                    Text(text = stringResource(R.string.island_flashlight_off_button))
                }
            }
        }
    }
}

@Composable
private fun MusicArt(
    art: ImageBitmap?,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(8.dp),
) {
    if (art != null) {
        Image(
            bitmap = art,
            contentDescription = null,
            modifier = modifier.size(size).clip(shape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(modifier = modifier.size(size).clip(shape).background(Color(0xFF2A2A2A)))
    }
}

// Karta muzyki 1:1 z iOS: okladka + tytul + wizualizer, pasek postepu i transport z wyjsciem audio
@Composable
private fun MusicExpanded(event: IslandEvent.Music, onAudioOutputClick: () -> Unit) {
    val controls = event.controls
    val accent = event.accent
    val durationMs = event.durationMs

    var nowElapsedMs by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    var dragFraction by remember(event.title, event.artist) { mutableStateOf<Float?>(null) }
    var pendingSeekMs by remember(event.title, event.artist) { mutableStateOf<Long?>(null) }

    val dragging = dragFraction != null
    // Timer chodzi tylko gdy utwor gra i nikt nie przeciaga paska - pauza i drag nie pala CPU
    LaunchedEffect(event.isPlaying, durationMs, dragging) {
        if (!event.isPlaying || durationMs <= 0L || dragging) return@LaunchedEffect
        while (true) {
            nowElapsedMs = SystemClock.elapsedRealtime()
            delay(PROGRESS_TICK_MS)
        }
    }
    LaunchedEffect(pendingSeekMs) {
        val target = pendingSeekMs ?: return@LaunchedEffect
        delay(SEEK_CONFIRM_TIMEOUT_MS)
        if (pendingSeekMs == target) pendingSeekMs = null
    }

    val positionMs = dragFraction?.let { (it * durationMs).toLong() }
        ?: pendingSeekMs
        ?: interpolatePositionMs(
            positionMs = event.positionMs,
            positionUpdatedAtMs = event.positionUpdatedAtMs,
            nowElapsedMs = nowElapsedMs,
            playbackSpeed = event.playbackSpeed,
            isPlaying = event.isPlaying,
            durationMs = durationMs,
        )
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MusicArt(
                art = event.albumArt,
                size = ExpandedArtSize,
                modifier = Modifier.clickable(enabled = controls != null) { controls?.openSession() },
                shape = MusicCorners,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = event.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB0B0B0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MusicVisualizer(
                playing = event.isPlaying,
                color = accent,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        // Bez znanej dlugosci utworu chowamy caly srodek: zero "0:00 / -0:00" i martwego paska
        if (durationMs > 0L) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = formatTime(positionMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = MutedTextColor,
                    ),
                    maxLines = 1,
                )
                IosSeekBar(
                    fraction = fraction,
                    accent = accent,
                    enabled = controls != null,
                    onSeek = { dragFraction = it },
                    onSeekCommit = { targetFraction ->
                        dragFraction = null
                        val targetMs = (targetFraction * durationMs).toLong()
                        pendingSeekMs = targetMs
                        controls?.seekTo(targetMs)
                    },
                    onSeekCancel = {
                        dragFraction = null
                        pendingSeekMs = null
                    },
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatRemainingTime(positionMs, durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = MutedTextColor,
                    ),
                    maxLines = 1,
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(TransportButtonSize)) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                IconButton(
                    onClick = { controls?.previous() },
                    enabled = controls != null,
                    modifier = Modifier.size(TransportButtonSize),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.island_music_previous),
                        tint = transportTint(controls != null),
                        modifier = Modifier.size(TransportIconSize),
                    )
                }
                IconButton(
                    onClick = { controls?.playPause() },
                    enabled = controls != null,
                    modifier = Modifier.size(TransportButtonSize),
                ) {
                    Icon(
                        imageVector = if (event.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.island_music_play_pause),
                        tint = transportTint(controls != null),
                        modifier = Modifier.size(TransportIconSize),
                    )
                }
                IconButton(
                    onClick = { controls?.next() },
                    enabled = controls != null,
                    modifier = Modifier.size(TransportButtonSize),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.island_music_next),
                        tint = transportTint(controls != null),
                        modifier = Modifier.size(TransportIconSize),
                    )
                }
            }
            IconButton(
                onClick = onAudioOutputClick,
                modifier = Modifier.align(Alignment.CenterEnd).size(AudioOutputButtonSize),
            ) {
                Icon(
                    imageVector = Icons.Filled.SpeakerGroup,
                    contentDescription = stringResource(R.string.island_music_audio_output),
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun transportTint(enabled: Boolean): Color =
    if (enabled) Color.White else Color.White.copy(alpha = 0.38f)

// Cienki pasek iOS: tap albo przeciagniecie przewija utwor.
// Gest poziomy jest konsumowany, wiec nie koliduje ze swipe-up zwijajacym wyspe;
// gest pionowy oddajemy karcie bez konsumpcji.
@Composable
private fun IosSeekBar(
    fraction: Float,
    accent: Color,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    onSeekCommit: (Float) -> Unit,
    onSeekCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    val trackHeight by animateDpAsState(
        targetValue = if (dragging) SeekBarActiveTrackHeight else SeekBarTrackHeight,
        animationSpec = tween(120),
        label = "seekTrackHeight",
    )
    val knobAlpha by animateFloatAsState(
        targetValue = if (dragging) 1f else 0f,
        animationSpec = tween(120),
        label = "seekKnobAlpha",
    )
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(SeekBarTouchHeight)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    var target = (down.position.x / width).coerceIn(0f, 1f)
                    var cancelled = false
                    dragging = true
                    onSeek(target)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        // Wyraznie pionowy ruch: oddajemy gest, zeby swipe-up mogl zwijac wyspe
                        if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                            cancelled = true
                            break
                        }
                        if (abs(dx) > viewConfiguration.touchSlop * 0.5f) {
                            change.consume()
                            target = (change.position.x / width).coerceIn(0f, 1f)
                            onSeek(target)
                        }
                    }
                    dragging = false
                    if (cancelled) onSeekCancel() else onSeekCommit(target)
                }
            },
    ) {
        val trackHeightPx = trackHeight.toPx()
        val centerY = size.height / 2f
        val corner = CornerRadius(trackHeightPx / 2f)
        val top = centerY - trackHeightPx / 2f
        drawRoundRect(
            color = InactiveTickColor,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeightPx),
            cornerRadius = corner,
        )
        val filledWidth = size.width * fraction.coerceIn(0f, 1f)
        if (filledWidth > 0f) {
            drawRoundRect(
                color = accent,
                topLeft = Offset(0f, top),
                size = Size(filledWidth, trackHeightPx),
                cornerRadius = corner,
            )
        }
        if (knobAlpha > 0f) {
            drawCircle(
                color = Color.White,
                radius = 4.dp.toPx() * knobAlpha,
                center = Offset(filledWidth, centerY),
            )
        }
    }
}

private val IslandEvent.accentColor: Color
    get() = when (this) {
        is IslandEvent.Music -> accent
        is IslandEvent.Flashlight -> FlashlightColor
        is IslandEvent.Notification -> NotificationColor
        is IslandEvent.Battery -> batteryColor
        is IslandEvent.RingerMode -> state.ringerColor
        is IslandEvent.Bluetooth -> accent
        is IslandEvent.Call -> CallGreen
        is IslandEvent.Timer -> TimerColor
        is IslandEvent.Navigation -> NavigationColor
    }

// Ladowanie = zielen iOS, niski poziom = czerwien iOS
private val IslandEvent.Battery.batteryColor: Color
    get() = if (isCharging) BatteryChargingColor else BatteryLowColor

// Bez znanego poziomu baterii akcentem jest miekkie iOS-owe niebieskie
private val IslandEvent.Bluetooth.accent: Color
    get() = batteryPercent?.let { bluetoothBatteryColor(it) } ?: BluetoothAccentColor

private val RingerState.ringerColor: Color
    get() = when (this) {
        RingerState.SILENT -> RingerSilentColor
        RingerState.VIBRATE -> RingerVibrateColor
        RingerState.NORMAL -> RingerNormalColor
    }

private val RingerState.ringerIcon: ImageVector
    get() = when (this) {
        RingerState.SILENT -> Icons.Filled.NotificationsOff
        RingerState.VIBRATE -> Icons.Filled.Vibration
        RingerState.NORMAL -> Icons.Filled.NotificationsActive
    }

private val RingerState.labelRes: Int
    get() = when (this) {
        RingerState.SILENT -> R.string.island_ringer_silent
        RingerState.VIBRATE -> R.string.island_ringer_vibrate
        RingerState.NORMAL -> R.string.island_ringer_normal
    }

// Kolor akcentu z okladki; bez okladki (albo przy szarej grafice) zostaje firmowa zielen
private val IslandEvent.Music.accent: Color
    get() = accentColorArgb?.let { Color(it) } ?: MusicColor

@Composable
private fun IslandEvent.displayLabel(): String = when (this) {
    is IslandEvent.Music -> stringResource(R.string.island_music_label)
    is IslandEvent.Flashlight -> stringResource(R.string.island_flashlight_label)
    is IslandEvent.Notification -> appName
    is IslandEvent.Battery -> stringResource(R.string.island_battery_label)
    is IslandEvent.RingerMode -> stringResource(R.string.island_ringer_label)
    is IslandEvent.Bluetooth -> stringResource(R.string.island_bluetooth_label)
    is IslandEvent.Call -> stringResource(R.string.island_call_label)
    is IslandEvent.Timer -> stringResource(R.string.island_timer_label)
    is IslandEvent.Navigation -> stringResource(R.string.island_navigation_label)
}

@Composable
private fun IslandEvent.displayTitle(): String = when (this) {
    is IslandEvent.Music -> title
    is IslandEvent.Flashlight -> stringResource(R.string.island_flashlight_on)
    is IslandEvent.Notification -> title
    is IslandEvent.Battery -> stringResource(
        if (isCharging) R.string.island_battery_charging else R.string.island_battery_low_title,
    )
    is IslandEvent.RingerMode -> stringResource(state.labelRes)
    is IslandEvent.Bluetooth -> deviceName
    is IslandEvent.Call -> callerName
    is IslandEvent.Timer -> label
    is IslandEvent.Navigation -> instruction
}

private fun IslandEvent.displaySubtitle(): String? = when (this) {
    is IslandEvent.Music -> artist
    is IslandEvent.Flashlight -> null
    is IslandEvent.Notification -> text
    is IslandEvent.Battery -> null
    is IslandEvent.RingerMode -> null
    is IslandEvent.Bluetooth -> null
    is IslandEvent.Call -> subtitle
    is IslandEvent.Timer -> null
    is IslandEvent.Navigation -> eta ?: distance
}