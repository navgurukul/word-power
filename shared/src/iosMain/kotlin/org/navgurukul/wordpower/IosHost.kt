package org.navgurukul.wordpower

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.navgurukul.wordpower.data.ContentDir
import org.navgurukul.wordpower.domain.Codec
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Days
import org.navgurukul.wordpower.domain.EllaLink
import org.navgurukul.wordpower.domain.LearnerState
import org.navgurukul.wordpower.domain.NudgeFacts
import org.navgurukul.wordpower.domain.Nudges
import org.navgurukul.wordpower.domain.Share
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.Foundation.NSDateComponents
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject
import kotlin.time.Clock
import kotlin.time.Instant

/** The downloaded word lists, as files in the app's own folder. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosDir(private val path: String) : ContentDir {
    private val fm = NSFileManager.defaultManager
    init { fm.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null) }
    private fun at(name: String) = "$path/$name"
    override fun read(name: String): String? = NSString.stringWithContentsOfFile(at(name), NSUTF8StringEncoding, null)
    override fun write(name: String, text: String) {
        if (!NSString.create(string = text).writeToFile(at(name), atomically = true, encoding = NSUTF8StringEncoding, error = null)) error("Couldn't save $name")
    }
    override fun exists(name: String) = fm.fileExistsAtPath(at(name))
    override fun replace(from: String, to: String) {
        if (fm.fileExistsAtPath(at(to))) fm.removeItemAtPath(at(to), null)
        if (!fm.moveItemAtPath(at(from), at(to), null)) error("Couldn't save $to")
    }
}

/** The iPhone's own voice, in Indian English where it has one. */
@OptIn(ExperimentalForeignApi::class)
class IosVoice : Voice {
    private val synth = AVSpeechSynthesizer()
    private val voice = AVSpeechSynthesisVoice.voiceWithLanguage("en-IN") ?: AVSpeechSynthesisVoice.voiceWithLanguage("en-US")
    override val ready = true
    override var slow = false

    init {
        // Speak even when the ring switch is on silent, as a learning app should.
        runCatching { AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null) }
    }

    private fun utterance(text: String, pause: Double) = AVSpeechUtterance.speechUtteranceWithString(text).also {
        it.voice = voice
        it.rate = if (slow) 0.36f else 0.46f
        it.preUtteranceDelay = pause
    }

    override fun say(text: String) = sayAll(listOf(text))
    override fun sayAll(lines: List<String>) {
        stop()
        runCatching { AVAudioSession.sharedInstance().setActive(true, null) }
        lines.forEachIndexed { i, t -> synth.speakUtterance(utterance(t, if (i == 0) 0.0 else 0.45)) }
    }
    override fun stop() { synth.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) }
    override fun shutdown() = stop()
}

/** Shows Word Power's own reminders even while it is open, as a banner. */
private class ForegroundBanners : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) = withCompletionHandler(UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound)
}

/**
 * Word Power on iPhone: what the shared app needs from the phone.
 *
 * The daily reminder is a week of local notifications, one a day at the chosen hour, set again whenever
 * the app opens or is put away, so a day already practised is skipped and the messages stay fresh.
 */
@OptIn(ExperimentalForeignApi::class)
class IosHost : Host {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private val banners = ForegroundBanners()
    private var notifyAllowed = false

