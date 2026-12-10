package com.example.dynamicisland.service

import android.app.Notification
import com.example.dynamicisland.state.CallState
import java.util.Locale

// Indeksy akcji powiadomienia o rozmowie; null = powiadomienie nie ma takiej akcji.
data class CallActionIndices(
    val answerIndex: Int? = null,
    val declineIndex: Int? = null,
)

// Slowa z etykiet akcji powiadomien EN i PL (Dialer, WhatsApp, Messenger, systemowe).
// Malymi literami, bo porownanie jest case-insensitive.
private val AnswerKeywords = listOf("answer", "accept", "odbierz", "akceptuj")
private val DeclineKeywords = listOf(
    "decline",
    "reject",
    "end",
    "hang up",
    "hangup",
    "disconnect",
    "odrzuc",
    "odrzuć",
    "zakoncz",
    "zakończ",
    "rozlacz",
    "rozłącz",
)

// Powiadomienie o rozmowie poznajemy po kategorii albo po szablonie CallStyle.
// Dialer i komunikatory ustawiaja jedno z dwoch, czesto oba naraz.
internal fun isCallNotification(category: String?, template: String?): Boolean =
    category == Notification.CATEGORY_CALL || template?.contains("CallStyle") == true

// Mapowanie etykiet akcji na Odbierz / Odrzuc. Wyszukiwanie od lewej, zeby kolejnosc
// przyciskow producenta nie miala znaczenia.
internal fun classifyCallActions(titles: List<String>): CallActionIndices {
    var answerIndex: Int? = null
    var declineIndex: Int? = null
    titles.forEachIndexed { index, title ->
        if (answerIndex == null && AnswerKeywords.any { matchesKeyword(title, it) }) {
            answerIndex = index
        }
        if (declineIndex == null && DeclineKeywords.any { matchesKeyword(title, it) }) {
            declineIndex = index
        }
    }
    return CallActionIndices(answerIndex = answerIndex, declineIndex = declineIndex)
}

// "end" jest krotkie, wiec musi byc osobnym slowem ("End call" tak, "Weekend" nie).
// Dluzsze slowa wystarczy zawierac, bo sa jednoznaczne ("odrzuc" lapie tez "odrzucić").
private fun matchesKeyword(title: String, keyword: String): Boolean {
    val lower = title.lowercase(Locale.ROOT)
    if (keyword.length > 3) return lower.contains(keyword)
    val pattern = Regex("(^|[^\\p{L}])" + Regex.escape(keyword) + "($|[^\\p{L}])")
    return pattern.containsMatchIn(lower)
}

// Akcja Odbierz jest najbardziej jednoznacznym sygnalem rozmowy przychodzacej;
// chronometr albo FLAG_ONGOING_EVENT (po odebraniu) oznaczaja rozmowe trwajaca.
internal fun determineCallState(
    hasAnswerAction: Boolean,
    usesChronometer: Boolean,
    isOngoing: Boolean,
): CallState = when {
    hasAnswerAction -> CallState.INCOMING
    usesChronometer || isOngoing -> CallState.ONGOING
    else -> CallState.INCOMING
}

// "00:05", "01:24", "1:02:10" - monospace w pigulce wymaga stalego formatu.
internal fun formatCallDuration(elapsedMs: Long): String {
    val totalSeconds = elapsedMs.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}