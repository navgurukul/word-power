# sherpa-onnx's native code reads its Kotlin config classes field by field (JNI GetFieldID):
# their names must survive R8, or the voice fails to load in release builds.
-keep class com.k2fsa.sherpa.onnx.** { *; }
# The module :voice is found by name, and it and the app meet at this interface (org/navgurukul/voice/OwnEngine.kt).
-keep class org.navgurukul.voice.engine.SherpaEngine { <init>(android.content.Context); }
-keep interface org.navgurukul.voice.VoiceEngine { *; }
-keep class org.navgurukul.voice.Sound { *; }
