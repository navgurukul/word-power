package org.navgurukul.wordpower

import org.navgurukul.wordpower.data.ContentDir
import org.navgurukul.wordpower.domain.Share

/**
 * Word Power in a web browser (vocab.navgurukul.org): what the shared app needs from it.
 *
 * Progress is kept in the browser's localStorage, so it stays on this browser on this device. The word lists come
 * with the page: the web app fetches every file in [lists] before it starts (the same files as Android's), and
 * nothing is downloaded after that; a new deploy brings new lists. The voice is the browser's own speech synthesis.
 * The web has no reminders, store, widget or Ella; Grammar Power opens as its own web app. Usage stats go to
 * Google Analytics through gtag.js ([WebAnalytics]).
 */
class WebHost(
    /** The word-list files by name ("level-3.csv"), fetched before the app starts. */
    private val lists: Map<String, String>,
    override val versionName: String,
) : Host {
    override val storeName: String? = null

    override fun loadState(): String? = Web.load(STATE)
    override fun saveState(text: String) = Web.save(STATE, text)
    override fun wipeState() = Web.remove(STATE)

    /** Nothing is ever downloaded, so there is nothing to keep. */
    override val contentDir: ContentDir = object : ContentDir {
        override fun read(name: String): String? = null
        override fun write(name: String, text: String) {}
        override fun exists(name: String) = false
        override fun replace(from: String, to: String) {}
    }
    override fun bundled(name: String): String? = lists[name]
    override val contentUrl: String = ""

    override val voice: Voice = WebVoice()
    override val canRecognizeSpeech = false

    override val device = "browser"
    override val hasReminders = false
    override fun scheduleReminder(on: Boolean, hour: Int) {}
    override fun canNotify() = false
    override fun openNotificationSettings() {}
    override fun sendTestReminder() = false

    /** Called after a share was copied, so the page can say so. */
    var onCopied: () -> Unit = {}

    /** The device's share sheet where the browser has one (phones); otherwise the text goes to the clipboard. */
    override fun share(s: Share): Boolean {
        if (Web.canShare()) { Web.share(s.title, s.text); return true }
        Web.copy(s.text)
        onCopied()
        return true
    }
    override fun rateOnStore() {}
    override val canOpenElla = false
    override fun openElla(words: List<String>, lang: String?) = "none"

    override val canOpenGrammarPower = true
    override fun hasGrammarPower() = true
    override fun openGrammarPower(lessonUri: String?, storeUrl: String): String { openUrl(GRAMMAR_POWER_WEB); return "web" }

    // The privacy link opens the web version's own policy (cookies, local storage), which ships with the page.
    override fun openUrl(url: String) = Web.open(if (url == org.navgurukul.wordpower.ui.PRIVACY_URL) "/privacy.html" else url)

    override val deviceLine: String get() = "Word Power $versionName · web · ${Web.userAgent()}"

    // Usage stats: the "Word Power Web" stream in the same Google Analytics property as the phones (WebAnalytics).
    // Never what a learner typed or said; the Settings switch turns them off.
    override val hasAnalytics: Boolean get() = WebAnalytics.configured
    override fun event(name: String, params: List<Pair<String, Any>>) { if (hasAnalytics && analyticsOn) WebAnalytics.event(name, params) }
    override fun property(name: String, value: String?) { if (hasAnalytics) WebAnalytics.userProperty(name, value) }
    override var analyticsOn: Boolean
        get() = Web.load(ANALYTICS) != "0"
        set(v) { Web.save(ANALYTICS, if (v) "1" else "0"); WebAnalytics.disable(!v) }

    companion object {
        const val STATE = "wordpower.state"
        /** "0" when the learner turned usage stats off; app.html and the landing page read it too, before gtag starts. */
        const val ANALYTICS = "wordpower.analytics"
        const val GRAMMAR_POWER_WEB = "https://grammar.navgurukul.org/"
    }
}

/** The browser's text-to-speech, with an Indian English voice when the device has one. */
class WebVoice : Voice {
    override val ready: Boolean get() = Web.canSpeak()
    override var slow = false
    private val rate get() = if (slow) 0.7 else 1.0
    override fun say(text: String) = Web.say(text, rate, queue = false)
    override fun sayAll(lines: List<String>) {
        Web.stopSpeaking()
        lines.forEach { Web.say(it, rate, queue = true) }
    }
    override fun stop() = Web.stopSpeaking()
    override fun shutdown() = Web.stopSpeaking()
}
