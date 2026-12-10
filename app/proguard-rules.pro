# R8 dla builda release. Compose, AndroidX i Kotlin dowoza wlasne reguly konsumenta,
# wiec zostaja tylko wejscia tworzone przez system po nazwie i drobne wyciszenia.

# Komponenty Androida sa instancjonowane przez framework na podstawie manifestu.
-keep class com.example.dynamicisland.App { *; }
-keep class com.example.dynamicisland.service.IslandAccessibilityService { *; }
-keep class com.example.dynamicisland.service.IslandNotificationService { *; }
-keep class com.example.dynamicisland.ui.setup.MainActivity { *; }

# Adnotacje JetBrains bywaja tylko w compile classpath (Compose/Kotlin metadata).
-dontwarn org.jetbrains.annotations.**

# Kotlin coroutines: opcjonalne integracje (np. debug agent) nie istnieja w runtime Androida.
-dontwarn kotlinx.coroutines.**