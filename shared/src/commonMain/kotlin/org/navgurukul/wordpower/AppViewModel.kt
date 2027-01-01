package org.navgurukul.wordpower

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.navgurukul.wordpower.data.ContentRepo
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.SyncResult
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*
import kotlin.random.Random
import kotlin.time.Clock

/** Word Power on a computer: the landing page's section with the browser app and the Windows and Linux downloads. */
const val COMPUTER_URL = "https://vocab.navgurukul.org/#computer"

enum class Tab { HOME, WORDS, PROGRESS }

sealed interface Screen {
    data object ChooseLanguage : Screen
    /** The picture tour of how Word Power works: on first run, and from the ⓘ button. */
    data class Tour(val firstRun: Boolean) : Screen
    data object Welcome : Screen
    data object Settings : Screen
    /** Send feedback (from Settings): opens the email app addressed to the feedback inbox. */
    data object Feedback : Screen
    data object Main : Screen
    /** One topic group of the learner's level: its learned words and a button to practise it. */
    data class Topic(val group: String) : Screen
    data object LevelCheck : Screen
    data class LevelCheckDone(val known: Int, val level: Int, val asked: Int) : Screen
    /** The list of levels, to pick one: from the welcome screen, or from settings to move up or down. */
    data class ChooseLevel(val fromSettings: Boolean) : Screen
    data object Study : Screen
    /** The 60-second speed round, and its result. */
    data object Speed : Screen
    data class SpeedDone(val score: Int, val answered: Int, val best: Int, val newBest: Boolean, val missed: List<String>) : Screen
    data class Done(val summary: Summary, val newBadges: List<Milestone> = emptyList()) : Screen
}

data class Question(
    val item: Item,
    val type: QType?,          // null for a new-word introduction
    val options: List<Word> = emptyList(),
    val example: Example? = null,
    val label: String,
    /** Yes/no question: the word whose meaning is shown next to the asked word. */
    val shown: Word? = null,
    /** Letter tiles to build the word from. */
    val tiles: List<Char> = emptyList(),
    /** Letters with gaps, "b _ r r _ w". */
    val pattern: String? = null,
)

/** Where the word lists stand: shown on the level screens and in settings. */
data class ContentStatus(val busy: Boolean = false, val note: String? = null, val failed: Boolean = false)

data class Feedback(
    val ok: Boolean,
    val note: String? = null,
    val ownSentence: String? = null,
    val status: String,
    val chosenWrong: String? = null,
)

