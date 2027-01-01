package org.navgurukul.wordpower

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import org.navgurukul.wordpower.data.ContentDir
import org.navgurukul.wordpower.domain.Codec
import org.navgurukul.wordpower.domain.LearnerState
import org.navgurukul.wordpower.domain.Share
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.navgurukul.wordpower.voice.NavVoice

/** The learner's progress, saved on the phone. */
class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("wordpower", Context.MODE_PRIVATE)
    fun load(): LearnerState = Codec.decode(text())
    fun text(): String? = prefs.getString("state", null)
    fun save(text: String) { prefs.edit().putString("state", text).apply() }
    fun wipe() { prefs.edit().clear().commit() }
}

/**
 * Reads words and sentences aloud. The usual voice is the NavGurukul voice ([NavVoice]: our own Indian Hindi + English
 * voice, on the phone through sherpa-onnx), once Play has brought it, or from another NavGurukul app that has it. Until then, if it fails, or if the
 * learner picked an accent in Settings, the phone's own text-to-speech speaks (Indian English where the phone has it).
 *
 * Lines are spoken one after another on a background thread, so the two voices can share one list (see
 * [NAV_VOICE_FOR_LONE_WORDS]).
 */
class Speaker(ctx: Context, savedAccent: String) : TextToSpeech.OnInitListener, Voice {
    private val app = ctx.applicationContext
    private val tts = TextToSpeech(app, this)
    private val nav = NavVoice(app)
    @Volatile private var phoneReady = false
    // The learner's pick reaches [accent] only when there is one, and the voice is needed before that.
    init { if (savedAccent.isEmpty() || savedAccent == NAVGURUKUL_VOICE) nav.start() }
    override val ready: Boolean get() = phoneReady || nav.ready
    override var slow = false
        set(v) { field = v; if (phoneReady) tts.setSpeechRate(rate()) }
    private fun rate() = if (slow) 0.65f else 0.9f
    override val accents = listOf(NAVGURUKUL_VOICE, "en-IN", "en-US", "en-GB")
    override var accent = ""
        set(v) { field = v; if (wantsNav) nav.start(); if (phoneReady) applyAccent() }
    /** "" (never picked) and [NAVGURUKUL_VOICE] mean the NavGurukul voice. */
    private val wantsNav get() = accent.isEmpty() || accent == NAVGURUKUL_VOICE

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        applyAccent()
        tts.setSpeechRate(rate())
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = finished(id)
            @Deprecated("Deprecated in Java") override fun onError(id: String?) = finished(id)
            override fun onError(id: String?, code: Int) = finished(id)
            override fun onStop(id: String?, interrupted: Boolean) = finished(id)
        })
        phoneReady = true
    }
    private fun failed(r: Int) = r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED
    /** The picked accent if the phone can speak it; otherwise the usual voice: Indian English, else US English. */
    private fun applyAccent() {
        if (!wantsNav && !failed(tts.setLanguage(Locale.forLanguageTag(accent)))) return
        if (failed(tts.setLanguage(Locale("en", "IN")))) tts.setLanguage(Locale.US)
    }
    override fun installed(accent: String): Boolean = if (accent == NAVGURUKUL_VOICE) nav.ready else runCatching {
        val want = Locale.forLanguageTag(accent)
        tts.voices.orEmpty().any { v ->
            v.locale.language == want.language && v.locale.country == want.country && !v.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
        }
    }.getOrDefault(false)
    override fun arriving(accent: String): Boolean = accent == NAVGURUKUL_VOICE && !nav.ready && nav.downloading
    override fun openSettings() {
        runCatching { app.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---- speaking, one line after another ----
    private val player = Executors.newSingleThreadExecutor { r -> Thread(r, "wordpower-speak").apply { isDaemon = true } }
    private val turn = AtomicInteger()
    @Volatile private var waitingFor: String? = null
    @Volatile private var phoneDone: CountDownLatch? = null
    private fun finished(id: String?) { if (id != null && id == waitingFor) phoneDone?.countDown() }

    override fun say(text: String) = sayAll(listOf(text))
    override fun sayAll(lines: List<String>) {
        if (!ready || lines.isEmpty()) return
        val mine = turn.incrementAndGet()
        stopPhone()
        player.execute { speak(lines, mine) }
    }

    private fun speak(lines: List<String>, mine: Int) {
        val stopped = { turn.get() != mine }
        val speed = if (slow) SLOW_SPEED else 1.0f
        // The NavGurukul voice prepares every line it will say up front, in order, while earlier lines play.
        val clips = lines.map { line ->
            val lone = isLoneWord(line)
            if (!wantsNav || !nav.ready || (lone && !NAV_VOICE_FOR_LONE_WORDS)) null
            else if (lone) nav.synthAsync(loneWordText(line), minOf(speed, LONE_WORD_SPEED))
            else nav.synthAsync(line, speed)
        }
        try {
            lines.forEachIndexed { i, line ->
                if (stopped()) return
                if (i > 0) { Thread.sleep(GAP_MS); if (stopped()) return }
                val clip = clips[i]?.let { f -> runCatching { f.get(30, TimeUnit.SECONDS) }.getOrNull() }
                if (stopped()) return
                // Android can refuse the sound (out of audio tracks, a failed sound service): the phone's voice reads the line.
                val said = clip != null && runCatching { NavVoice.play(clip, stopped) }
                    .onFailure { Log.w("NavVoice", "Could not play a line; the phone's voice reads it", it) }.isSuccess
                if (!said && !stopped()) phoneSay(line, mine)
            }
        } finally {
            clips.forEach { it?.cancel(false) }
        }
    }

    /** The phone's voice says one line; returns when it has finished (or was stopped). */
    private fun phoneSay(line: String, mine: Int) {
        if (!phoneReady) return
        val id = "wp$mine-${line.hashCode()}"
        val latch = CountDownLatch(1)
        waitingFor = id; phoneDone = latch
        tts.speak(line, TextToSpeech.QUEUE_FLUSH, null, id)
        // Long enough for any sentence; stop() releases it at once.
        latch.await(20, TimeUnit.SECONDS)
    }

    private fun stopPhone() { if (phoneReady) tts.stop(); phoneDone?.countDown() }
    override fun stop() { turn.incrementAndGet(); stopPhone() }
    override fun shutdown() { stop(); tts.shutdown() }

    companion object {
        /** The Settings choice for the NavGurukul voice (shown first, and the default). */
        const val NAVGURUKUL_VOICE = NAVGURUKUL_VOICE_CODE

        /**
         * Whether the NavGurukul voice also says a word on its own (the headword, "Sound it out", word lists).
         * Its sentences are heard right 98% of the time, but a lone word far less: in a check of 60 Word Power words,
         * 3 renders each, Whisper heard 48% at the plain settings and at most 62% in any variant tried (speed 0.8 with
         * noise 0.333; speed 0.8 with "Word!" 56%), against a bar of 85% (pull request #35). So for now lone words go
         * to the phone's voice. One line to switch when a newer voice passes the bar; it then uses the variant below.
         */
        const val NAV_VOICE_FOR_LONE_WORDS = false

        /** Best variant for a lone word in the NavGurukul voice: a bit slower, said as "Word!". */
        const val LONE_WORD_SPEED = 0.8f
        fun loneWordText(word: String): String = word.trim().trimEnd('.', '!', '?').replaceFirstChar { it.uppercaseChar() } + "!"
        /** The "Slower voice" setting. */
        const val SLOW_SPEED = 0.8f
        private const val GAP_MS = 450L

        /** One word (or a hyphenated one), with no sentence around it. */
        fun isLoneWord(line: String): Boolean = line.trim().trimEnd('.', '!', '?').let { it.isNotEmpty() && it.none { c -> c.isWhitespace() } }
    }
}

/** Word Power on Android: what the shared app needs from the phone. */
class AndroidHost(private val app: Application) : Host {
    private val store = Store(app)

    override val versionName: String = BuildConfig.VERSION_NAME
    override val storeName: String = "Google Play"

    override fun loadState() = store.text()
    override fun saveState(text: String) = store.save(text)
    override fun wipeState() = store.wipe()

    override val contentDir: ContentDir = FileDir(File(app.filesDir, "content"))
    override fun bundled(name: String): String? =
        runCatching { app.assets.open("content/$name").use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    override fun licence(name: String): String =
        runCatching { app.assets.open("licences/$name.txt").bufferedReader().use { it.readText() } }.getOrDefault("")
    override val contentUrl: String = BuildConfig.CONTENT_URL

    override val voice: Voice = Speaker(app, store.load().accent)
    override val canRecognizeSpeech: Boolean = Speech.available(app)

    override fun scheduleReminder(on: Boolean, hour: Int) = Reminders.schedule(app, on, hour)
    override fun canNotify() = Reminders.canNotify(app)
    override fun openNotificationSettings() = Reminders.openSettings(app)
    override fun sendTestReminder() = Reminders.show(app, source = "test")

    override fun share(s: Share) = Sharer.share(app, s)
    override fun rateOnStore() = Rating.openStore(app)
    override val asksForRating = true
    override val canOpenElla = true
    override fun openElla(words: List<String>, lang: String?) = EllaApp.open(app, words, lang).name.lowercase()
    override val canOpenGrammarPower = true
    override fun hasGrammarPower() = GrammarPowerApp.installed(app)
    override fun openGrammarPower(lessonUri: String?, storeUrl: String): String =
        GrammarPowerApp.open(app, lessonUri) ?: run { openUrl(storeUrl); "store" }
    override fun openUrl(url: String) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Play links open in the Play Store app (which keeps the install referrer); a browser if Play is missing.
        val play = "https://play.google.com/store/apps/details?"
        if (url.startsWith(play)) {
            val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?" + url.removePrefix(play)))
                .setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { app.startActivity(market) }.isSuccess) return
        }
        runCatching { app.startActivity(view) }
    }

    override val deviceLine: String
        get() = "Word Power ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"

    override fun updateWidget(text: String) = WordWidget.save(app, text)

    override fun sendEmail(to: String, subject: String, body: String): Boolean {
        // Some mail apps read the mailto: query, others the extras, so set both.
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"))
            .putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
            .putExtra(Intent.EXTRA_SUBJECT, subject)
            .putExtra(Intent.EXTRA_TEXT, body)
        return try {
            app.startActivity(Intent.createChooser(intent, "Send feedback with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: android.content.ActivityNotFoundException) {
            false
        }
    }

    override fun event(name: String, params: List<Pair<String, Any>>) = Analytics.event(name, *params.toTypedArray())
    override fun property(name: String, value: String?) = Analytics.property(name, value)
    override var analyticsOn: Boolean
        get() = Analytics.enabled(app)
        set(v) = Analytics.setEnabled(app, v)
}
