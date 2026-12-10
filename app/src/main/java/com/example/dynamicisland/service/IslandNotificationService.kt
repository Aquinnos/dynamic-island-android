package com.example.dynamicisland.service

import android.app.Notification
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.dynamicisland.App
import com.example.dynamicisland.data.SettingsRepository
import com.example.dynamicisland.modules.computeScaledDimensions
import com.example.dynamicisland.state.CallState
import com.example.dynamicisland.state.IslandEvent
import com.example.dynamicisland.state.IslandStateManager
import com.example.dynamicisland.state.NotificationAction

// Powiadomienia systemowe nie trafiaja do wyspy: System UI (m.in. "Charging assistant"
// na Nothing OS, ostrzezenia o niskiej baterii) dubluje natywny baner baterii,
// a powiadomienia frameworku to status systemu, nie tresc od uzytkownika.
internal const val SYSTEM_UI_PACKAGE = "com.android.systemui"

// Google Play: postepy pobierania, "Aktualizowanie aplikacji" i podsumowania
// "Zaktualizowano aplikacje" nie sa trescia dla wyspy. Caly pakiet jest ignorowany,
// bo powiadomienia sklepu to praktycznie tylko aktualizacje i promocje.
internal const val PLAY_STORE_PACKAGE = "com.android.vending"

internal fun shouldIgnoreNotification(
    packageName: String,
    ownPackageName: String,
    flags: Int,
    category: String?,
    // Pakiety wyciszone przez uzytkownika w ustawieniach; domyslnie puste,
    // zeby istniejace wywolania i testy dzialaly bez zmian.
    blockedPackages: Set<String> = emptySet(),
): Boolean =
    packageName == ownPackageName ||
        packageName == SYSTEM_UI_PACKAGE ||
        packageName == PLAY_STORE_PACKAGE ||
        packageName in blockedPackages ||
        flags and Notification.FLAG_ONGOING_EVENT != 0 ||
        flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
        category == Notification.CATEGORY_TRANSPORT

// Klucze extras ustawiane przez Notification.CallStyle (API 31+). Wlasne stale zamiast
// Notification.EXTRA_ANSWER_INTENT, bo te pola istnieja dopiero od API 31, a minSdk to 29.
private const val EXTRA_ANSWER_INTENT = "android.answerIntent"
private const val EXTRA_DECLINE_INTENT = "android.declineIntent"
private const val EXTRA_HANG_UP_INTENT = "android.hangUpIntent"
// Klucz ChronometerCountDown; wlasna stale, bo Notification.EXTRA_CHRONOMETER_COUNT_DOWN
// bywa niedostepny w niektorych wersjach stubow SDK.
private const val EXTRA_CHRONOMETER_COUNT_DOWN = "android.chronometerCountDown"
// Notification.MetricStyle (Android 15+): promowana metryka licznika zamiast chronometra.
private const val EXTRA_METRICS = "android.metrics"
private const val METRIC_VALUE = "value"
private const val METRIC_LABEL = "label"
private const val METRIC_ZERO_ELAPSED = "zeroElapsedRealtime"
private const val METRIC_COUNT_DOWN = "countDown"
private const val METRIC_PAUSED_DURATION = "pausedDuration"

class IslandNotificationService : NotificationListenerService() {

    private var stateManager: IslandStateManager? = null
    private var settingsRepository: SettingsRepository? = null

    // Ikony i etykiety aplikacji sa stale przez cala sesje; cache oszczedza dekodowanie
    // drawable i zapytania do PackageManagera przy kazdym powiadomieniu.
    private val iconCache = LruCache<String, ImageBitmap>(ICON_CACHE_SIZE)
    private val nameCache = LruCache<String, String>(NAME_CACHE_SIZE)

    override fun onListenerConnected() {
        super.onListenerConnected()
        val container = (application as App).container
        // Sesje medialne wymagaja przyznanego notification access; wyspa rejestruje je sama,
        // ale wylaczony modul muzyki nie moze trzymac listenera sesji w tle.
        if (container.settingsRepository.settings.value.musicEnabled) {
            container.mediaControllerManager.register()
        }
        stateManager = container.islandStateManager
        settingsRepository = container.settingsRepository
        // X w wyspie anuluje powiadomienie systemowe przez ten most; listener nie jest
        // widoczny dla warstwy UI, wiec rejestrujemy tu jedyne bezpieczne wejscie.
        container.notificationCanceler.register { key ->
            try {
                cancelNotification(key)
            } catch (e: SecurityException) {
                // Uprawnienie cofniete w trakcie - powiadomienie zostanie do nastepnego reconnectu
            }
        }
        // Po aktualizacji/rebind system nie odtwarza istniejacych powiadomien. Bez seedowania
        // trwajacy timer/nawigacja/rozmowa znikalyby do nastepnej aktualizacji powiadomienia.
        seedActiveLiveActivities(container.islandStateManager)
    }

