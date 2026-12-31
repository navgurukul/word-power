# One copy of the NavGurukul voice for all our apps

The voice and the engine that reads it take about 57 MB on a phone. Our apps share one copy.

- The voice is a Play module, `voice/`, that is **not** installed with the app. `SharedVoice` (`org/navgurukul/voice`) gets it.
- **The first app** that needs the voice downloads the module.
- **Every other app** of ours on the phone asks that app to speak, through its `VoiceProvider`, and downloads nothing.
- While the first app is still downloading, the others wait (up to ten minutes) with the phone's voice.
- If the first app is removed, the next one that needs the voice downloads it. If two apps have it, the one installed
  first keeps it, and the other lets Play remove its copy after the first one has really spoken.
- Some phones don't let one app wake another. If that happens on two starts in a row, the app downloads its own copy.
- A download that fails (no internet) is tried again by itself: after 30 seconds, then at longer gaps up to ten minutes.
- Until the voice is ready, or when anything fails, `say` gives null and the app reads with the phone's voice.
- Only our apps are answered: the caller's signing certificate is checked against `OurApps.certificates`.

## Add it to an app

1. Copy `app/src/main/java/org/navgurukul/voice/`, its test `app/src/test/java/org/navgurukul/voice/`,
   `app/src/androidTest/java/org/navgurukul/voice/` and the module `voice/`. They are the same in every app: change them in all.
2. `settings.gradle.kts`: `include(":voice")`. Root `build.gradle.kts`: `id("com.android.dynamic-feature")`. App:
   `dynamicFeatures += ":voice"` and `com.google.android.play:feature-delivery`.
3. Manifest: the `VoiceProvider` entry, and our other apps' packages under `<queries>`. String `voice_module`.
4. `proguard-rules.pro`: the rules for sherpa-onnx, `SherpaEngine`, `VoiceEngine` and `Sound`.
5. `.gitattributes`: `voice/src/main/assets/** -text` (Windows line ends in `tokens.txt` end the app).
6. Add the app's package and certificates to `OurApps.kt`, in every app. Until the others are updated, the new app
   downloads its own copy.
7. Call `SharedVoice.of(context).start()` only when the learner's voice is this one, and `say` off the main thread. Give it
   text that has been through the app's text step (numbers as words, signs out). Lone words go to the phone's voice.

## Test it on phones

`./gradlew :app:packageDebugUniversalApk` makes one APK **with** the voice; `:app:assembleDebug` one **without**. Install app A's
universal APK and app B's debug APK, built on the same computer so they have the same key, then run B's
`SharedVoiceOnPhoneTest`. On Firebase Test Lab, app A goes in as an additional APK. The download from Play can only be
seen with builds installed from Play (internal testing).
