package com.example.dynamicisland.modules

// Czysta geometria skalowania bitmap: bez Androida, wiec testuje sie w JVM.
// Zachowuje proporcje, nigdy nie powieksza obrazu i bezpiecznie traktuje bledne wymiary.
fun computeScaledDimensions(width: Int, height: Int, maxEdgePx: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0) return 0 to 0
    val longestEdge = width.coerceAtLeast(height)
    // Brak limitu (albo limit wiekszy od obrazu) oznacza brak skalowania
    if (maxEdgePx <= 0 || longestEdge <= maxEdgePx) return width to height
    val scale = maxEdgePx.toFloat() / longestEdge
    // Kazda krawedz zostaje co najmniej 1 px, zeby skalowanie nie zniknelo do 0
    val scaledWidth = (width * scale).toInt().coerceAtLeast(1)
    val scaledHeight = (height * scale).toInt().coerceAtLeast(1)
    return scaledWidth to scaledHeight
}