    override fun onListenerDisconnected() {
        release()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val manager = stateManager ?: return
        routeNotification(manager, sbn, seed = false)
    }

    // Seedujemy tylko stale live activity (rozmowa/timer/nawigacja); zwykle powiadomienia
    // nie maja wracac jako banery po kazdym polaczeniu listenera.
    private fun seedActiveLiveActivities(manager: IslandStateManager) {
        val active = try {
            activeNotifications
        } catch (e: RuntimeException) {
            // Listener jeszcze nie jest gotowy - kolejne posty i tak dojda normalnym torem
            null
        } ?: return
        active.forEach { sbn -> routeNotification(manager, sbn, seed = true) }
    }

    private fun routeNotification(
        manager: IslandStateManager,
        sbn: StatusBarNotification,
        seed: Boolean,
    ) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        // Wlasne powiadomienia i podsumowania grup nie sa trescia dla wyspy w zadnym torze.
        if (sbn.packageName == this.packageName) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Rozmowy maja wlasny tor: FLAG_ONGOING_EVENT jest u nich normalny (WhatsApp, dialer),
        // wiec nie moga przechodzic przez filtr zwyklych powiadomien.
        // Przelaczniki modulow: wylaczony tor nie publikuje zdarzen. Rozmowy, timery
        // i nawigacja maja wlasne filtry, wiec nie moga wpasc do zwyklego toru powiadomien.
        val settings = settingsRepository?.settings?.value
        val isCall = isCallNotification(
            notification.category,
            extras.getString(Notification.EXTRA_TEMPLATE),
        )
        if (isCall) {
            if (settings?.callsEnabled == false) return
            if (handleCall(manager, sbn, notification, extras)) return
        }
        // Timery i stopery: chronometr albo odliczanie z aplikacji zegara. Tez ongoing,
        // wiec musza byc rozpoznane przed filtrem zwyklych powiadomien.
        val usesChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val isCountDown = extras.getBoolean(EXTRA_CHRONOMETER_COUNT_DOWN, false)
        if (isTimerNotification(sbn.packageName, notification.category, usesChronometer, isCountDown)) {
            if (settings?.timerEnabled == false) return
            handleTimer(manager, sbn, notification, extras)
            return
        }
        // Android 15+ (Google Clock na Nothing OS): timer nie ma chronometra ani kategorii,
        // tylko promowana metryke z chwila dojscia do zera. Bez tego toru powiadomienie
        // jest ongoing i zwykly filtr je ignoruje - wyspa milczy.
        val promotedTimer = promotedTimer(extras)
        if (promotedTimer != null &&
            isPromotedTimerNotification(sbn.packageName, notification.category, promotedTimer)
        ) {
            if (settings?.timerEnabled == false) return
            handlePromotedTimer(manager, sbn, notification, extras, promotedTimer)
            return
        }
        // Nawigacja: kategoria albo znana aplikacja z trwajacym powiadomieniem.
        val isOngoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        if (isNavigationNotification(sbn.packageName, notification.category, isOngoing)) {
            if (settings?.navigationEnabled == false) return
            handleNavigation(manager, sbn, notification, extras)
            return
        }
        // Seed nie pokazuje zwyklych powiadomien jako banerow.
        if (seed) return
        if (settings?.notificationsEnabled == false) return
        if (isFiltered(sbn.packageName, notification, settings?.blockedNotificationPackages.orEmpty())) {
            return
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        manager.showNotification(
            IslandEvent.Notification(
                appName = appName(sbn.packageName),
                title = title,
                text = text,
                icon = appIcon(sbn.packageName),
                contentIntent = notification.contentIntent,
                key = sbn.key,
                actions = notificationActions(notification),
            ),
        )
    }

