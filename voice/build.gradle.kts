import java.net.URI
import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// NavGurukul's own Hindi + English voice and the engine that reads it (sherpa-onnx 1.13.8), as a Play module that is
// downloaded only when no other NavGurukul app on the phone has it (docs/shared-voice.md). Until it is there, the app
// reads with the phone's voice.
// assets/voice: model.onnx (sha256 b52cd4b6...ace86), tokens.txt and the voice's own espeak-ng-data (GPL-3.0 or
// later). The voice is CC BY 4.0: huggingface.co/abhishekgupta92/hindi-english-piper-voice, the -small file. A new engine
// or voice needs new lines in the app's assets/licences/voice.txt, in the same push.
plugins {
    id("com.android.dynamic-feature")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.navgurukul.voice.engine"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

// sherpa-onnx 1.13.8 (Apache-2.0, k2-fsa; it contains espeak-ng, GPL-3.0 or later). It must stay 1.13.x: 2.0.0 removed the espeak-ng step Piper voices need. Not
// on Maven Central, so the official release AAR is fetched into libs (gitignored) and checked against its SHA-256, by a
// task, so desktop and web builds never download it.
val sherpaAar: File = file("libs/sherpa-onnx-static-link-onnxruntime-1.13.8.aar")
val fetchSherpa = tasks.register("fetchSherpaOnnx") {
    val sha = "b22c3fc1b6a45666d28892bb2f7694beeb77a8362d7ebd77c1a5431ec9435471"
    outputs.file(sherpaAar)
    doLast {
        fun sum(x: File) = MessageDigest.getInstance("SHA-256").digest(x.readBytes()).joinToString("") { b -> "%02x".format(b) }
        if (sherpaAar.exists() && sum(sherpaAar) == sha) return@doLast
        sherpaAar.parentFile.mkdirs()
        val tmp = File(sherpaAar.path + ".part")
        URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-static-link-onnxruntime-1.13.8.aar")
            .toURL().openStream().use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
        check(sum(tmp) == sha) { "sherpa-onnx AAR checksum mismatch" }
        check(tmp.renameTo(sherpaAar)) { "Could not move the sherpa-onnx AAR into libs" }
    }
}

dependencies {
    implementation(project(":app"))
    implementation(files(sherpaAar).builtBy(fetchSherpa))
    implementation("com.google.android.play:feature-delivery:2.1.0")
    testImplementation("junit:junit:4.13.2")
}
