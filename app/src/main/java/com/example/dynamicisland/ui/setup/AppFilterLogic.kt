package com.example.dynamicisland.ui.setup

// Czysta logika listy aplikacji - bez Androida, wiec testuje sie w JVM.
data class InstalledAppItem(
    val packageName: String,
    val label: String,
)

// Wyciszone pakiety celowo zostaja na liscie (parametr blockedPackages jest czescia API):
// gdyby znikaly, uzytkownik nie moglby ich ponownie odciszyc. Filtr sluzy do wyszukiwania,
// a przelacznik w wierszu pokazuje i zmienia stan wyciszenia.
fun filterAndSortApps(
    apps: List<InstalledAppItem>,
    query: String,
    @Suppress("UNUSED_PARAMETER") blockedPackages: Set<String>,
): List<InstalledAppItem> {
    val normalized = query.trim()
    val filtered = if (normalized.isEmpty()) {
        apps
    } else {
        apps.filter {
            it.label.contains(normalized, ignoreCase = true) ||
                it.packageName.contains(normalized, ignoreCase = true)
        }
    }
    return filtered.sortedWith(
        compareBy<InstalledAppItem> { it.label.lowercase() }.thenBy { it.packageName },
    )
}

// Dodaje albo usuwa pakiet z listy wyciszonych; zwraca nowy zbior (bez mutacji).
fun toggleBlockedPackage(blockedPackages: Set<String>, packageName: String): Set<String> =
    if (packageName in blockedPackages) {
        blockedPackages - packageName
    } else {
        blockedPackages + packageName
    }