package org.navgurukul.voice.engine

import android.content.Context
import android.content.res.AssetManager
import com.google.android.play.core.splitinstall.SplitInstallHelper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import org.navgurukul.voice.Sound
import org.navgurukul.voice.VoiceEngine
import java.io.File

/**
 * NavGurukul's own Hindi + English voice (a Piper voice), read by sherpa-onnx 1.13.8. Found by name from the app
 * (OwnEngine), so keep this class's name and its constructor.
 */
class SherpaEngine(ctx: Context) : VoiceEngine {
    private val tts: OfflineTts

    init {
        // Right after the download the phone doesn't know the module's native library yet; Play's helper does.
        SplitInstallHelper.loadLibrary(ctx, "sherpa-onnx-jni")
        val assets = ctx.assets
        check(VoiceTokens.valid(assets.open("voice/tokens.txt").use { it.readBytes().decodeToString() })) { "tokens.txt can't be read" }
        val vits = OfflineTtsVitsModelConfig(
            model = "voice/model.onnx", tokens = "voice/tokens.txt", dataDir = espeak(ctx, assets).path, lexicon = "",
            noiseScale = 0.667f, noiseScaleW = 0.8f, lengthScale = 1.0f,
        )
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(vits = vits, numThreads = 2, debug = false, provider = "cpu"),
            maxNumSentences = 1,
        )
        tts = OfflineTts(assetManager = assets, config = config)
    }

    override fun say(text: String, speed: Float): Sound {
        // Not generateWithConfigAndCallback: the engine looks for invoke(float[]) on the callback, which Kotlin 2's lambdas
        // don't have, and the app ends. In 1.13.8 only this silenceScale counts; the default 0.2 cuts every pause.
        val a = tts.generateWithConfig(text, GenerationConfig(silenceScale = 1.0f, speed = speed, sid = 0))
        return Sound(a.samples, a.sampleRate)
    }

    /** The pronunciation files (about 1 MB) must be real files, so they are copied out once. */
    private fun espeak(ctx: Context, assets: AssetManager): File {
        val dir = File(ctx.noBackupFilesDir, "voice-espeak-1") // a new number when these files change
        if (dir.isDirectory) return dir
        val part = File(dir.path + ".part").apply { deleteRecursively() }
        copy(assets, "voice/espeak-ng-data", part)
        check(part.renameTo(dir)) { "Could not keep the pronunciation files" }
        return dir
    }

    private fun copy(assets: AssetManager, from: String, to: File) {
        val inside = assets.list(from).orEmpty()
        if (inside.isEmpty()) assets.open(from).use { i -> to.outputStream().use { i.copyTo(it) } }
        else { to.mkdirs(); for (name in inside) copy(assets, "$from/$name", File(to, name)) }
    }
}
