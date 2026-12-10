package com.example.dynamicisland.service

import android.app.Notification
import java.util.Locale

// Indeksy akcji powiadomienia timera; null = powiadomienie nie ma takiej akcji.
data class TimerActionIndices(
    val pauseResumeIndex: Int? = null,
    val stopIndex: Int? = null,
)

// Wynik rozbioru tekstow nawigacji: czysta instrukcja, dystans i ETA (kazde moze byc null).
data class ParsedNavigation(
    val instruction: String,
    val distance: String? = null,
    val eta: String? = null,
)

// Android 15+ "promoted ongoing": zamiast chronometra aplikacja zegara publikuje metryke
// z chwila dojscia licznika do zera w domenie elapsedRealtime. Wstrzymany timer nie ma
// zeroElapsedRealtime - zostaje tylko zamrozony pausedDuration.
data class PromotedTimer(
    val isCountDown: Boolean,
    val zeroElapsedRealtimeMs: Long? = null,
    val pausedRemainingMs: Long? = null,
    val label: String? = null,
)

// Aplikacje zegara poznajemy po nazwie pakietu; producenci ROM-ow czesto dodaja
// wlasne paczki, ale "clock"/"deskclock"/"alarm"/"timer"/"stopwatch" pokrywa wiekszosc.
private val TimerPackageKeywords = listOf("clock", "deskclock", "alarm", "timer", "stopwatch")

// Slowa z etykiet akcji powiadomien EN i PL. Malymi literami, bo porownanie jest case-insensitive.
private val PauseResumeKeywords = listOf(
    "pause",
    "resume",
    "start",
    "wstrzymaj",
    "pauza",
    "wznow",
    "wznów",
)
private val StopKeywords = listOf(
    "stop",
    "cancel",
    "delete",
    "reset",
    "zatrzymaj",
    "anuluj",
    "usun",
    "usuń",
    "wyzeruj",
)

// Etykiety "Wznów"/"Resume" oznaczaja, ze timer jest aktualnie zatrzymany.
private val ResumeKeywords = listOf("resume", "start", "wznow", "wznów")

// "Reset"/"Wyzeruj" restartuje licznik od nowa (Google Clock), wiec nie jest Stopem
// dla przycisku X - Stopem sa tylko realne Stop/Cancel/Delete.
private val ResetKeywords = listOf("reset", "wyzeruj")

// Znane aplikacje nawigacyjne: ich powiadomienie trwa (FLAG_ONGOING_EVENT) przez cala trase.
private val NavigationPackages = setOf(
    "com.google.android.apps.maps",
    "com.waze",
    "com.sygic.aura",
    "net.osmand",
    "net.osmand.plus",
    "com.tomtom.gplay.navapp",
    "pl.neptis.yanosik.mobi.android",
)

// "250 m", "1.2 km", "500 ft", "0.4 mi" - dystans zwykle stoi na poczatku tekstu powiadomienia.
private val DistancePattern = Regex(
    pattern = """(\d+(?:[.,]\d+)?)\s*(m|km|ft|mi)\b""",
    option = RegexOption.IGNORE_CASE,
)

// Chronometr (stoper/timer) albo odliczanie w aplikacji zegara to powiadomienie timera.
internal fun isTimerNotification(
    packageName: String,
    category: String?,
    usesChronometer: Boolean,
    isCountDown: Boolean,
): Boolean {
    val hasTimerSignal = usesChronometer || isCountDown
    if (!hasTimerSignal) return false
    return looksLikeTimerApp(packageName) || hasTimerCategory(category)
}

// Android 15+ Google Clock nie ustawia juz chronometra ani kategorii - licznik zyje
// w metryce promoted ongoing, wiec sama aplikacja zegara jest sygnalem timera.
internal fun isPromotedTimerNotification(
    packageName: String,
    category: String?,
    timer: PromotedTimer?,
): Boolean {
    if (timer == null) return false
    return looksLikeTimerApp(packageName) || hasTimerCategory(category)
}

private fun looksLikeTimerApp(packageName: String): Boolean =
    TimerPackageKeywords.any { packageName.contains(it, ignoreCase = true) }

private fun hasTimerCategory(category: String?): Boolean =
    category == Notification.CATEGORY_ALARM || category == Notification.CATEGORY_STOPWATCH

// Metryka liczy w elapsedRealtime, a UI wyspy w zegarze sciennym (System.currentTimeMillis).
internal fun targetWallClockMs(
    zeroElapsedRealtimeMs: Long,
    nowElapsedMs: Long,
    nowWallMs: Long,
): Long = nowWallMs + (zeroElapsedRealtimeMs - nowElapsedMs)