    // Akcje powiadomienia w formie kapsulek: tylko jednokrotne, z tytulem i bez inline reply.
    // Puste etykiety albo duplikaty nie tworza martwych przyciskow w karcie wyspy.
    private fun notificationActions(notification: Notification): List<NotificationAction> {
        val raw = notification.actions ?: return emptyList()
        val candidates = raw.map { action ->
            RawNotificationAction(
                title = action.title,
                hasIntent = action.actionIntent != null,
                hasRemoteInput = action.remoteInputs?.isNotEmpty() == true,
            )
        }
        return selectNotificationActionIndices(candidates).mapNotNull { index ->
            val action = raw.getOrNull(index) ?: return@mapNotNull null
            NotificationAction(
                title = action.title?.toString().orEmpty(),
                intent = action.actionIntent,
            )
        }
    }

    // X w wyspie tylko dla realnej akcji Stop/Cancel/Delete. "Reset" restartuje licznik,
    // a deleteIntent usuwa samo powiadomienie - w Google Clock timer chodzi dalej.
    private fun stopActionIntent(
        actions: Array<Notification.Action>?,
        titles: List<String>,
        indices: TimerActionIndices,
    ): PendingIntent? {
        val index = indices.stopIndex ?: return null
        if (isTimerResetAction(titles.getOrNull(index).orEmpty())) return null
        return actions?.getOrNull(index)?.actionIntent
    }

    // Timer/stopwatch: etykieta, punkt odniesienia z `when`, stan pauzy z akcji
    // (Wznow/Resume) i intencje Pauza/Stop prosto z przyciskow powiadomienia.
    private fun handleTimer(
        manager: IslandStateManager,
        sbn: StatusBarNotification,
        notification: Notification,
        extras: android.os.Bundle,
    ) {
        val actions = notification.actions
        // Puste etykiety zostaja jako "" zeby indeksy akcji nie przesunely sie wzgledem actions
        val titles = actions?.map { it.title?.toString().orEmpty() } ?: emptyList()
        val indices = classifyTimerActions(titles)
        val isCountDown = extras.getBoolean(EXTRA_CHRONOMETER_COUNT_DOWN, false)
        val label = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: appName(sbn.packageName)
        val referenceMs = notification.`when`.takeIf { it > 0L } ?: System.currentTimeMillis()
        manager.setTimer(
            IslandEvent.Timer(
                label = label,
                // Bez flagi countDown chronometr liczy od `when`; z nia odlicza do `when`.
                targetOrBaseTimeMs = referenceMs,
                isCountDown = isCountDown,
                isPaused = timerActionsSuggestPaused(titles),
                pauseResumeIntent = indices.pauseResumeIndex
                    ?.let { actions?.getOrNull(it)?.actionIntent },
                stopIntent = stopActionIntent(actions, titles, indices),
                contentIntent = notification.contentIntent,
                key = sbn.key,
            ),
        )
    }

    // Promowana metryka (Android 15+): zeroElapsedRealtime to chwila dojscia do zera
// w domenie elapsedRealtime; przeliczamy ja na zegar scienny uzywany przez UI wyspy.
    private fun handlePromotedTimer(
        manager: IslandStateManager,
        sbn: StatusBarNotification,
        notification: Notification,
        extras: android.os.Bundle,
        timer: PromotedTimer,
    ) {
        val actions = notification.actions
        val titles = actions?.map { it.title?.toString().orEmpty() } ?: emptyList()
        val indices = classifyTimerActions(titles)
        val label = timer.label
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
                ?.toString()
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            ?: appName(sbn.packageName)
        val targetMs = timer.zeroElapsedRealtimeMs?.let { zeroElapsed ->
            targetWallClockMs(
                zeroElapsedRealtimeMs = zeroElapsed,
                nowElapsedMs = android.os.SystemClock.elapsedRealtime(),
                nowWallMs = System.currentTimeMillis(),
            )
        } ?: 0L
        val pausedRemainingMs = timer.pausedRemainingMs
        manager.setTimer(
            IslandEvent.Timer(
                label = label,
                targetOrBaseTimeMs = targetMs,
                isCountDown = timer.isCountDown,
                // Wstrzymany timer nie ma metryki dojscia do zera, tylko zamrozony czas.
                isPaused = pausedRemainingMs != null || timerActionsSuggestPaused(titles),
                remainingMsWhenPaused = pausedRemainingMs,
                pauseResumeIntent = indices.pauseResumeIndex
                    ?.let { actions?.getOrNull(it)?.actionIntent },
                stopIntent = stopActionIntent(actions, titles, indices),
                contentIntent = notification.contentIntent,
                key = sbn.key,
            ),
        )
    }