/** Everything a screen shows or does. Platform-free: [host] is the phone (Android or iPhone). */
class AppViewModel(private val host: Host) : ViewModel() {
    private val speaker = host.voice
    private val rnd = Random(Clock.System.now().toEpochMilliseconds())
    var clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }

    /** Word lists: the last download, else the copy inside the app. Loaded before anything reads [WordBank]. */
    val content = ContentRepo(host.contentDir, bundled = host::bundled, manifestUrl = host.contentUrl).also { it.loadWordBank() }
    var contentStatus by mutableStateOf(ContentStatus()); private set
    /** Whether this phone has a speech recogniser, for the "say it" questions. */
    val canSpeak: Boolean = host.canRecognizeSpeech

    var state: LearnerState = Codec.decode(host.loadState()); private set
    /** Bumped whenever [state] changes so the UI recomposes. */
    var tick by mutableIntStateOf(0); private set

    var screen by mutableStateOf(initialScreen()); private set
    /** What the last session was about, for "Speak with Ella" on the summary. */
    var sessionWords: List<String> = emptyList(); private set

    init {
        speaker.slow = state.slowSpeech
        if (state.accent.isNotEmpty()) speaker.accent = state.accent
        // One more open, for the "Rate on Play" card. Saved straight away so a closed app still counts it, but only
        // over an existing save: a first visit must not create one (the web landing page reads a save as "returning").
        state.opens++
        if (!host.loadState().isNullOrBlank()) host.saveState(Codec.encode(state))
    }
    var tab by mutableStateOf(Tab.HOME)

    // practice session
    var engine: SessionEngine? = null; private set
    var question by mutableStateOf<Question?>(null); private set
    var feedback by mutableStateOf<Feedback?>(null); private set
    var hint by mutableStateOf<String?>(null); private set
    var inputError by mutableStateOf<String?>(null); private set
    var knowCheck by mutableStateOf(false); private set
    var knowResult by mutableStateOf<Boolean?>(null); private set
    private var hintUsed = false
    private var shownAt = 0L

    // level check
    var placement by mutableStateOf<Placement?>(null); private set
    var placementOptions by mutableStateOf<List<Word>>(emptyList()); private set

    val language: Language? get() = state.language

    private fun initialScreen(): Screen = when {
        state.language == null -> Screen.ChooseLanguage
        !state.tourSeen -> Screen.Tour(firstRun = true)
        needsStart() -> Screen.Welcome
        else -> Screen.Main
    }
    private fun needsStart() = !state.placed && state.cards.isEmpty()

    private fun changed() { host.saveState(Codec.encode(state)); tick++; refreshWidget() }

    private var widgetText: String? = null
    /** Gives the home-screen widget this week's words, when they changed. */
    fun refreshWidget() {
        val text = WidgetDays.encode(WidgetDays.build(state, now()))
        if (text != widgetText) { widgetText = text; host.updateWidget(text) }
    }
    init { refreshWidget() }
    private fun track(name: String, vararg params: Pair<String, Any>) = host.event(name, params.toList())
    fun now() = clock()
    fun today() = Days.key(now())
    private var shownDay = today()
    /** The app stayed open past midnight, or came back the next morning: draw the screens again for the new day. */
    fun noticeNewDay() { if (today() != shownDay) { shownDay = today(); tick++; refreshWidget() } }
    fun say(text: String) = speaker.say(text)
    fun sayAll(lines: List<String>) = speaker.sayAll(lines)
    /** Reads lines on its own only when the learner has auto-play on. */
    fun autoSay(lines: List<String>) { if (state.autoPlay) speaker.sayAll(lines) }
    fun stopSpeaking() = speaker.stop()

    // ---------- onboarding ----------
    fun chooseLanguage(lang: Language) {
        require(lang.available)
        val changedLang = state.language != lang
        state.language = lang; changed()
        track("language_chosen", "language" to lang.code, "from_settings" to languageFromSettings)
        host.property("language", lang.code)
        // The first choice of language fetches the level test; a change re-fetches the learner's own level too.
        if (changedLang || !content.hasDownloaded(ContentRepo.PLACEMENT)) {
            syncLists(listOfNotNull(ContentRepo.PLACEMENT, state.level.takeIf { it > 0 }?.let(ContentRepo::levelFile)))
        }
        // On first run the language screen also says, in three lines, how Word Power works: that replaces the
        // five-page tour (still open from the ⓘ button), so the learner reaches the level step one screen sooner.
        if (!state.tourSeen && !languageFromSettings) {
            state.tourSeen = true; changed()
            track("tutorial_complete", "kind" to "short")
        }
        screen = when {
            languageFromSettings -> { languageFromSettings = false; Screen.Settings }
            !state.tourSeen -> Screen.Tour(firstRun = true)
            needsStart() -> Screen.Welcome
            else -> Screen.Main
        }
    }
    fun openTour() { screen = Screen.Tour(firstRun = false) }
    fun finishTour() {
        val first = (screen as? Screen.Tour)?.firstRun == true
        if (!state.tourSeen) { state.tourSeen = true; changed() }
        if (first) track("tutorial_complete")
        screen = if (first && needsStart()) Screen.Welcome else Screen.Main
    }
    fun openSettings() { screen = Screen.Settings }
    fun openFeedback() { screen = Screen.Feedback }
    val deviceLine: String get() = host.deviceLine
    /** Opens the email app with the feedback ready; false if the phone has none. */
    fun sendFeedback(kind: String, subject: String, body: String, includeDevice: Boolean): Boolean {
        track("feedback_send", "kind" to kind.lowercase().replace(' ', '_'), "device" to includeDevice)
        return host.sendEmail(org.navgurukul.wordpower.ui.AppFeedback.ADDRESS, subject, body)
    }
    fun openWelcome() { screen = Screen.Welcome }
    private var languageFromSettings = false
    fun openLanguagePicker(fromSettings: Boolean = false) { languageFromSettings = fromSettings; screen = Screen.ChooseLanguage }
    /** Opens the list of levels. */
    fun openLevels(fromSettings: Boolean) { screen = Screen.ChooseLevel(fromSettings) }

    /** The learner picks a level (or moves up or down from settings): its words are downloaded and new words come from it. */
    fun chooseLevel(n: Int, fromSettings: Boolean = (screen as? Screen.ChooseLevel)?.fromSettings == true) {
        val lv = n.coerceIn(WordBank.levelNumbers.minOrNull() ?: 1, WordBank.maxLevel)
        val firstSetup = needsStart() && !fromSettings
        state.level = lv; state.placed = true; changed()
        // Replaces the old "skip the level check" event: the learner chose a level themselves.
        track("level_chosen", "level" to lv, "from_settings" to fromSettings)
        syncLists(listOf(ContentRepo.levelFile(lv)))
        when {
            fromSettings -> screen = Screen.Settings
            firstSetup -> startFirstSession("Your level: ${WordBank.level(lv).title}. You can change it any time in Settings.")
            else -> goHome()
        }
    }

    /** Shown once, above the first card of a learner's first session. */
    var levelNote by mutableStateOf<String?>(null); private set
    private var pendingLevelNote: String? = null
    /** Setup is done: the first daily session opens at once, with a line saying which level it's from. */
    private fun startFirstSession(note: String) {
        pendingLevelNote = note
        startSession()
        if (screen != Screen.Study) pendingLevelNote = null
    }

    /** Re-downloads the learner's lists now (the "Update words" button). */
    fun refreshWords() = syncLists(listOfNotNull(ContentRepo.PLACEMENT, ContentRepo.levelFile(state.activeLevel)))

    /**
     * Downloads [names] in the background, then reloads the word bank. Failing is fine: the lists already on
     * the phone stay in use, so learning never waits for the internet.
     */
    private fun syncLists(names: List<String>) {
        if (!content.configured) return
        val lang = state.language?.code.orEmpty()
        contentStatus = ContentStatus(busy = true, note = "Downloading your words…")
        viewModelScope.launch {
            val r = withContext(ioDispatcher) { content.sync(names, lang) }
            // A practice session holds words from the current lists, and a new list may have dropped one: swap the lists
            // in only when no session is open (a learner's first session starts before its level's download ends).
            if (r is SyncResult.Updated) { if (engine == null) withContext(ioDispatcher) { content.loadWordBank() } else reloadWords = true }
            contentStatus = when (r) {
                is SyncResult.Updated -> ContentStatus(note = "Words up to date")
                is SyncResult.Failed -> ContentStatus(note = "Couldn't download new words, so you're using the words already on your phone. They'll update next time you're online.", failed = true)
                SyncResult.NotConfigured -> ContentStatus()
            }
            tick++
        }
    }
    /** Opens one topic of the learner's level. */
    fun openTopic(group: String) { screen = Screen.Topic(group); track("topic_open", "group" to group) }
    fun goHome(t: Tab = Tab.HOME) { reloadIfWaiting(); tab = t; screen = Screen.Main; tick++ }
    /** Lists downloaded during a session, waiting for it to end. */
    private var reloadWords = false
    private fun reloadIfWaiting() { if (reloadWords && engine == null) { reloadWords = false; content.loadWordBank() } }

    // ---------- level check ----------
    fun startLevelCheck() {
        val p = Placement(content.placementWords(), rnd); placement = p
        track("level_check_start", "first_time" to !state.placed)
        if (p.done) { finishLevelCheck(p); return }
        placementOptions = optionsFor(p.current!!.word)
        screen = Screen.LevelCheck
        say(p.current!!.word)
    }
    fun answerLevelCheck(chosen: String?) {
        val p = placement ?: return
        p.answer(chosen)
        if (p.done) finishLevelCheck(p) else {
            placementOptions = optionsFor(p.current!!.word)
            placement = p; tick++
            say(p.current!!.word)
        }
    }
    private fun finishLevelCheck(p: Placement) {
        val firstSetup = needsStart()
        val lv = p.apply(state, now(), rnd); changed()
        track("level_check_done", "known" to p.right.size, "asked" to p.asked, "level" to lv)
        placement = null
        syncLists(listOf(ContentRepo.levelFile(lv)))
        // The first time, the result is a line on the first card, not a screen with a button to press.
        if (firstSetup) startFirstSession(
            "Your level: ${WordBank.level(lv).title}." +
                (if (p.right.isNotEmpty()) " You knew ${p.right.size} of the ${p.asked} words." else "") +
                " You can change it any time in Settings.",
        ) else screen = Screen.LevelCheckDone(p.right.size, lv, p.asked)
    }
    fun quitLevelCheck() { placement = null; screen = if (state.placed || state.cards.isNotEmpty()) Screen.Main else Screen.Welcome }

    private fun optionsFor(w: String): List<Word> =
        SessionEngine(state, clock, rnd, { speaker.ready }).options(w)

    // ---------- practice ----------
    fun startSession(extraNew: Int = 0, only: List<String>? = null, group: String? = null) {
        reloadIfWaiting()
        val e = SessionEngine(state, clock, rnd, { speaker.ready }, { canSpeak })
        badgesBefore = Growth.earned(state)
        if (!e.start(extraNew, only = only, group = group)) { goHome(); return }
        engine = e; screen = Screen.Study
        // Not "session_start": Firebase and GA send an event of their own by that name on every app start, so the two would
        // mix (the desktop app had to send it as "wp_session_start"). Renamed 19 Dec 2026; see store/funnel.md.
        track("practice_start", "kind" to when { group != null -> "topic"; only != null -> "tricky"; extraNew > 0 -> "extra"; else -> "daily" }, "sessions_before" to state.sessionsDone)
        loadQuestion()
    }

    private fun loadQuestion() {
        val e = engine ?: return
        feedback = null; hint = null; inputError = null; hintUsed = false; knowCheck = false; knowResult = null
        levelNote = pendingLevelNote; pendingLevelNote = null
        spokenTries = 0; spokenHeard = null
        val item = e.current ?: run { finishSession(); return }
        val w = item.word
        shownAt = now()
        if (item.kind == Kind.INTRO) {
            question = Question(item, null, label = "New word")
            return
        }
        val type = e.pickType(w)
        val p = e.progress.getValue(w)
        val label = if (p.isNew) "New word" else "Reviewing · " + Scheduler.STAGE_NAMES[Scheduler.stage(state.cards[w])]
        val opts = when (type) {
            QType.RECOG, QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.LISTEN_MCQ -> e.options(w)
            QType.PICTURE_MCQ -> e.pictureOptions(w)
            else -> emptyList()
        }
        val ex = if (type == QType.CLOZE_MCQ || type == QType.CLOZE_TYPE) e.exampleFor(w, type) else null
        question = Question(
            item, type, opts, ex, label,
            shown = if (type == QType.TRUE_FALSE) e.trueFalseShown(w) else null,
            tiles = if (type == QType.SPELL_TILES) e.tiles(w, decoys = if (p.isNew) 0 else 2) else emptyList(),
            pattern = if (type == QType.GAPS_TYPE) e.gapsPattern(w) else null,
        )
        // The question is the sound, so it plays even with auto-play off.
        if (type == QType.LISTEN_TYPE || type == QType.LISTEN_MCQ) say(w)
    }

    fun introDone() { engine?.advance(); loadQuestion() }
    fun next() { engine?.advance(); loadQuestion() }

    fun choose(option: String) {
        val q = question ?: return
        if (feedback != null) return
        val w = q.item.word
        val ok = option == w
        val out = engine!!.grade(w, if (ok) Grade.GOOD else Grade.AGAIN)
        changed()
        feedback = Feedback(ok, status = statusFor(w, ok, out), chosenWrong = if (ok) null else option)
    }

    /** Yes/no question: [yes] is the learner's answer to "does the word mean this?". */
    fun answerTrueFalse(yes: Boolean) {
        val q = question ?: return
        if (feedback != null) return
        val w = q.item.word
        val truth = q.shown?.word == w || q.shown?.meaningIn(language) == WordBank[w].meaningIn(language)
        val ok = yes == truth
        val out = engine!!.grade(w, if (ok) Grade.GOOD else Grade.AGAIN)
        changed()
        val note = if (truth) "Yes, “$w” means this." else "No: that meaning is “${q.shown!!.word}”."
        feedback = Feedback(ok, note, status = statusFor(w, ok, out))
    }

    /** Letter tiles: [built] is the word the learner put together. */
    fun submitSpelling(built: String) {
        val q = question ?: return
        if (feedback != null) return
        val w = q.item.word
        val ok = Answers.norm(built) == Answers.norm(w)
        val out = engine!!.grade(w, if (!ok) Grade.AGAIN else if (hintUsed) Grade.HARD else Grade.GOOD)
        changed()
        feedback = Feedback(ok, if (ok) null else "You made “$built”.", status = statusFor(w, ok, out))
    }

    /** Speaking: [heard] is what the speech recogniser understood (its guesses, best first). */
    var spokenTries by mutableIntStateOf(0); private set
    var spokenHeard by mutableStateOf<String?>(null); private set
    fun submitSpoken(heard: List<String>) {
        val q = question ?: return
        if (feedback != null) return
        val w = WordBank[q.item.word]
        val forms = w.alt + w.examples.map { Example.parse(it).form.lowercase() }
        if (Answers.checkSpoken(heard, w.word, forms)) {
            val out = engine!!.grade(w.word, if (spokenTries == 0 && !hintUsed) Grade.GOOD else Grade.HARD); changed()
            feedback = Feedback(true, "We heard “${w.word}”.", status = statusFor(w.word, true, out))
            return
        }
        spokenTries++
        spokenHeard = heard.firstOrNull()?.takeIf { it.isNotBlank() }
        // Two misses may just be the microphone or an accent: show the word and count it as hard, not forgotten.
        if (spokenTries >= 3) {
            val out = engine!!.grade(w.word, Grade.HARD); changed()
            feedback = Feedback(true, "The word is “${w.word}”. Say it a few more times along with the audio.", status = statusFor(w.word, true, out))
        }
    }
    /** The learner can't speak right now (or the recogniser failed): ask the word another way. */
    fun cantSpeak() {
        val q = question ?: return
        if (feedback != null) return
        question = q.copy(type = QType.DEF_TYPE)
    }

    fun showHint() {
        val q = question ?: return
        hintUsed = true
        val w = WordBank[q.item.word]
        hint = if (q.type == QType.LISTEN_TYPE || q.type == QType.LISTEN_MCQ) "Meaning: ${w.meaningIn(language)}"
        else if (q.type == QType.SPEAK) "Starts with “${w.word.first()}”, ${w.word.length} letters." else {
            val target = q.example?.form ?: w.word
            "Starts with “${target.first()}”, ${target.length} letters."
        }
    }

    fun submitTyped(text: String) {
        val q = question ?: return
        if (feedback != null || text.isBlank()) return
        val w = WordBank[q.item.word]
        val isCloze = q.type == QType.CLOZE_TYPE
        val target = if (isCloze) q.example!!.form.lowercase() else w.word
        val secs = (now() - shownAt) / 1000.0
        // Shown letters are a help, so a gaps answer is never graded as "easy".
        val r = Answers.checkTyped(text, target, w.word, w.alt, hintUsed, secs, isCloze)
            .let { if (q.type == QType.GAPS_TYPE && it.grade == Grade.EASY) it.copy(grade = Grade.GOOD) else it }
        val out = engine!!.grade(w.word, r.grade)
        changed()
        val note = when {
            r.grade == Grade.AGAIN -> "You wrote “${text.trim()}”."
            r.note == Note.WRONG_FORM -> "Right word! In this sentence it's “$target”."
            r.note == Note.TYPO -> "Almost: check the spelling, “$target”."
            else -> null
        }
        feedback = Feedback(r.grade > Grade.AGAIN, note, status = statusFor(w.word, r.grade > Grade.AGAIN, out))
    }

    fun submitSentence(text: String) {
        val q = question ?: return
        if (feedback != null) return
        val w = WordBank[q.item.word]
        val forms = w.alt + w.examples.map { Example.parse(it).form.lowercase() }
        when (Answers.checkSentence(text, w.word, forms)) {
            SentenceResult.MISSING_WORD -> inputError = "Your sentence needs the word “${w.word}” in it."
            SentenceResult.TOO_SHORT -> inputError = "Try a longer sentence, at least 4 words."
            SentenceResult.OK -> {
                inputError = null
                val out = engine!!.grade(w.word, Grade.GOOD); changed()
                feedback = Feedback(true, ownSentence = text.trim(), status = statusFor(w.word, true, out))
            }
        }
    }

    fun dontKnow() {
        val q = question ?: return
        if (feedback != null) return
        val out = engine!!.grade(q.item.word, Grade.AGAIN); changed()
        feedback = Feedback(false, status = statusFor(q.item.word, false, out))
    }

    fun startKnowCheck() { knowCheck = true; knowResult = null }
    fun submitKnowCheck(text: String) {
        val q = question ?: return
        if (knowResult != null || text.isBlank()) return
        val w = WordBank[q.item.word]
        val ex = Example.parse(w.examples[1])
        val ok = Answers.norm(text) in (listOf(ex.form, w.word) + w.alt).map(Answers::norm)
        engine!!.knowIt(w.word, ok); changed()
        knowResult = ok
    }

    private fun statusFor(w: String, ok: Boolean, out: GradeOutcome): String {
        val p = engine!!.progress.getValue(w)
        val c = state.cards[w]
        return when {
            p.isNew && ok && out.graduated && c != null -> "Learned! You'll see it again ${Scheduler.whenText(c.due, now())}."
            !p.isNew && ok && c != null && p.errors == 0 -> "${Scheduler.STAGE_NAMES[Scheduler.stage(c)]} · next review ${Scheduler.whenText(c.due, now())}"
            !ok -> "It will come back in a few cards so you can get it right today."
            else -> ""
        }
    }

    fun endSession() {
        val e = engine ?: return goHome()
        if (e.answered > 0) finishSession() else { track("session_quit_empty"); engine = null; question = null; goHome() }
    }

    private fun finishSession() {
        val e = engine!!
        val s = e.finish()
        state.sessionsDone++
        changed()
        sessionWords = (e.learned + e.reviewed).distinct()
        engine = null; question = null; feedback = null
        val badges = Growth.newBadges(badgesBefore, state)
        track(
            "session_complete", "learned" to s.learned.size, "reviewed" to s.reviewed.size, "accuracy" to s.accuracy,
            "streak" to s.streak, "sessions_done" to state.sessionsDone, "words_total" to state.cards.size,
        )
        // Once per learner (per browser or phone): the web app's Google Ads conversion. See store/web.md.
        if (state.sessionsDone == 1) track("first_session_complete", "learned" to s.learned.size, "accuracy" to s.accuracy)
        badges.forEach { track("unlock_achievement", "achievement_id" to it.title) }
        screen = Screen.Done(s, badges)
    }

    // ---------- growth: sharing and rating ----------
    private var badgesBefore: Set<String> = emptySet()
    /** Opens the share sheet with a picture card and the app's Play link; returns false if nothing could take it. */
    fun share(s: Share): Boolean {
        state.shares++; changed(); track("share", "content_type" to s.kind)
        return host.share(Growth.forLearner(s, language))
    }
    /** The quiet "Rate on Play" card on Home: only where the app has a Play listing (Android), see [RateAsk]. */
    val showRateCard: Boolean get() = host.asksForRating && state.rateAsk.shouldAsk
    fun rateCardShown() = track("rate_card_shown", "opens" to state.opens, "sessions_done" to state.sessionsDone)
    fun rateFromCard() { track("rate_card_rate"); state.rated = true; changed(); host.rateOnStore() }
    fun rateLater() {
        track("rate_card_later", "times" to state.rateNotNow + 1)
        state.rateNotNow++; state.rateNextAt = state.opens + RateAsk.WAIT_OPENS; changed()
    }
    // ---------- saved words ----------
    fun isSaved(word: String) = word in state.saved
    fun toggleSaved(word: String) {
        val on = state.saved.add(word)
        if (!on) state.saved.remove(word)
        track(if (on) "word_save" else "word_unsave", "word" to word)
        changed()
    }

    // ---------- a word opened from outside (the home-screen widget) ----------
    /** A word to open in its sheet on Home; the main screen shows it and clears it. */
    var wordToOpen by mutableStateOf<String?>(null)
    fun openWordFromOutside(word: String, source: String) {
        if (!WordBank.has(word)) return
        track("word_open_outside", "source" to source)
        if (screen == Screen.Main || screen is Screen.Done || screen is Screen.Topic) { tab = Tab.HOME; screen = Screen.Main; wordToOpen = word }
    }

    // ---------- speed round ----------
    var speed by mutableStateOf<SpeedRound?>(null); private set
    val canPlaySpeed: Boolean get() = SpeedRound.canPlay(state)
    fun startSpeedRound() {
        if (!canPlaySpeed) return
        stopSpeaking()
        speed = SpeedRound(SpeedRound.pool(state), language, rnd, now())
        track("speed_start", "words" to SpeedRound.pool(state).size)
        screen = Screen.Speed
    }
    fun answerSpeed(word: String) {
        val r = speed ?: return
        val today = today()
        if (r.answer(word, now()) != null) { state.rollDay(today); state.recordAnswer(today); tick++ }
    }
    fun nextSpeed() { speed?.next(); tick++ }
    /** Time is up, or the learner ended it: keep the best score, count the day, show the result. */
    fun finishSpeedRound() {
        // Called by the clock, End and Back: only the first call counts.
        val r = speed ?: run { if (screen == Screen.Speed) goHome(); return }
        speed = null
        if (r.answered == 0) { track("speed_quit_empty"); return goHome() }
        val newBest = r.score > state.speedBest
        if (newBest) state.speedBest = r.score
        state.recordPractice(today(), Days.key(now() - 86_400_000L))
        changed()
        track("speed_end", "score" to r.score, "answered" to r.answered, "best" to state.speedBest)
        screen = Screen.SpeedDone(r.score, r.answered, state.speedBest, newBest, r.missed.toList())
    }

    fun shareWord(word: String) {
        val w = WordBank[word]
        share(Growth.word(w.word, w.meaningIn(language), Example.parse(w.examples[0]).full))
    }
    fun rateOnStore() { track("rate_on_store"); host.rateOnStore() }
    val storeName: String? get() = host.storeName
    val versionName: String get() = host.versionName
    /** "phone" or "computer", for text about where things are kept. */
    val device: String get() = host.device
    val hasAnalytics: Boolean get() = host.hasAnalytics
    /** Whether changing level downloads that level's words (a computer has every level inside the app). */
    val downloadsLevels: Boolean get() = host.contentUrl.isNotEmpty()
    fun openUrl(url: String) = host.openUrl(url)
    /** A licence text to show in Settings; "" where there is none. */
    fun licence(name: String): String = host.licence(name)

    /** Grammar Power cards show only where Grammar Power can be installed (Google Play). */
    val showsGrammarPower: Boolean get() = host.canOpenGrammarPower
    fun hasGrammarPower(): Boolean = host.hasGrammarPower()
    /** The Grammar Power lesson that suits a topic at the learner's level. */
    fun grammarFor(group: String): GrammarLinks.Lesson? = GrammarLinks.forGroup(group, state.activeLevel)
    /** The lesson for the topic most of [words] are from (a session's words, the learner's latest words). */
    fun grammarForWords(words: List<String>): GrammarLinks.Lesson? =
        GrammarLinks.mainGroup(words.filter { WordBank.has(it) }.map { WordBank[it].group })?.let(::grammarFor)
    fun grammarForWord(word: String): GrammarLinks.Lesson? = if (WordBank.has(word)) GrammarLinks.forWord(WordBank[word], state.activeLevel) else null
    /** Opens [lesson] in Grammar Power (or Grammar Power, or its Play page); [place] says which card, for analytics and the install referrer. */
    fun openGrammarPower(lesson: GrammarLinks.Lesson?, place: String) {
        val how = host.openGrammarPower(lesson?.let(GrammarLinks::uri), GrammarLinks.storeUrl(place))
        track("cross_promo_open", "app" to "grammarpower", "place" to place, "lesson" to (lesson?.id ?: "none"), "result" to how)
    }

    // ---------- links from other NavGurukul apps (Grammar Power) ----------
    /** Opens what a `wordpower://` link asks for, when the learner is somewhere it can open; else the app opens as usual. */
    fun openLink(uri: String?) {
        val target = AppLinks.parse(uri) ?: return
        val free = screen == Screen.Main || screen is Screen.Done || screen is Screen.Topic || screen is Screen.SpeedDone
        track("link_open", "source" to AppLinks.source(uri), "kind" to if (target is AppLinks.Topic) "topic" else "word", "opened" to free)
        if (!free) return
        when (target) {
            is AppLinks.Topic -> if (Groups.of(target.group) != null) openTopic(target.group)
            is AppLinks.OneWord -> if (WordBank.has(target.word)) { tab = Tab.HOME; screen = Screen.Main; wordToOpen = target.word }
        }
    }

    // ---------- settings ----------
    fun setNewPerDay(n: Int) { state.newPerDay = n; changed() }
    fun setAutoPlay(on: Boolean) { state.autoPlay = on; changed() }
    fun setSlowSpeech(on: Boolean) { state.slowSpeech = on; speaker.slow = on; changed() }
    /** The English accents this device's voice can speak (codes such as "en-IN"); empty where there is no choice. */
    val accents: List<String> get() = speaker.accents
    /** The accent the voice speaks now ("" = never picked: the first of [accents], the NavGurukul voice on Android). */
    val accent: String get() = state.accent
    /** Whether [code] can be heard on this phone now (its voice is installed). */
    fun accentInstalled(code: String): Boolean = speaker.installed(code)
    /** Whether [code]'s voice is still downloading (the NavGurukul voice, just after install). */
    fun accentArriving(code: String): Boolean = speaker.arriving(code)
    fun setAccent(code: String) {
        state.accent = code; speaker.accent = code; changed()
        track("voice_accent", "accent" to code)
    }
    fun openVoiceSettings() = speaker.openSettings()

    /** "Sound it out": the learner tapped a word's syllables. */
    fun soundItOut(word: String) { say(word); track("sound_it_out", "syllables" to (Syllables.of(word)?.size ?: 0)) }

    /** Word Power on a computer: the web page with the Windows and Linux downloads and the web app. */
    fun openComputerVersion(place: String) { track("computer_link_open", "place" to place); host.openUrl(COMPUTER_URL) }
    fun setReminder(on: Boolean, hour: Int = state.reminderHour) {
        state.reminderOn = on; state.reminderHour = hour; state.reminderAsked = true; changed()
        host.scheduleReminder(on, hour)
        track("reminder_set", "on" to on, "hour" to hour)
        host.property("reminder", if (on) "h$hour" else "off")
    }
    /** Reminders are on by default; once Android may show them (or the learner refused), don't ask again. */
    fun reminderPermissionAnswered(granted: Boolean) {
        if (granted) { state.reminderAsked = true; changed(); track("reminder_allowed") }
        else { setReminder(false); track("reminder_declined") }
    }
    val ellaOn: Boolean get() = host.canOpenElla
    fun openElla(words: List<String>) {
        val how = host.openElla(words, language?.spokenCode)
        track("ella_open", "result" to how, "words" to words.size)
    }
    val hasReminders: Boolean get() = host.hasReminders
    fun canNotify() = host.canNotify()
    fun openNotificationSettings() = host.openNotificationSettings()
    fun sendTestReminder() = host.sendTestReminder()
    var analyticsOn by mutableStateOf(host.analyticsOn); private set
    fun setAnalytics(on: Boolean) { if (!on) track("analytics_off"); host.analyticsOn = on; analyticsOn = on }
    fun startOver() { track("start_over"); val lang = state.language; state.reset(); state.language = lang; changed(); screen = Screen.Welcome }
    /** Removes everything, including the chosen language (used by tests). */
    fun wipeAll() { host.scheduleReminder(false, 0); host.wipeState(); state = LearnerState(); engine = null; question = null; placement = null; tab = Tab.HOME; tick++; screen = Screen.ChooseLanguage }

    override fun onCleared() { speaker.shutdown() }
}
