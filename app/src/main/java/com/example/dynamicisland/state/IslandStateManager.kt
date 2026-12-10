package com.example.dynamicisland.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class IslandMode { HIDDEN, COMPACT, EXPANDED }

// Kolejnosc modulow w pigulce, gdy kilka dziala naraz. Timer i nawigacja sa zywe,
// wiec stoja przed muzyka i latarka; tap na babelku promuje wybrany modul.
enum class IslandSlot { TIMER, NAVIGATION, MUSIC, FLASHLIGHT }

data class IslandUiState(
    val music: IslandEvent.Music? = null,
    val flashlight: Boolean = false,
    val notification: IslandEvent.Notification? = null,
    // Tymczasowy baner baterii (3 s) - ponizej trybu dzwonka i sluchawek, ale nie
    // wypycha aktywnych modulow: muzyka/latarka czekaja w secondary (Split Pill).
    val battery: IslandEvent.Battery? = null,
    // Krotki baner trybu dzwonka (2 s) - najwyzszy priorytet, tez nie wypycha
    // aktywnych modulow: wracaja same po dismissRingerMode.
    val ringerMode: IslandEvent.RingerMode? = null,
    // Baner podlaczenia sluchawek (3.5 s) - tuz pod trybem dzwonka, tez nie wypycha
    // aktywnych modulow: muzyka/latarka czekaja w secondary (Split Pill).
    val bluetooth: IslandEvent.Bluetooth? = null,
    // Rozmowa ma najwyzszy priorytet i nie ma timeoutu: znika dopiero, gdy system
    // usunie powiadomienie o rozmowie. Muzyka/latarka czekaja wtedy w secondary.
    val call: IslandEvent.Call? = null,
    // Zywy timer/stopwatch i nawigacja: trwaja tak dlugo, jak ich powiadomienie.
    val timer: IslandEvent.Timer? = null,
    val navigation: IslandEvent.Navigation? = null,
    val mode: IslandMode = IslandMode.HIDDEN,
    // Swipe w dol chowa pigulke, ale nie gubi aktywnych zdarzen - wracaja po tapnieciu
    val temporarilyHidden: Boolean = false,
    // Wybor uzytkownika (tap na babelek). null = kolejnosc domyslna
    // [timer, navigation, music, flashlight], wiec muzyka zostaje przed latarka jak dotad.
    val preferredSlotOverride: IslandSlot? = null,
) {
    private val flashlightEvent: IslandEvent?
        get() = IslandEvent.Flashlight.takeIf { flashlight }

    // Moduly stale (nie banery) w stalej kolejnosci; pierwszy wpis to glowny bez preferencji.
    private val persistentModules: List<Pair<IslandSlot, IslandEvent>>
        get() = buildList {
            timer?.let { add(IslandSlot.TIMER to it) }
            navigation?.let { add(IslandSlot.NAVIGATION to it) }
            music?.let { add(IslandSlot.MUSIC to it) }
            flashlightEvent?.let { add(IslandSlot.FLASHLIGHT to it) }
        }

    // Banery pokazuja w babelku pierwszy modul z domyslnej kolejnosci (bez promocji),
    // dzieki czemu tap w babelek po powiadomieniu zawsze promuje ten sam modul.
    private val persistentDefaultOrder: List<IslandEvent>
        get() = persistentModules.map { it.second }

    private val persistentOrdered: List<IslandEvent>
        get() {
            val modules = persistentModules
            val index = preferredSlotOverride
                ?.let { slot -> modules.indexOfFirst { it.first == slot } }
                ?: -1
            if (index <= 0) return modules.map { it.second }
            return modules.drop(index).plus(modules.take(index)).map { it.second }
        }

    // Odczyt dla UI i testow: brak jawnego wyboru to historyczna preferencja muzyki.
    val preferredSlot: IslandSlot
        get() = preferredSlotOverride ?: IslandSlot.MUSIC

    val primary: IslandEvent?
        get() = call ?: ringerMode ?: bluetooth ?: battery ?: notification ?: persistentOrdered.firstOrNull()

    val secondary: IslandEvent?
        get() = when {
            // Rozmowa jest nadrzedna na caly czas trwania - aktywne moduly czekaja w babelku
            call != null -> ringerMode ?: bluetooth ?: battery ?: notification ?: persistentOrdered.firstOrNull()
            // Banery tymczasowe sa tylko nadrzedne na chwile - reszta modulow zostaje widoczna
            ringerMode != null -> bluetooth ?: battery ?: notification ?: persistentDefaultOrder.firstOrNull()
            bluetooth != null -> battery ?: notification ?: persistentDefaultOrder.firstOrNull()
            battery != null -> notification ?: persistentDefaultOrder.firstOrNull()
            notification != null -> persistentDefaultOrder.firstOrNull()
            else -> persistentOrdered.getOrNull(1)
        }
}