    init {
        center.delegate = banners
        refreshPermission()
        val nc = NSNotificationCenter.defaultCenter
        nc.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ -> refreshPermission(); rearm() }
        nc.addObserverForName(UIApplicationWillResignActiveNotification, null, NSOperationQueue.mainQueue) { _ -> rearm() }
    }

    override val versionName: String = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""
    override val storeName: String? = null

    override fun loadState(): String? = defaults.stringForKey("state")
    override fun saveState(text: String) = defaults.setObject(text, "state")
    override fun wipeState() { defaults.removeObjectForKey("state"); defaults.removeObjectForKey(NEXT_NUDGE) }

    override val contentDir: ContentDir = IosDir(
        (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/content",
    )
    override fun bundled(name: String): String? {
        val path = NSBundle.mainBundle.pathForResource(name.substringBeforeLast('.'), name.substringAfterLast('.'), "content") ?: return null
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
    }
    override val contentUrl: String = NSBundle.mainBundle.objectForInfoDictionaryKey("WordPowerContentURL") as? String ?: ""

    override val voice: Voice = IosVoice()
    override val canRecognizeSpeech = false

    // ---- the daily reminder

    private fun refreshPermission() {
        center.getNotificationSettingsWithCompletionHandler { s ->
            val st = s?.authorizationStatus
            notifyAllowed = st == UNAuthorizationStatusAuthorized || st == UNAuthorizationStatusProvisional || st == UNAuthorizationStatusEphemeral
        }
    }

    private fun rearm() {
        val st = Codec.decode(loadState())
        scheduleReminder(st.reminderOn, st.reminderHour, st)
    }

    override fun scheduleReminder(on: Boolean, hour: Int) = scheduleReminder(on, hour, Codec.decode(loadState()))

    private fun scheduleReminder(on: Boolean, hour: Int, st: LearnerState) {
        center.removePendingNotificationRequestsWithIdentifiers((0 until DAYS).map { "daily-$it" })
        if (!on || st.language == null) return
        val zone = TimeZone.currentSystemDefault()
        val now = Clock.System.now().toEpochMilliseconds()
        val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
        var next = defaults.integerForKey(NEXT_NUDGE).toInt()
        for (i in 0 until DAYS) {
            val day = today.plus(i, DateTimeUnit.DAY)
            val at = LocalDateTime(day, LocalTime(hour, 0)).toInstant(zone).toEpochMilliseconds()
            if (at <= now) continue
            if (i == 0 && st.streakLast == Days.key(now)) continue // already practised today
            val dayStart = day.atStartOfDayIn(zone).toEpochMilliseconds()
            val facts = NudgeFacts(
                // Tomorrow's streak is still alive only if today was practised; later days are set again when the app opens.
                streak = when { i == 0 -> st.currentStreak(Days.key(now), Days.key(now - DAY_MS)); i == 1 && st.streakLast == Days.key(now) -> st.streak; else -> 0 },
                due = st.dueWords(at).size,
                word = st.wordOfTheDay(Days.key(dayStart + DAY_MS / 2)),
                learned = st.cards.size,
            )
            val (nudge, after) = Nudges.pick(next, facts)
            next = after
            val content = UNMutableNotificationContent().apply {
                setTitle(nudge.title); setBody(nudge.body); setSound(UNNotificationSound.defaultSound)
            }
            val parts = NSDateComponents().apply { year = day.year.toLong(); month = day.month.ordinal.toLong() + 1; this.day = day.day.toLong(); this.hour = hour.toLong(); minute = 0 }
            val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(parts, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("daily-$i", content, trigger), null)
        }
    }

    override fun canNotify() = notifyAllowed
    override fun openNotificationSettings() = openUrl(UIApplicationOpenSettingsURLString)
    override fun sendTestReminder(): Boolean {
        if (!notifyAllowed) return false
        val st = Codec.decode(loadState())
        val now = Clock.System.now().toEpochMilliseconds()
        val facts = NudgeFacts(st.currentStreak(Days.key(now), Days.key(now - DAY_MS)), st.dueWords(now).size, st.wordOfTheDay(Days.key(now)), st.cards.size)
        val (nudge, next) = Nudges.pick(defaults.integerForKey(NEXT_NUDGE).toInt(), facts)
        defaults.setInteger(next.toLong(), NEXT_NUDGE)
        val content = UNMutableNotificationContent().apply { setTitle(nudge.title); setBody(nudge.body); setSound(UNNotificationSound.defaultSound) }
        center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier("test", content, UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(1.0, false)), null)
        return true
    }

    // ---- sharing, rating and Ella

    private fun top(): UIViewController? {
        var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (vc?.presentedViewController != null) vc = vc.presentedViewController
        return vc
    }

    override fun share(s: Share): Boolean {
        val vc = top() ?: return false
        val sheet = UIActivityViewController(listOf(s.text), null)
        sheet.popoverPresentationController?.sourceView = vc.view
        vc.presentViewController(sheet, animated = true, completion = null)
        return true
    }
    override fun rateOnStore() {}

    override val canOpenElla: Boolean
        get() = NSURL.URLWithString("ellatutor://practice/words")?.let { UIApplication.sharedApplication.canOpenURL(it) } ?: false
    override fun openElla(words: List<String>, lang: String?): String {
        val url = NSURL.URLWithString(EllaLink.uri(words, lang)) ?: return "failed"
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>(), null)
        return "practice"
    }
    override fun openUrl(url: String) {
        NSURL.URLWithString(url)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) }
    }

    // ---- analytics: none on iPhone yet; the switch is kept so the choice carries over.
    override fun event(name: String, params: List<Pair<String, Any>>) {}
    override fun property(name: String, value: String?) {}
    override var analyticsOn: Boolean
        get() = defaults.objectForKey(ANALYTICS) == null || defaults.boolForKey(ANALYTICS)
        set(v) = defaults.setBool(v, ANALYTICS)

    private companion object {
        const val DAYS = 7
        const val NEXT_NUDGE = "nextNudge"
        const val ANALYTICS = "analyticsOn"
    }
}
