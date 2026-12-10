package com.example.dynamicisland.service

import java.util.Locale

// Surowa akcja powiadomienia w formie mozliwej do przetestowania bez Androida.
data class RawNotificationAction(
    val title: CharSequence?,
    val hasIntent: Boolean,
    val hasRemoteInput: Boolean,
)

// Wybiera akcje, ktore nadaja sie na jeden tap w wyspie. Overlay jest FLAG_NOT_FOCUSABLE,
// wiec akcje z RemoteInput (inline reply) nigdy nie otworza klawiatury - zamiast martwego
// przycisku pomijamy je i zostawiamy jednokrotne akcje typu "Mark as read" albo "Archive".
// Tytuly duplikatow (case-insensitive, po trim) sa pomijane, a kolejnosc i limit sa zachowane.
internal fun selectNotificationActionIndices(
    actions: List<RawNotificationAction>,
    maxCount: Int = 3,
): List<Int> {
    if (maxCount <= 0) return emptyList()
    val seenTitles = HashSet<String>()
    val selected = ArrayList<Int>(maxCount)
    for (index in actions.indices) {
        if (selected.size >= maxCount) break
        val action = actions[index]
        val title = action.title?.toString()?.trim().orEmpty()
        if (title.isBlank() || !action.hasIntent || action.hasRemoteInput) continue
        if (!seenTitles.add(title.lowercase(Locale.ROOT))) continue
        selected.add(index)
    }
    return selected
}