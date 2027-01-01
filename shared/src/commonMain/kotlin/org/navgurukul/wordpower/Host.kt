package org.navgurukul.wordpower

import kotlinx.coroutines.CoroutineDispatcher
import org.navgurukul.wordpower.data.ContentDir
import org.navgurukul.wordpower.domain.Share

/**
 * What Word Power needs from the phone it runs on. Everything else, the learning and every screen, is shared.
 * Android: AndroidHost in the app module. iPhone: IosHost in shared/src/iosMain. Windows/Linux: DesktopHost in
 * shared/src/desktopMain.
 */
interface Host {
    /** "1.2.2", shown in Settings. */
    val versionName: String

    /** Where the store page is, for "Rate Word Power on …"; null where the app has no store listing yet. */
    val storeName: String?

    // ---- saved progress (the text Codec writes)
    fun loadState(): String?
    fun saveState(text: String)
    fun wipeState()

    // ---- word lists
    val contentDir: ContentDir
    /** A list that ships inside the app ("level-3.csv"), or null. */
    fun bundled(name: String): String?
    /** The published levels tab the lists are downloaded from; empty = only the lists inside the app. */
    val contentUrl: String

    // ---- sound
    val voice: Voice
    /** Whether "say it" questions can listen on this phone. */
    val canRecognizeSpeech: Boolean

    /** What the learner calls this device, for text like "Your progress is saved on this phone". */
    val device: String get() = "phone"

    // ---- the daily reminder
    /** Whether this device can remind the learner at all; a computer can't, so the reminder settings are hidden. */
    val hasReminders: Boolean get() = true
    fun scheduleReminder(on: Boolean, hour: Int)
    fun canNotify(): Boolean
    fun openNotificationSettings()
    /** Shows a reminder now; false if notifications are off. */
    fun sendTestReminder(): Boolean

    // ---- sharing, rating and Ella
    /** Opens the share sheet; false if nothing could take it. */
    fun share(s: Share): Boolean
    fun rateOnStore()
    /** Whether Home shows the quiet "Rate on Play" card (see domain/RateAsk): only where there's a Play listing. */
    val asksForRating: Boolean get() = false
    /** Whether this phone can open Ella (or her store page); when not, Word Power doesn't offer her. */
    val canOpenElla: Boolean
    /** Opens Ella, ideally straight into a talk about [words]. Returns how it opened, for analytics. */
    fun openElla(words: List<String>, lang: String?): String
    /** Whether this phone can get Grammar Power (Google Play); when not, Word Power doesn't offer it. */
    val canOpenGrammarPower: Boolean get() = false
    /** Whether Grammar Power is installed, so a card says "Open" rather than "Get". */
    fun hasGrammarPower(): Boolean = false
    /**
     * Opens Grammar Power at [lessonUri] (`grammarpower://lesson/…`); a version too old for that link just opens,
     * and without the app, [storeUrl]. Returns how it opened ("lesson", "app", "store"), for analytics.
     */
    fun openGrammarPower(lessonUri: String?, storeUrl: String): String { openUrl(storeUrl); return "store" }
    fun openUrl(url: String)

    /**
     * A text from the app's licences folder ("voice", "gpl-3.0"…); "" where the app has none. Only Android has them:
     * the NavGurukul voice and its engine are only in the Android app.
     */
    fun licence(name: String): String = ""

    // ---- feedback (Settings > Send feedback)
    /** "Word Power 1.2.3 · Android 15 · Google Pixel 8": added to feedback when the learner leaves it on. */
    val deviceLine: String get() = "Word Power $versionName"

    /** Hands the home-screen widget its words ([org.navgurukul.wordpower.domain.WidgetDays] text). No widget: nothing. */
    fun updateWidget(text: String) {}
    /** Opens the phone's email app with a message ready to send; false if there is none. */
    fun sendEmail(to: String, subject: String, body: String): Boolean {
        openUrl("mailto:$to?subject=${mailtoEncode(subject)}&body=${mailtoEncode(body)}")
        return true
    }

    // ---- anonymous usage analytics (never what a learner typed or said)
    /** Whether this app sends usage stats at all; when not, the setting for them is hidden. */
    val hasAnalytics: Boolean get() = true
    fun event(name: String, params: List<Pair<String, Any>> = emptyList())
    fun property(name: String, value: String?)
    var analyticsOn: Boolean
}

/** The phone's text-to-speech voice. */
/** The accent code of the NavGurukul voice: our own Indian voice, the default on Android (Settings > Sound). */
const val NAVGURUKUL_VOICE_CODE = "navgurukul"

interface Voice {
    val ready: Boolean
    var slow: Boolean
    fun say(text: String)
    /** Reads several lines one after another, with a short pause between them. */
    fun sayAll(lines: List<String>)
    fun stop()
    fun shutdown()

    /**
     * The voices the learner may pick in Settings: [NAVGURUKUL_VOICE_CODE] or a phone accent as a language tag ("en-IN",
     * "en-US", "en-GB"); the first is the default. Empty (the
     * default) where the device offers no choice, and Settings then shows none.
     */
    val accents: List<String> get() = emptyList()
    /** The picked accent; "" is the app's usual voice (the first of [accents], else Indian English). */
    var accent: String
        get() = ""
        set(_) {}
    /** Whether [accent]'s voice is on this device now, so it can speak without a download. */
    fun installed(accent: String): Boolean = true
    /** Whether [accent]'s voice is still being downloaded by the app (the NavGurukul voice right after install). */
    fun arriving(accent: String): Boolean = false
    /** Opens the device's text-to-speech settings, where more voices can be installed. */
    fun openSettings() {}
}

/** For blocking work such as downloads. */
internal expect val ioDispatcher: CoroutineDispatcher

/** Percent-encodes text for a mailto: link (RFC 6068): everything but unreserved characters. */
fun mailtoEncode(text: String): String = buildString {
    text.encodeToByteArray().forEach { b ->
        val c = b.toInt() and 0xFF
        if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c.toChar() in "-._~") append(c.toChar())
        else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
    }
}
