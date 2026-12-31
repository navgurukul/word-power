package org.navgurukul.voice

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.google.android.play.core.splitcompat.SplitCompat

/**
 * This app's own copy of the voice: the module `:voice`, once Play has brought it. The app itself and the apps it
 * speaks for ([VoiceProvider]) share this one engine, one line at a time.
 */
internal class OwnEngine(private val app: Context) {
    private var engine: VoiceEngine? = null
    @Volatile private var broken = false
    private val patient = Patient("voice-engine") // also makes it one line at a time

    // A crash inside the engine ends the app, and no catch can stop it. So each call into it leaves a mark first and
    // takes it away after. Two calls in a row that never came back, and this version leaves the engine alone.
    private val marks = app.getSharedPreferences("voice_engine", Context.MODE_PRIVATE)
    private val mark = "unfinished_" + runCatching { @Suppress("DEPRECATION") app.packageManager.getPackageInfo(app.packageName, 0).versionCode }.getOrDefault(0)

    /** The module is on the phone and works. Does not load it. */
    fun here(): Boolean = !broken && !patient.stuck && marks.getInt(mark, 0) < MOST_UNFINISHED && runCatching {
        SplitCompat.install(app) // lets a module that arrived a moment ago be used without a restart
        Class.forName(ENGINE, false, app.classLoader)
    }.isSuccess

    /** Says a line; null when it can't. Loads the voice the first time, which takes some seconds on a slow phone. */
    fun say(text: String, speed: Float): Sound? = if (here()) patient.run { make(text, speed) } else null

    @SuppressLint("ApplySharedPref")
    private fun make(text: String, speed: Float): Sound? {
        marks.edit().putInt(mark, marks.getInt(mark, 0) + 1).commit() // on disk before the call
        return try {
            val e = engine ?: (Class.forName(ENGINE, true, app.classLoader).getConstructor(Context::class.java).newInstance(app) as VoiceEngine)
            e.say(text, speed).also { engine = e }.takeIf { it.samples.isNotEmpty() } // nothing to read in it
        } catch (t: Throwable) { // no native library for this phone, a broken file...
            Log.w(TAG, "The voice's engine failed", t)
            if (engine == null) broken = true
            null
        } finally {
            marks.edit().putInt(mark, 0).apply()
        }
    }

    companion object {
        private const val TAG = "SharedVoice"
        const val ENGINE = "org.navgurukul.voice.engine.SherpaEngine"
        private const val MOST_UNFINISHED = 2 // one can be the learner closing the app at that moment
    }
}