// Przy kilku timerach Google Clock publikuje liste metryk. Wyspa pokazuje ten, ktory
// skonczy sie najszybciej; stoper wygrywa tylko wtedy, gdy zadnego timera nie ma,
// a wstrzymany timer dopiero na koncu (brak chwili dojscia do zera).
internal fun selectPromotedTimer(candidates: List<PromotedTimer>): PromotedTimer? =
    candidates.filter { it.isCountDown && it.zeroElapsedRealtimeMs != null }
        .minByOrNull { it.zeroElapsedRealtimeMs ?: Long.MAX_VALUE }
        ?: candidates.firstOrNull { it.zeroElapsedRealtimeMs != null }
        ?: candidates.firstOrNull()

// Mapowanie etykiet akcji na Pauza/Wznow i Stop. Wyszukiwanie od lewej, zeby kolejnosc
// przyciskow producenta nie miala znaczenia.
internal fun classifyTimerActions(titles: List<String>): TimerActionIndices {
    var pauseResumeIndex: Int? = null
    var stopIndex: Int? = null
    titles.forEachIndexed { index, title ->
        if (pauseResumeIndex == null && PauseResumeKeywords.any { matchesTimerKeyword(title, it) }) {
            pauseResumeIndex = index
        }
        if (stopIndex == null && StopKeywords.any { matchesTimerKeyword(title, it) }) {
            stopIndex = index
        }
    }
    return TimerActionIndices(pauseResumeIndex = pauseResumeIndex, stopIndex = stopIndex)
}

// Akcja "Wznów"/"Resume" (a nie "Wstrzymaj"/"Pause") oznacza timer w stanie pauzy.
internal fun timerActionsSuggestPaused(titles: List<String>): Boolean =
    titles.any { title -> ResumeKeywords.any { matchesTimerKeyword(title, it) } }

// Akcja Reset restartuje licznik zamiast go zatrzymywac - nie podpinamy jej pod X.
internal fun isTimerResetAction(title: String): Boolean =
    ResetKeywords.any { matchesTimerKeyword(title, it) }

// "stop" jest krotkie, wiec musi byc osobnym slowem ("Stop timer" tak, "Stopwatch" nie).
// Dluzsze slowa wystarczy zawierac, bo sa jednoznaczne ("zatrzymaj" lapie "Zatrzymaj timer").
private fun matchesTimerKeyword(title: String, keyword: String): Boolean {
    val lower = title.lowercase(Locale.ROOT)
    if (keyword.length > 3) return lower.contains(keyword)
    val pattern = Regex("(^|[^\\p{L}])" + Regex.escape(keyword) + "($|[^\\p{L}])")
    return pattern.containsMatchIn(lower)
}

// Czas na wyspie: zamrozony po pauzie, inaczej pozostaly do targetu (timer) albo
// uplyniety od bazy (stoper). Nigdy nie schodzi ponizej zera.
internal fun computeTimerDisplayMs(
    targetOrBaseTimeMs: Long,
    isCountDown: Boolean,
    isPaused: Boolean,
    remainingMsWhenPaused: Long?,
    nowMs: Long,
): Long {
    if (isPaused && remainingMsWhenPaused != null) return remainingMsWhenPaused.coerceAtLeast(0L)
    return if (isCountDown) {
        (targetOrBaseTimeMs - nowMs).coerceAtLeast(0L)
    } else {
        (nowMs - targetOrBaseTimeMs).coerceAtLeast(0L)
    }
}

// "04:32", "00:09", "1:05:12" - monospace na wyspie wymaga stalego formatu.
internal fun formatTimerDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

// Kategoria nawigacji jest niezalezna od aplikacji; poza nia ufamy tylko znanym
// nawigacjom z trwajacym (FLAG_ONGOING_EVENT) powiadomieniem.
internal fun isNavigationNotification(
    packageName: String,
    category: String?,
    isOngoing: Boolean,
): Boolean = category == Notification.CATEGORY_NAVIGATION ||
    (isOngoing && packageName in NavigationPackages)

// Instrukcja z tytulu (albo tekstu), dystans wyciagniety z dowolnej linii i ETA
// z podtytulu lub drugiej linii. Dystans jest usuwany z instrukcji, zeby nie dublowal sie.
internal fun parseNavigationTexts(title: String, text: String, subText: String?): ParsedNavigation {
    val cleanTitle = title.trim()
    val cleanText = text.trim()
    val match = DistancePattern.find(cleanTitle) ?: DistancePattern.find(cleanText)
    val distance = match?.value?.trim()?.replace(Regex("\\s+"), " ")
    var instruction = if (cleanTitle.isNotBlank()) cleanTitle else cleanText
    if (match != null) {
        instruction = instruction
            .replace(match.value, " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', ',', ';', '·', '|', '-', '–', '—')
    }
    if (instruction.isBlank()) instruction = cleanText
    val eta = subText?.trim()?.takeIf { it.isNotBlank() }
        ?: cleanText.takeIf { it.isNotBlank() && it != instruction && it != distance }
    return ParsedNavigation(
        instruction = instruction.trim(),
        distance = distance,
        eta = eta,
    )
}