// Slot modulu stale (banery nie maja slotu, wiec nie da sie ich promowac).
private fun IslandUiState.slotOf(event: IslandEvent): IslandSlot? = when (event) {
    is IslandEvent.Timer -> IslandSlot.TIMER
    is IslandEvent.Navigation -> IslandSlot.NAVIGATION
    is IslandEvent.Music -> IslandSlot.MUSIC
    IslandEvent.Flashlight -> IslandSlot.FLASHLIGHT
    else -> null
}

class IslandStateManager(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    private var notificationJob: Job? = null
    private var musicHideJob: Job? = null
    private var batteryJob: Job? = null
    private var ringerJob: Job? = null
    private var bluetoothJob: Job? = null

    fun setMusic(music: IslandEvent.Music?) {
        musicHideJob?.cancel()
        musicHideJob = null
        if (music != null && !music.isPlaying) {
            musicHideJob = scope.launch {
                delay(MUSIC_IDLE_HIDE_MS)
                setMusic(null)
            }
        }
        _state.update { it.copy(music = music).withConsistentMode() }
    }

    fun setFlashlight(active: Boolean) {
        _state.update { it.copy(flashlight = active).withConsistentMode() }
    }

    fun showNotification(notification: IslandEvent.Notification) {
        notificationJob?.cancel()
        // Nowe powiadomienie zawsze przerywa tymczasowe ukrycie
        _state.update {
            it.copy(
                notification = notification,
                temporarilyHidden = false,
            ).withBannerMode()
        }
        startNotificationTimeout()
    }

    // Wspolny auto-dismiss banera powiadomienia: 4 s czytania w COMPACT, potem powrot
    // do poprzedniego modulu (albo HIDDEN). Rozwinięcie karty zatrzymuje ten timer.
    private fun startNotificationTimeout() {
        notificationJob?.cancel()
        notificationJob = scope.launch {
            delay(NOTIFICATION_TIMEOUT_MS)
            dismissNotification()
        }
    }

    fun dismissNotification() {
        notificationJob?.cancel()
        notificationJob = null
        _state.update { state ->
            // Karta rozwinięta tylko dla powiadomienia nie moze zostac otwarta bez tresci:
            // wracamy do COMPACT z pozostalym modulem albo do HIDDEN.
            val wasExpandedNotification =
                state.mode == IslandMode.EXPANDED && state.primary is IslandEvent.Notification
            val cleared = state.copy(notification = null)
            if (wasExpandedNotification) {
                cleared.copy(mode = IslandMode.COMPACT).withConsistentMode()
            } else {
                cleared.withConsistentMode()
            }
        }
    }

    // Baner baterii jest krotki (3 s) i tylko na chwile przejmuje glowny slot -
    // aktywne moduly wracaja same po dismissBattery, bez utraty stanu.
    fun showBattery(event: IslandEvent.Battery) {
        batteryJob?.cancel()
        _state.update {
            it.copy(
                battery = event,
                temporarilyHidden = false,
            ).withBannerMode()
        }
        batteryJob = scope.launch {
            delay(BATTERY_TIMEOUT_MS)
            dismissBattery()
        }
    }

    fun dismissBattery() {
        batteryJob?.cancel()
        batteryJob = null
        _state.update { it.copy(battery = null).withConsistentMode() }
    }

    // Baner trybu dzwonka jest jeszcze krotszy (2 s) - pokazuje przelaczenie
    // silent/vibrate/ring, a aktywne moduly wracaja same po dismissRingerMode.
    fun showRingerMode(state: RingerState) {
        ringerJob?.cancel()
        _state.update {
            it.copy(
                ringerMode = IslandEvent.RingerMode(state),
                temporarilyHidden = false,
            ).withBannerMode()
        }
        ringerJob = scope.launch {
            delay(RINGER_TIMEOUT_MS)
            dismissRingerMode()
        }
    }

    fun dismissRingerMode() {
        ringerJob?.cancel()
        ringerJob = null
        _state.update { it.copy(ringerMode = null).withConsistentMode() }
    }

    // Baner sluchawek (3.5 s): pokazuje podlaczone urzadzenie i baterie, a aktywne
    // moduly wracaja same po dismissBluetooth, bez utraty stanu.
    fun showBluetooth(event: IslandEvent.Bluetooth) {
        bluetoothJob?.cancel()
        _state.update {
            it.copy(
                bluetooth = event,
                temporarilyHidden = false,
            ).withBannerMode()
        }
        bluetoothJob = scope.launch {
            delay(BLUETOOTH_TIMEOUT_MS)
            dismissBluetooth()
        }
    }

    // Poziom baterii przychodzi osobno (ACTION_BATTERY_LEVEL_CHANGED); aktualizacja
    // w miejscu nie restartuje timeoutu ani nie przelacza trybu, wiec pigulka nie migocze.
    fun updateBluetoothBattery(deviceName: String, batteryPercent: Int) {
        _state.update { state ->
            val current = state.bluetooth
            if (current != null && current.deviceName == deviceName) {
                state.copy(bluetooth = current.copy(batteryPercent = batteryPercent))
            } else {
                state
            }
        }
    }

    fun dismissBluetooth() {
        bluetoothJob?.cancel()
        bluetoothJob = null
        _state.update { it.copy(bluetooth = null).withConsistentMode() }
    }

    // Rozmowa: przychodzaca od razu rozwija karte z Odbierz/Odrzuc (jak na iOS),
    // a odebrana zwija sie do pigulki z zywym licznikiem. Aktualizacja trwajacej
    // rozmowy w miejscu nie przelacza trybu, wiec karta nie migocze co sekunde.
    fun setCall(call: IslandEvent.Call?) {
        if (call == null) {
            clearCall()
            return
        }
        _state.update { state ->
            val current = state.call
            val sameCall = current != null && current.key == call.key
            val wasIncoming = current?.callState == CallState.INCOMING
            // Ta sama rozmowa jest aktualizowana w miejscu: licznik nie moze startowac od zera,
            // gdy aplikacja ponowi powiadomienie z innym `when`.
            val next = if (sameCall && current?.startedAtMs != null) {
                call.copy(startedAtMs = current.startedAtMs)
            } else {
                call
            }
            val updated = when {
                next.callState == CallState.INCOMING && !(sameCall && wasIncoming) ->
                    state.copy(call = next, mode = IslandMode.EXPANDED, temporarilyHidden = false)
                wasIncoming && next.callState == CallState.ONGOING ->
                    state.copy(call = next, mode = IslandMode.COMPACT, temporarilyHidden = false)
                // Nowa rozmowa (np. druga linia) tez wychodzi z ukrycia po swipe
                !sameCall -> state.copy(call = next, temporarilyHidden = false)
                else -> state.copy(call = next)
            }
            // Rozmowa nie ma timeoutu, wiec po ukryciu musi sama wrocic jako pigulka
            if (updated.mode == IslandMode.HIDDEN && !updated.temporarilyHidden) {
                updated.copy(mode = IslandMode.COMPACT)
            } else {
                updated
            }
        }
    }

    // key == null czysci kazda rozmowe; konkretny key pozwala zignorowac spoznione
    // usuniecie starego powiadomienia, gdy dzwoni juz nastepne.
    fun clearCall(key: String? = null) {
        _state.update { state ->
            val current = state.call
            when {
                current == null -> state
                key != null && current.key != key -> state
                // Karta rozwiniowana tylko dla rozmowy wraca do pigulki (albo znika),
                // zamiast zostawac otwarta bez tresci.
                state.mode == IslandMode.EXPANDED -> state.copy(call = null, mode = IslandMode.COMPACT)
                    .withConsistentMode()
                else -> state.copy(call = null).withConsistentMode()
            }
        }
    }

    // Timer/stopwatch: ten sam klucz aktualizuje licznik w miejscu (bez restartedu animacji),
    // a zmiana klucza oznacza nowy timer.
    fun setTimer(timer: IslandEvent.Timer?) {
        if (timer == null) {
            clearTimer()
            return
        }
        _state.update { it.copy(timer = timer).withConsistentMode() }
    }

    // key == null czysci kazdy timer; konkretny key ignoruje spoznione usuniecie starego
    // powiadomienia. Rozwiniety timer zwija sie do pigulki zamiast zostawac pusty.
    fun clearTimer(key: String? = null) {
        _state.update { state ->
            val current = state.timer
            when {
                current == null -> state
                key != null && current.key != key -> state
                state.mode == IslandMode.EXPANDED && state.primary == current ->
                    state.copy(timer = null, mode = IslandMode.COMPACT).withConsistentMode()
                else -> state.copy(timer = null).withConsistentMode()
            }
        }
    }

    fun setNavigation(navigation: IslandEvent.Navigation?) {
        if (navigation == null) {
            clearNavigation()
            return
        }
        _state.update { it.copy(navigation = navigation).withConsistentMode() }
    }

    fun clearNavigation(key: String? = null) {
        _state.update { state ->
            val current = state.navigation
            when {
                current == null -> state
                key != null && current.key != key -> state
                state.mode == IslandMode.EXPANDED && state.primary == current ->
                    state.copy(navigation = null, mode = IslandMode.COMPACT).withConsistentMode()
                else -> state.copy(navigation = null).withConsistentMode()
            }
        }
    }

    fun expand() {
        if (_state.value.primary == null) return
        _state.update { it.copy(mode = IslandMode.EXPANDED, temporarilyHidden = false) }
        // Rozwinięta karta powiadomienia nie moze zniknac w trakcie czytania ani w chwili,
        // gdy uzytkownik celuje w przycisk akcji - auto-dismiss czeka na powrot do COMPACT.
        pauseNotificationTimeout()
    }

    private fun pauseNotificationTimeout() {
        val state = _state.value
        if (state.mode == IslandMode.EXPANDED && state.primary is IslandEvent.Notification) {
            notificationJob?.cancel()
            notificationJob = null
        }
    }

    fun collapse() {
        val wasExpanded = _state.value.mode == IslandMode.EXPANDED
        _state.update { it.copy(mode = IslandMode.COMPACT).withConsistentMode() }
        // Powrot ze zwiniętej karty wznawia auto-dismiss, wiec powiadomienie nie zostaje
        // w pigulce bez konca, a poprzedni modul wraca zgodnie z dotychczasowym rytmem.
        if (wasExpanded && _state.value.notification != null) startNotificationTimeout()
    }

    // Tap na odczepionym babelku: powiadomienie schodzi ze sceny, a drugi modul
    // (timer/nawigacja/muzyka/latarka) staje sie glowny.
    fun focusSecondary(expand: Boolean) {
        val state = _state.value
        // Rozmowa przychodzaca ma byc odporna na tap w babelek: nie chcemy przypadkiem
        // zwijac karty z Odbierz/Odrzuc, gdy uzytkownik celuje w drugi modul.
        if (state.call?.callState == CallState.INCOMING) return
        // Tap na babelek w trakcie baneru trybu dzwonka: baner znika, a modul
        // czekajacy w secondary jest juz glowny (withConsistentMode go przywraca).
        if (state.ringerMode != null) {
            dismissRingerMode()
            expandIfNeeded(expand)
            return
        }
        // Tap na babelek w trakcie baneru sluchawek: baner znika, a modul, ktory czekal
        // w secondary, jest juz glowny (withConsistentMode przywraca go bez zamiany slotow).
        if (state.bluetooth != null) {
            dismissBluetooth()
            expandIfNeeded(expand)
            return
        }
        // Tap na babelek w trakcie baneru baterii: baner znika, a modul, ktory czekal
        // w secondary, jest juz glowny (withConsistentMode przywraca go bez zamiany slotow).
        if (state.battery != null) {
            dismissBattery()
            expandIfNeeded(expand)
            return
        }
        val secondary = state.secondary ?: return
        if (state.notification != null) {
            notificationJob?.cancel()
            notificationJob = null
            // Babelek pokazuje pierwszy modul stalej kolejnosci, wiec po zdjeciu powiadomienia
            // reset preferencji gwarantuje, ze to on (np. muzyka) bedzie glowny.
            _state.update {
                it.copy(notification = null, preferredSlotOverride = null).withConsistentMode()
            }
        } else {
            // Promocja dokladnie tego modulu, ktory widac w babelku - dziala dla kazdej
            // kombinacji timer/nawigacja/muzyka/latarka.
            val slot = state.slotOf(secondary) ?: return
            _state.update { it.copy(preferredSlotOverride = slot).withConsistentMode() }
        }
        expandIfNeeded(expand)
    }

    // Wspolne "rozwin po tapie" dla banerow i babelka: nie rozwijamy pustej wyspy.
    private fun expandIfNeeded(expand: Boolean) {
        if (!expand) return
        _state.update {
            if (it.primary == null) it else it.copy(mode = IslandMode.EXPANDED, temporarilyHidden = false)
        }
    }

    // Swipe-hide: chowa tylko widok, aktywne zdarzenia zostaja w pamieci
    fun hideTemporarily() {
        _state.update {
            if (it.mode == IslandMode.COMPACT && it.primary != null) {
                it.copy(temporarilyHidden = true, mode = IslandMode.HIDDEN)
            } else {
                it
            }
        }
    }

    fun restoreFromTemporaryHide() {
        _state.update {
            if (it.temporarilyHidden && it.primary != null) {
                it.copy(temporarilyHidden = false, mode = IslandMode.COMPACT)
            } else {
                it
            }
        }
    }

    // Baner schodzi na drugi plan, gdy trwa rozmowa: nie moze zwijac karty z Odbierz/Odrzuc
    private fun IslandUiState.withBannerMode(): IslandUiState =
        if (call != null) withConsistentMode() else copy(mode = IslandMode.COMPACT)

    private fun IslandUiState.withConsistentMode(): IslandUiState {
        // Zamiana slotow ma sens tylko przy co najmniej dwoch aktywnych modulach stale;
        // inaczej wracamy do domyslnej kolejnosci [timer, navigation, music, flashlight].
        val persistentCount = listOfNotNull(
            timer,
            navigation,
            music,
            IslandEvent.Flashlight.takeIf { flashlight },
        ).size
        val slots = if (persistentCount < 2) {
            copy(preferredSlotOverride = null)
        } else {
            this
        }
        return when {
            slots.primary == null -> slots.copy(mode = IslandMode.HIDDEN, temporarilyHidden = false)
            slots.temporarilyHidden -> slots.copy(mode = IslandMode.HIDDEN)
            slots.mode == IslandMode.EXPANDED -> slots
            else -> slots.copy(mode = IslandMode.COMPACT)
        }
    }

    private companion object {
        const val NOTIFICATION_TIMEOUT_MS = 4_000L
        const val BATTERY_TIMEOUT_MS = 3_000L
        const val RINGER_TIMEOUT_MS = 2_000L
        const val BLUETOOTH_TIMEOUT_MS = 3_500L
        const val MUSIC_IDLE_HIDE_MS = 30_000L
    }
}