    // Wyciaga pierwsza metryke countDown ze staged Notification.MetricStyle.
    // Format extras: ArrayList<Bundle> [{label, value={zeroElapsedRealtime, countDown}}].
    private fun promotedTimer(extras: android.os.Bundle): PromotedTimer? {
        val metrics: List<android.os.Bundle> = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                extras.getParcelableArrayList(EXTRA_METRICS, android.os.Bundle::class.java)
            } else {
                @Suppress("DEPRECATION")
                extras.getParcelableArrayList(EXTRA_METRICS)
            }
        } catch (e: RuntimeException) {
            // Niezgodny typ extras od niestandardowego powiadomienia - brak metryki jest bezpieczny
            null
        } ?: return null
        val candidates = metrics.mapNotNull { metric ->
            val value = metric.getBundle(METRIC_VALUE) ?: return@mapNotNull null
            val zeroElapsed = value.getLong(METRIC_ZERO_ELAPSED, 0L).takeIf { it > 0L }
            val pausedRemaining = value.getLong(METRIC_PAUSED_DURATION, 0L).takeIf { it > 0L }
            if (zeroElapsed == null && pausedRemaining == null) return@mapNotNull null
            PromotedTimer(
                isCountDown = value.getBoolean(METRIC_COUNT_DOWN, false),
                zeroElapsedRealtimeMs = zeroElapsed,
                pausedRemainingMs = pausedRemaining,
                label = metric.getString(METRIC_LABEL)?.takeIf { it.isNotBlank() },
            )
        }
        return selectPromotedTimer(candidates)
    }

    // Nawigacja: instrukcja, dystans, ETA i ikona manewru z largeIcon powiadomienia.
    private fun handleNavigation(
        manager: IslandStateManager,
        sbn: StatusBarNotification,
        notification: Notification,
        extras: android.os.Bundle,
    ) {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val parsed = parseNavigationTexts(title, text, subText)
        manager.setNavigation(
            IslandEvent.Navigation(
                instruction = parsed.instruction.ifBlank { appName(sbn.packageName) },
                distance = parsed.distance,
                eta = parsed.eta,
                maneuverIcon = largeIcon(notification),
                contentIntent = notification.contentIntent,
                key = sbn.key,
            ),
        )
    }

    // Powiadomienie o rozmowie: nazwa dzwoniacego, awatar, stan (przychodzaca/trwajaca)
    // i intencje akcji Odbierz/Odrzuc prosto z przyciskow systemowych.
    // Zwraca false, gdy powiadomienie tylko wyglada na rozmowe (np. nieodegrane
    // polaczenie bez akcji) - wtedy obsluguje je zwykly tor powiadomien.
    private fun handleCall(
        manager: IslandStateManager,
        sbn: StatusBarNotification,
        notification: Notification,
        extras: android.os.Bundle,
    ): Boolean {
        val actions = notification.actions
        // Puste etykiety zostaja jako "" zeby indeksy akcji nie przesunely sie wzgledem actions
        val titles = actions?.map { it.title?.toString().orEmpty() } ?: emptyList()
        val indices = classifyCallActions(titles)
        // CallStyle (API 31+) zapisuje intencje w extras. Etykiety przyciskow sa tlumaczone,
        // wiec to jedyny sygnal niezalezny od jezyka systemu.
        val answerExtra = pendingIntentExtra(extras, EXTRA_ANSWER_INTENT)
        val declineExtra = pendingIntentExtra(extras, EXTRA_DECLINE_INTENT)
        val hangUpExtra = pendingIntentExtra(extras, EXTRA_HANG_UP_INTENT)
        val answerIntent = indices.answerIndex?.let { actions?.getOrNull(it)?.actionIntent } ?: answerExtra
        val declineIntent = indices.declineIndex?.let { actions?.getOrNull(it)?.actionIntent }
            ?: declineExtra
            ?: hangUpExtra
        val usesChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val isOngoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0
        // Bez zadnej akcji i bez zegara to nie jest rozmowa, tylko np. informacja
        // o nieodegranym polaczeniu - nie chcemy dla niej karty z przyciskami.
        val hasCallSignal = answerIntent != null || declineIntent != null || usesChronometer || isOngoing
        if (!hasCallSignal) return false
        val callState = determineCallState(
            // Etykieta Odbierz (EN/PL) albo intencja CallStyle - oba niezalezne sygnaly
            hasAnswerAction = indices.answerIndex != null || answerExtra != null,
            usesChronometer = usesChronometer,
            isOngoing = isOngoing,
        )
        val callerName = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: appName(sbn.packageName)
        val subtitle = extras.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()
            ?.takeIf { it.isNotBlank() }
        manager.setCall(
            IslandEvent.Call(
                callerName = callerName,
                subtitle = subtitle,
                callState = callState,
                avatar = largeIcon(notification),
                startedAtMs = if (callState == CallState.ONGOING) startTime(notification) else null,
                answerIntent = answerIntent,
                declineOrHangupIntent = declineIntent,
                contentIntent = notification.contentIntent,
                key = sbn.key,
            ),
        )
        return true
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val manager = stateManager ?: return
        if (manager.state.value.notification?.key == sbn.key) manager.dismissNotification()
        // Rozmowa, timer i nawigacja trzymaja sie wylacznie tak dlugo, jak ich powiadomienie -
        // usuniecie wraca do poprzedniego modulu.
        manager.clearCall(sbn.key)
        manager.clearTimer(sbn.key)
        manager.clearNavigation(sbn.key)
    }

    private fun release() {
        (application as App).container.notificationCanceler.unregister()
        stateManager?.dismissNotification()
        stateManager?.clearCall(null)
        stateManager?.clearTimer(null)
        stateManager?.clearNavigation(null)
        // Cache trzyma bitmapy; po odlaczeniu listenera nie ma sensu ich dalej trzymac
        iconCache.evictAll()
        nameCache.evictAll()
        stateManager = null
        settingsRepository = null
    }

    // `when` jest czasem startu rozmowy; brak sensownej wartosci zastepujemy zegarem systemowym
    private fun startTime(notification: Notification): Long =
        notification.`when`.takeIf { it > 0L } ?: System.currentTimeMillis()

    // PendingIntent z extras CallStyle; getParcelable(String, Class) jest dostepne od API 33
    private fun pendingIntentExtra(extras: android.os.Bundle, key: String): PendingIntent? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(key, PendingIntent::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(key)
        }
    } catch (e: RuntimeException) {
        // Niezgodny typ extras od niestandardowego powiadomienia - brak akcji jest bezpieczny
        null
    }

    private fun isFiltered(
        packageName: String,
        notification: Notification,
        blockedPackages: Set<String>,
    ): Boolean =
        shouldIgnoreNotification(
            packageName = packageName,
            ownPackageName = this.packageName,
            flags = notification.flags,
            category = notification.category,
            blockedPackages = blockedPackages,
        )

    private fun largeIcon(notification: Notification): ImageBitmap? = try {
        notification.getLargeIcon()
            ?.loadDrawable(this)
            ?.toBitmap()
            ?.scaledToMaxEdge(LARGE_ICON_MAX_EDGE_PX)
            ?.asImageBitmap()
    } catch (e: RuntimeException) {
        // Uszkodzony albo zdalny drawable - karta pokaze inicjal zamiast awatara
        null
    }

    private fun appName(packageName: String): String {
        nameCache.get(packageName)?.let { return it }
        val name = try {
            @Suppress("DEPRECATION") // getApplicationInfo(String, Int) - na minSdk 29 brak overloadu z flags
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
        nameCache.put(packageName, name)
        return name
    }

    private fun appIcon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return try {
            packageManager.getApplicationIcon(packageName)
                .toBitmap()
                .scaledToMaxEdge(ICON_MAX_EDGE_PX)
                .asImageBitmap()
                .also { iconCache.put(packageName, it) }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    // Ikony w wyspie maja kilkadziesiat dp - pelna rozdzielczosc drawable marnuje pamiec
    // i czas konwersji. Skalowanie rusza tylko dla obrazow wiekszych niz limit.
    private fun Bitmap.scaledToMaxEdge(maxEdgePx: Int): Bitmap {
        val (width, height) = computeScaledDimensions(this.width, this.height, maxEdgePx)
        if (width == this.width && height == this.height) return this
        return Bitmap.createScaledBitmap(this, width, height, true)
    }
}

private const val ICON_MAX_EDGE_PX = 96
private const val LARGE_ICON_MAX_EDGE_PX = 96
private const val ICON_CACHE_SIZE = 24
private const val NAME_CACHE_SIZE = 48
