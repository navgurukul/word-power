# Keep what is reached by reflection or by name.
-keep class org.navgurukul.wordpower.** { *; }
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.skiko.**
-dontwarn org.slf4j.**
-keep class kotlinx.coroutines.swing.** { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
