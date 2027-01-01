package org.navgurukul.wordpower.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull
import org.navgurukul.wordpower.*
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*
import kotlin.math.roundToInt

const val PRIVACY_URL = "https://navgurukul.notion.site/Word-Power-English-Vocabulary-Privacy-Policy-42ea93c7c39181b4be86ec5acf80cbcb"

private val TabBarHeight = 64.dp

/**
 * How far the tab bar's foot floats above the screen's bottom edge, as Ella places it: 14 above Android's own
 * buttons or gesture handle; on an iPhone, sunk into most of the home indicator's inset, but never under 14.
 */
private val TabBarLift: Dp
    @Composable get() {
        val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        return if (keepsAboveNavigationBar) bar + 14.dp else (bar - 14.dp).coerceAtLeast(14.dp)
    }

/** Room under a scrolling tab page (which ends halfway down the tab bar) for its last card to rest 20 above the bar. */
internal val TabBarClearance = TabBarHeight / 2 + 20.dp

@Composable
fun App(vm: AppViewModel) {
    vm.tick // recompose on any state change
    LaunchedEffect(Unit) { while (true) { delay(30_000); vm.noticeNewDay() } }
    // Leaving a practice session closes any open keyboard.
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val hideKeyboard = rememberHideKeyboard()
    LaunchedEffect(vm.screen) {
        if (vm.screen != Screen.Study) { focus.clearFocus(force = true); keyboard?.hide(); hideKeyboard() }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ella.bg).noticePointer(), contentAlignment = Alignment.TopCenter) {
        // The tallest it has been at this width: a tablet's keyboard makes the window short, and must not turn it into a phone.
        val width = maxWidth
        val tallest = remember(width) { arrayOf(0.dp) }.also { it[0] = maxOf(it[0], maxHeight) }[0]
        val room = roomFor(width, tallest)
        CompositionLocalProvider(LocalRoom provides room) {
            Row(if (room == Room.PHONE && width >= 600.dp) Modifier.fillMaxHeight().width(560.dp) else Modifier.fillMaxSize()) {
                if (room != Room.PHONE && hasSideBar(vm)) SideBar(vm)
                Box(Modifier.weight(1f).fillMaxHeight()) { Screens(vm) }
            }
        }
    }
}

/** The screen showing, beside the side bar on a wide window. */
@Composable
private fun Screens(vm: AppViewModel) {
    Box(Modifier.fillMaxSize()) {
        when (val s = vm.screen) {
            Screen.ChooseLanguage -> LanguageScreen(vm)
            is Screen.Tour -> TourScreen(vm, s.firstRun)
            Screen.Settings -> SettingsScreen(vm)
            Screen.Feedback -> FeedbackScreen(vm)
            is Screen.Topic -> Box(Modifier.fillMaxSize()) {
                var detail by remember(s.group) { mutableStateOf<String?>(null) }
                TopicScreen(vm, s.group) { detail = it }
                detail?.let { WordSheet(vm, it) { detail = null } }
            }
            Screen.Welcome -> WelcomeScreen(vm)
            Screen.Main -> MainScreen(vm)
            Screen.LevelCheck -> LevelCheckScreen(vm)
            is Screen.LevelCheckDone -> LevelCheckDoneScreen(vm, s)
            is Screen.ChooseLevel -> ChooseLevelScreen(vm, s.fromSettings)
            Screen.Study -> StudyScreen(vm)
            Screen.Speed -> SpeedScreen(vm)
            is Screen.SpeedDone -> SpeedDoneScreen(vm, s)
            is Screen.Done -> SummaryScreen(vm, s.summary, s.newBadges)
        }
        // Pages scroll under the clock and battery: keep that strip the app's ground so they stay readable.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Ella.bg)) {
            if (OpenSheets.count > 0) Box(Modifier.matchParentSize().background(Ella.inkA(0.38f)))
        }
        // On Android nothing shows under the phone's own buttons either, as in Ella; an open sheet's white runs under them.
        if (keepsAboveNavigationBar && OpenSheets.count == 0) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(Ella.bg),
        )
    }
}

@Composable
internal fun PrivacyLink(vm: AppViewModel, modifier: Modifier = Modifier) =
    TextLink("Privacy policy", modifier.testTag("privacy_link")) { vm.openUrl(PRIVACY_URL) }

/** A plain page that scrolls, inside the phone's bars. */
@Composable
private fun Page(modifier: Modifier = Modifier, gap: Int = 0, max: Dp = Wide.reading, content: @Composable ColumnScope.() -> Unit) =
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().pane(max).padding(horizontal = gutter, vertical = if (wide) 28.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(gap.dp), content = content,
    )

// ---------------------------------------------------------------- onboarding

@Composable
fun LanguageScreen(vm: AppViewModel) {
    // A learner's very first screen: what Word Power is in three lines, then the one question it needs answered.
    // (It replaced a hello screen and a five-page tour; the tour still opens from the ⓘ button.)
    val firstRun = vm.language == null
    var picked by remember { mutableStateOf(vm.language ?: Language.ENGLISH) }
    val list = rememberScrollState()
    val pitch = "Useful words first, with meanings in your language. You practise each one until it sticks. A few minutes a day is enough."
    if (laptop && firstRun) Row(
        Modifier.fillMaxSize().systemBarsPadding().pane(1080.dp).padding(horizontal = gutter, vertical = 28.dp).testTag("hello"),
        horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            ArtStage(Art.HELLO, Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 340.dp).fillMaxHeight())
            Spacer(Modifier.height(28.dp))
            Txt("English words that stay with you", display(38.sp, lineHeight = 41.sp))
            Spacer(Modifier.height(10.dp))
            Note(pitch, size = 17f)
        }
        LanguageCard(vm, picked, list, Modifier.weight(1f)) { picked = it }
    }
    // Ella, the question and Continue stay put; only the list of languages scrolls.
    else Column(Modifier.fillMaxSize().systemBarsPadding().pane(640.dp).padding(horizontal = gutter, vertical = if (wide) 28.dp else 16.dp).testTag(if (firstRun) "hello" else "languages")) {
        if (firstRun) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                EllaMascot(Modifier.width(76.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt("English words that stay with you", display(22.sp, lineHeight = 25.sp))
                    Note(pitch, size = 14f)
                }
            }
        } else EllaMascot(Modifier.width(170.dp).align(Alignment.CenterHorizontally).padding(top = 18.dp).offset(y = 2.dp))
        LanguageCard(vm, picked, list, Modifier.weight(1f, fill = false)) { picked = it }
    }
}

/** The one question of the first screen: the languages, and the button that goes on. */
@Composable
private fun LanguageCard(vm: AppViewModel, picked: Language, list: ScrollState, modifier: Modifier, onPick: (Language) -> Unit) {
    Card(modifier, radius = Dims.bigCardRadius, padding = 0.dp, gap = 0.dp) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("Your language")
            Txt("Which language do you think in?", display(26.sp, lineHeight = 29.sp))
            Note("When you choose a meaning, the choices will be in this language. You can change it later.")
        }
        Column(
            Modifier.weight(1f, fill = false).fadeEdges(list).verticalScroll(list)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { Language.entries.forEach { lang ->
            val sel = picked == lang
            val shape = RoundedCornerShape(20.dp)
            Row(
                Modifier.fillMaxWidth().press(lang.available, role = Role.RadioButton) { onPick(lang) }
                    .semantics { selected = sel }.clip(shape).background(if (sel) Ella.lilac else Ella.white)
                    .border(if (sel) 2.dp else 1.5.dp, if (sel) Ella.purple else Ella.edge, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp).testTag("lang_${lang.code}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Radio(sel)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    // The web app has fonts only for the languages it teaches in; the others would show as empty boxes.
                    val drawn = lang.available || vm.device != "browser"
                    Txt(if (drawn) lang.nativeName else lang.englishName, sans(18.sp, FontWeight.Bold), color = if (lang.available) Ella.ink else Ella.inkA(0.4f))
                    if (drawn) Txt(lang.englishName, sans(13.sp), color = Ella.muted)
                }
                if (!lang.available) Chip("Coming soon", bg = Ella.lockedWash, fg = Ella.muted)
            }
        } }
        PrimaryButton(
            if (vm.language == null) "Start" else "Continue", Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp).testTag("lang_continue"),
            enabled = picked.available,
        ) { vm.chooseLanguage(picked) }
    }
}

/** Softens a scrolling list into the white card where more of it is hidden above or below. */
private fun Modifier.fadeEdges(state: ScrollState, height: Dp = 28.dp) = drawWithContent {
    drawContent()
    val h = height.toPx()
    val clear = Ella.white.copy(alpha = 0f)
    if (state.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Ella.white, clear), 0f, h), size = Size(size.width, h))
    if (state.canScrollForward) drawRect(
        Brush.verticalGradient(listOf(clear, Ella.white), size.height - h, size.height),
        topLeft = Offset(0f, size.height - h), size = Size(size.width, h),
    )
}

/** Ella's round choice mark: an empty ring, or her purple with a white tick. */
@Composable
private fun Radio(on: Boolean) {
    Box(
        Modifier.size(24.dp).clip(CircleShape).background(if (on) Ella.purple else Ella.white)
            .then(if (on) Modifier else Modifier.border(2.dp, Ella.inkA(0.2f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) EllaIcon(EllaIcons.tick, 14.dp, Ella.white) }
}

/** After the tour: find the learner's level with a short test, or let them pick it. */
@Composable
fun WelcomeScreen(vm: AppViewModel) {
    ArtPage(
        Art.LEVEL,
        title = "Let's find your level",
        body = "Word Power has 5 levels, from first words like “cat” and “cup” to advanced words like “inevitable”. " +
            "A short test finds where you should start. It takes 1-3 minutes.",
        tallest = 1f, shortest = 0.55f, room = 260.dp,
    ) {
        PrimaryButton("Find my level", Modifier.testTag("level_check")) { vm.startLevelCheck() }
        SecondaryButton("I'll choose my level", Modifier.testTag("choose_level")) { vm.openLevels(fromSettings = false) }
    }
}

// ---------------------------------------------------------------- main (tabs)

@Composable
fun MainScreen(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    var detail by remember { mutableStateOf<String?>(null) }
    var badge by remember { mutableStateOf<Milestone?>(null) }
    // A word opened from the home-screen widget.
    LaunchedEffect(vm.wordToOpen) { vm.wordToOpen?.let { detail = it; badge = null; vm.wordToOpen = null } }
    SystemBack(enabled = vm.tab != Tab.HOME && detail == null && badge == null) { vm.tab = Tab.HOME }
    Box(Modifier.fillMaxSize()) {
        val phone = !wide
        val lift = TabBarLift
        // On a wide window the side bar takes the tab bar's place. On a phone, a page ends halfway down the tab bar: it
        // slides behind the bar's top, and nothing of it shows below the bar or around its lower corners.
        Box(Modifier.fillMaxSize().padding(bottom = if (phone) lift + TabBarHeight / 2 else 0.dp).clipToBounds()) {
            when (vm.tab) {
                Tab.HOME -> HomeTab(vm) { detail = it }
                Tab.WORDS -> WordsTab(vm) { detail = it }
                Tab.PROGRESS -> ProgressTab(vm) { badge = it }
            }
        }
        if (phone) TabBar(vm.tab, Modifier.align(Alignment.BottomCenter).padding(bottom = lift)) { vm.tab = it }
        // Sheets rise over the tab bar too.
        detail?.let { WordSheet(vm, it) { detail = null } }
        badge?.let { BadgeSheet(vm, it) { badge = null } }
    }
}

/**
 * Ella's floating tab bar: white, 64 high, radius 28, a soft shadow, 14 in from the screen's sides; each tab an
 * icon on a pill that fills purple when it is the one showing. Only the icon shows; its name is for screen readers.
 */
@Composable
private fun TabBar(tab: Tab, modifier: Modifier = Modifier, onTab: (Tab) -> Unit) {
    Box(modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().height(TabBarHeight).shadow(22.dp, RoundedCornerShape(28.dp), ambientColor = Ella.inkA(0.16f), spotColor = Ella.inkA(0.16f))
                .clip(RoundedCornerShape(28.dp)).background(Ella.white).border(1.dp, Ella.inkA(0.06f), RoundedCornerShape(28.dp)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(Triple(Tab.HOME, "Home", EllaIcons.home), Triple(Tab.WORDS, "My words", EllaIcons.book), Triple(Tab.PROGRESS, "Progress", EllaIcons.progress))
                .forEach { (t, name, icon) ->
                    val sel = t == tab
                    Box(
                        Modifier.weight(1f).height(48.dp).press(role = Role.Tab) { onTab(t) }
                            .semantics { contentDescription = name; selected = sel; role = Role.Tab }
                            .clip(RoundedCornerShape(18.dp)).background(if (sel) Ella.purple else Color.Transparent)
                            .testTag("tab_${t.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) { EllaIcon(icon, 26.dp, if (sel) Ella.white else Ella.muted) }
                }
        }
    }
}

// ---------------------------------------------------------------- shared word pieces

/** A sentence with the target word underlined in Ella's pink, and its own play button. */
@Composable
fun SentenceRow(ex: Example, vm: AppViewModel, modifier: Modifier = Modifier, tag: String = "sentence") {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ella.white).border(1.5.dp, Ella.hairline, RoundedCornerShape(18.dp))
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(buildAnnotatedString {
            append(ex.pre)
            withStyle(SpanStyle(color = Ella.missText, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(ex.form) }
            append(ex.post)
        }, sans(16.sp, lineHeight = 22.sp), Modifier.weight(1f).padding(vertical = 8.dp))
        SayButton({ vm.say(ex.full) }, Modifier.testTag(tag), desc = "Hear the sentence")
    }
}

@Composable
internal fun WordHeader(w: Word, vm: AppViewModel, big: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        WordPicture(w, size = if (big) 52 else 44)
        Txt(w.word, display(if (big) 38.sp else 30.sp, lineHeight = if (big) 40.sp else 32.sp), Modifier.weight(1f, fill = false).testTag("word_title"))
        SayButton({ vm.say(w.word) })
    }
    if (big) Txt(w.pos, sans(14.sp, FontWeight.SemiBold), color = Ella.muted)
}

/**
 * "Sound it out": the word in syllables (ba · na · na). A tap lights each syllable in turn, joins them back into the
 * word and says it, so a learner reads a long word in parts and then whole. Only words with a known split show it
 * (see domain/Syllables); the syllables are shown, not spoken, because a voice reading a lone "a" or "tion" says it
 * wrongly.
 */
@Composable
internal fun SoundItOut(w: Word, vm: AppViewModel, modifier: Modifier = Modifier) {
    val parts = remember(w.word) { Syllables.of(w.word) } ?: return
    var run by remember(w.word) { mutableIntStateOf(0) }
    // Which syllable is lit: -1 none, parts.size = all of them (the word put back together).
    var lit by remember(w.word) { mutableIntStateOf(-1) }
    LaunchedEffect(w.word, run) {
        if (run == 0) return@LaunchedEffect
        for (i in parts.indices) { lit = i; delay(550) }
        lit = parts.size
        vm.soundItOut(w.word)
        delay(1600)
        lit = -1
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ella.cardWash).press { run++ }
            .semantics { contentDescription = "Sound it out: ${parts.joinToString(", ")}" }
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).testTag("sound_it_out"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt("Sound it out", sans(12.5.sp, FontWeight.Bold), color = Ella.muted)
            Txt(buildAnnotatedString {
                parts.forEachIndexed { i, p ->
                    if (i > 0) withStyle(SpanStyle(color = Ella.inkA(0.35f))) { append(" · ") }
                    val on = lit == i || lit == parts.size
                    withStyle(SpanStyle(color = if (on) Ella.missText else Ella.ink, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)) { append(p) }
                }
                if (lit == parts.size) {
                    withStyle(SpanStyle(color = Ella.inkA(0.35f))) { append("  =  ") }
                    withStyle(SpanStyle(color = Ella.purpleDark, fontWeight = FontWeight.ExtraBold)) { append(w.word) }
                }
            }, sans(19.sp, lineHeight = 25.sp), Modifier.testTag("syllables"))
        }
        SayButton({ run++ }, desc = "Sound it out")
    }
}

@Composable
internal fun Meanings(w: Word, lang: Language?) {
    Txt(w.definition, sans(18.sp, lineHeight = 25.sp))
    if (lang != null && w.meanings[lang] != null) Txt(buildAnnotatedString {
        append("${lang.nativeName}: "); withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Ella.ink)) { append(w.meanings.getValue(lang)) }
    }, sans(17.sp, lineHeight = 26.sp), Modifier.testTag("native_meaning"), color = Ella.muted)
}

// ---------------------------------------------------------------- study frame

/**
 * A practice's frame: its name and state at the top with End, the progress bar, and one white card.
 * Each new [card] opens at its top. Once it is answered, [result] shows under the question, scrolled into view,
 * and Continue ([onNext]) stays fixed at the bottom, so a small phone never hides either.
 */
@Composable
internal fun StudyFrame(
    title: String, chip: String, progress: Float, onEnd: (() -> Unit)?,
    card: Any? = null, result: (@Composable ColumnScope.() -> Unit)? = null, onNext: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = key(card) { rememberScrollState() }
    val answered = result != null
    var page by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var resultTop by remember(card, answered) { mutableIntStateOf(-1) }
    val above = WindowInsets.statusBars.getTop(LocalDensity.current) + with(LocalDensity.current) { 12.dp.roundToPx() }
    LaunchedEffect(card, answered) {
        if (!answered) scroll.scrollTo(0)
        // The keyboard may still be closing, so follow the layout until it settles.
        else withTimeoutOrNull(1500) {
            snapshotFlow { if (resultTop < 0) -1 else minOf(scroll.maxValue, resultTop - above).coerceAtLeast(0) }
                .collectLatest { if (it >= 0) scroll.animateScrollTo(it) }
        }
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).onGloballyPositioned { page = it }
                .statusBarsPadding().pane(Wide.reading + 64.dp).padding(horizontal = gutter).padding(top = if (wide) 28.dp else 12.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TopicChip(title); Chip(chip, Modifier.testTag("state_chip")); Spacer(Modifier.weight(1f))
                if (onEnd != null) GhostButton("End", Modifier.testTag("end"), onClick = onEnd) else Spacer(Modifier.height(36.dp))
            }
            Spacer(Modifier.height(14.dp))
            Bar(progress, height = 10.dp)
            Spacer(Modifier.height(16.dp))
            Card(Modifier.fillMaxWidth().testTag("qcard"), radius = Dims.bigCardRadius, gap = if (wide) 18.dp else 14.dp, padding = if (wide) 32.dp else 20.dp) {
                content()
                if (result != null) Column(Modifier.fillMaxWidth().onGloballyPositioned { at -> page?.let { resultTop = it.localPositionOf(at, Offset.Zero).y.roundToInt() } }, content = result)
            }
        }
        if (onNext != null) {
            OnKey { key -> (key == "Enter").also { if (it) onNext() } }
            PrimaryButton("Continue", Modifier.padding(horizontal = Dims.gutter, vertical = if (wide) 18.dp else 10.dp).testTag("next"), onClick = onNext)
        }
    }
}

// ---------------------------------------------------------------- level check

@Composable
fun LevelCheckScreen(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    val p = vm.placement ?: return
    val w = p.current?.word ?: return
    SystemBack { vm.quitLevelCheck() }
    StudyFrame("Level test", "Word ${p.asked + 1} of up to ${p.maxQuestions}", p.fraction, vm::quitLevelCheck, card = p.asked) {
        Label("What does this word mean?")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt(w, display(40.sp, lineHeight = 42.sp), Modifier.testTag("word_title"))
            SayButton({ vm.say(w) })
        }
        Note("Choose \"I don't know\" rather than guessing.", size = 14f)
        Choices(vm.placementOptions, enabled = true, { vm.answerLevelCheck(it.word) }) { n, o, m ->
            OptionRow(n, o.meaningIn(vm.language), m.testTag("opt_${o.word}"), native = true) { vm.answerLevelCheck(o.word) }
        }
        OnKey { key -> (key == "5").also { if (it) vm.answerLevelCheck(null) } }
        OptionRow(5, "I don't know this word", Modifier.testTag("opt_idk")) { vm.answerLevelCheck(null) }
    }
}

@Composable
fun LevelCheckDoneScreen(vm: AppViewModel, s: Screen.LevelCheckDone) {
    val lv = WordBank.level(s.level)
    StudyFrame("Level test", "Done", 1f, null) {
        Label("Your level")
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelDisc(lv.n, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Txt(lv.title, display(26.sp, lineHeight = 28.sp), Modifier.testTag("check_result"))
        }
        Txt(lv.description, sans(16.sp, lineHeight = 22.sp))
        if (lv.examples.isNotEmpty()) Note("Words like: " + lv.examples.joinToString(", "), size = 14.5f)
        Note(
            (if (s.known > 0) "You knew ${s.known} of the ${s.asked} words. We've marked those as known and will check them again in about a week. " else "") +
                "You can move up or down a level any time in Settings.",
            size = 14.5f,
        )
        ContentNote(vm)
        PrimaryButton("Learn my first words", Modifier.testTag("first_words"), enabled = !vm.contentStatus.busy) { vm.startSession() }
        SecondaryButton("Choose a different level", Modifier.testTag("other_level")) { vm.openLevels(fromSettings = false) }
    }
}

/** A quiet line about the word lists: downloading, up to date, or offline. */
@Composable
internal fun ContentNote(vm: AppViewModel) {
    val st = vm.contentStatus
    st.note?.let {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("content_note")) {
            if (st.busy) Spinner()
            Txt(it, sans(13.5.sp, lineHeight = 19.sp), color = if (st.failed) Ella.missText else Ella.muted)
        }
    }
}

/** A small turning purple arc. */
@Composable
private fun Spinner() {
    val turn by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart))
    Canvas(Modifier.size(16.dp)) {
        drawArc(Ella.purple, turn, 270f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** The five levels, with sample words and progress; tap one to learn from it. */
@Composable
fun ChooseLevelScreen(vm: AppViewModel, fromSettings: Boolean) {
    vm.tick // recompose when learner data changes
    val back = { if (fromSettings) vm.openSettings() else if (vm.state.placed) vm.goHome() else vm.openWelcome() }
    SystemBack { back() }
    Page(Modifier.testTag("levels"), gap = 10, max = if (laptop) Wide.page else Wide.reading) {
        BackHeader("Choose your level", "levels_back") { back() }
        Note("The app shows one level at a time: its topics, its new words and your words from it. Words you've learned in other levels still come back in your reviews.", Modifier.padding(vertical = 4.dp))
        TileGrid(WordBank.levels, phone = 1, min = 400.dp) { lv, m ->
            val sel = vm.state.placed && vm.state.activeLevel == lv.n
            val (learned, total) = vm.state.levelProgress(lv.n)
            val look = LevelLook.of(lv.n)
            val shape = RoundedCornerShape(Dims.cardRadius)
            Column(
                m.fillMaxWidth().press(role = Role.RadioButton) { vm.chooseLevel(lv.n, fromSettings) }.clip(shape)
                    .background(if (sel) look.tint else Ella.white).border(if (sel) 2.dp else 1.5.dp, if (sel) look.color else Ella.hairline, shape)
                    .padding(16.dp).testTag("level_${lv.n}"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelDisc(lv.n)
                    Spacer(Modifier.width(12.dp))
                    Txt(lv.title, display(19.sp), Modifier.weight(1f))
                    if (sel) Chip("Current", bg = Ella.white, fg = look.label)
                }
                Txt(lv.description, sans(14.5.sp, lineHeight = 20.sp))
                if (lv.examples.isNotEmpty()) Txt(lv.examples.joinToString(" · "), sans(14.sp, FontWeight.SemiBold), color = Ella.muted)
                if (total > 0) {
                    Spacer(Modifier.height(2.dp))
                    Bar(learned.toFloat() / total, color = look.color, track = if (sel) Ella.white else Ella.inkA(0.06f), height = 6.dp)
                    Txt("$learned of $total words", sans(12.5.sp, FontWeight.SemiBold), color = Ella.muted)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        SecondaryButton("Not sure? Take the level test", Modifier.testTag("levels_test")) { vm.startLevelCheck() }
    }
}

enum class OptState { IDLE, RIGHT, WRONG }

/** One answer to choose: a numbered white row; after the answer, green with a tick or pink with a cross. */
@Composable
internal fun OptionRow(n: Int, text: String, modifier: Modifier = Modifier, state: OptState = OptState.IDLE, enabled: Boolean = true, native: Boolean = false, bold: Boolean = false, onClick: () -> Unit) {
    val (bg, edge) = when (state) { OptState.RIGHT -> Ella.doneWash to Ella.doneText; OptState.WRONG -> Ella.missWash to Ella.missText; else -> Ella.white to Ella.edge }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier.fillMaxWidth().press(enabled, onClick = onClick).clip(shape).background(bg)
            .border(if (state == OptState.IDLE) 1.5.dp else 2.dp, edge, shape).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(when (state) { OptState.RIGHT -> Ella.doneText; OptState.WRONG -> Ella.missText; else -> Color.Transparent })
                .then(if (state == OptState.IDLE) Modifier.border(1.5.dp, Ella.edge, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                OptState.RIGHT -> EllaIcon(EllaIcons.tick, 15.dp, Ella.white)
                OptState.WRONG -> EllaIcon(EllaIcons.close, 13.dp, Ella.white)
                else -> Txt("$n", sans(13.sp, FontWeight.Bold), color = Ella.muted)
            }
        }
        Spacer(Modifier.width(12.dp))
        Txt(text, sans(if (native) 18.sp else 17.sp, if (bold) FontWeight.Bold else FontWeight.Medium, lineHeight = 24.sp))
    }
}

// ---------------------------------------------------------------- practice

@Composable
fun StudyScreen(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    val q = vm.question ?: return
    val e = vm.engine ?: return
    val w = WordBank[q.item.word]
    val fb = vm.feedback
    SystemBack { vm.endSession() }
    // Close the keyboard when a new card has nothing to type.
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    LaunchedEffect(q, vm.knowCheck) {
        val typing = vm.knowCheck || q.type in setOf(QType.CLOZE_TYPE, QType.DEF_TYPE, QType.LISTEN_TYPE, QType.USE_IT, QType.GAPS_TYPE)
        if (!typing) { focus.clearFocus(); keyboard?.hide() }
    }
    LaunchedEffect(fb) { if (fb != null) { focus.clearFocus(); keyboard?.hide() } }

    val known = vm.knowResult
    StudyFrame(
        "Word practice", if (vm.knowCheck) "Quick check" else q.label, e.fraction(), vm::endSession,
        card = q to vm.knowCheck,
        result = when { fb != null -> ({ FeedbackBox(vm, q, w, fb) }); known != null -> ({ KnowResult(vm, w, known) }); else -> null },
        onNext = if (fb != null || known != null) vm::next else null,
    ) {
        vm.levelNote?.let { Note(it, Modifier.testTag("level_note"), size = 14f) }
        when {
            q.type == null && vm.knowCheck -> KnowCheck(vm, w)
            q.type == null -> Intro(vm, w)
            else -> Question(vm, q, w)
        }
    }
}

/** Reads the lines aloud once when this part appears, and stops talking when it goes away. */
@Composable
private fun AutoPlay(key: Any, lines: List<String>, vm: AppViewModel) {
    DisposableEffect(key) {
        vm.autoSay(lines)
        onDispose { vm.stopSpeaking() }
    }
}

/** Sentence audio with the missing word left out, so listening doesn't give the answer away. */
private fun gapped(ex: Example) = ex.pre.trimEnd() + " … " + ex.post.trimStart()

@Composable
private fun Intro(vm: AppViewModel, w: Word) {
    Label(Groups[w.group].name)
    WordHeader(w, vm)
    SoundItOut(w, vm)
    Meanings(w, vm.language)
    w.examples.forEachIndexed { i, e -> SentenceRow(Example.parse(e), vm, tag = "intro_sentence_$i") }
    Note("Listen, then say the word and both sentences out loud.", size = 14f)
    AutoPlay(w.word, listOf(w.word) + w.examples.map { Example.parse(it).full }, vm)
    OnKey { key -> (key == "Enter").also { if (it) vm.introDone() } }
    PrimaryButton("Got it, test me later", Modifier.testTag("got_it")) { vm.introDone() }
    SecondaryButton("I already know this", Modifier.testTag("know_it")) { vm.startKnowCheck() }
}

@Composable
private fun KnowCheck(vm: AppViewModel, w: Word) {
    val ex = Example.parse(w.examples[1])
    var text by remember(w.word) { mutableStateOf("") }
    Label("Prove it")
    GapSentence(ex)
    Note("Starts with “${ex.form.first()}”. Get it right and we'll skip the lesson for this word.", size = 14f)
    val res = vm.knowResult
    AnswerField(text, { text = it }, enabled = res == null) { vm.submitKnowCheck(text) }
    if (res == null) PrimaryButton("Check", Modifier.testTag("check")) { vm.submitKnowCheck(text) }
}

@Composable
private fun KnowResult(vm: AppViewModel, w: Word, res: Boolean) {
    val ex = Example.parse(w.examples[1])
    Result(res) {
        Txt(if (res) "You know it!" else "Let's learn it properly", display(22.sp), Modifier.testTag("know_result"), color = if (res) Ella.doneText else Ella.missText)
        Txt(if (res) "We've marked it as known and will check it again ${Scheduler.whenText(vm.state.cards[w.word]!!.due, vm.now())}." else "The answer was “${ex.form}”. This word stays in today's lesson.", sans(15.sp, lineHeight = 21.sp))
        SentenceRow(ex, vm, tag = "know_sentence")
        AutoPlay(res, listOf(ex.full), vm)
    }
}

/** An answer's outcome: green's wash for right, pink's for a miss. */
@Composable
private fun Result(ok: Boolean, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (ok) Ella.doneWash else Ella.missWash).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}

@Composable
private fun GapSentence(ex: Example) {
    Txt(buildAnnotatedString {
        append(ex.pre)
        withStyle(SpanStyle(color = Ella.pink, fontWeight = FontWeight.Bold)) { append(" " + "_ ".repeat(minOf(ex.form.length, 10)).trim() + " ") }
        append(ex.post)
    }, display(23.sp, FontWeight.Bold, lineHeight = 32.sp), Modifier.fillMaxWidth().testTag("gap_sentence"), align = TextAlign.Center)
}

/**
 * Where the learner types: one line on Ella's underline, which turns purple while it has the keyboard,
 * or, for a sentence, a white box.
 */
@Composable
private fun AnswerField(value: String, onChange: (String) -> Unit, enabled: Boolean, placeholder: String = "Type the word", multiline: Boolean = false, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val style = if (multiline) sans(17.sp, lineHeight = 24.sp) else display(26.sp, FontWeight.Bold)
    BasicTextField(
        value, onChange,
        Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused }.testTag("answer_input"),
        enabled = enabled, singleLine = !multiline, minLines = if (multiline) 3 else 1,
        textStyle = style.merge(TextStyle(textAlign = if (multiline) TextAlign.Start else TextAlign.Center)),
        cursorBrush = SolidColor(Ella.purple),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = if (multiline) ImeAction.Default else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            if (multiline) {
                val shape = RoundedCornerShape(18.dp)
                Box(Modifier.fillMaxWidth().clip(shape).background(Ella.bg).border(if (focused) 2.dp else 1.5.dp, if (focused) Ella.purple else Ella.edge, shape).padding(14.dp)) {
                    if (value.isEmpty()) Txt(placeholder, style, color = Ella.inkA(0.4f))
                    inner()
                }
            } else Column(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    if (value.isEmpty()) Txt(placeholder, sans(18.sp, FontWeight.SemiBold), color = Ella.inkA(0.4f), align = TextAlign.Center)
                    inner()
                }
                Box(Modifier.fillMaxWidth().height(if (focused) 3.dp else 2.dp).clip(CircleShape).background(if (focused) Ella.purple else Ella.inkA(0.16f)))
            }
        },
    )
    LaunchedEffect(enabled) { if (enabled) runCatching { focus.requestFocus() } }
}

@Composable
private fun Question(vm: AppViewModel, q: Question, w: Word) {
    val fb = vm.feedback
    var text by remember(q) { mutableStateOf("") }
    fun optState(o: Word) = when {
        fb == null -> OptState.IDLE
        o.word == w.word -> OptState.RIGHT
        o.word == fb.chosenWrong -> OptState.WRONG
        else -> OptState.IDLE
    }
    @Composable
    fun BigWord(size: Int = 40) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Txt(w.word, display(size.sp, lineHeight = (size + 2).sp), Modifier.testTag("word_title"))
        SayButton({ vm.say(w.word) })
    }
    when (q.type!!) {
        QType.RECOG -> {
            Label("Choose the meaning")
            BigWord()
            vm.language?.let { Txt("Meanings in ${it.englishName}", sans(13.sp, FontWeight.SemiBold), color = Ella.muted) }
            Choices(q.options, fb == null, { vm.choose(it.word) }) { n, o, m -> OptionRow(n, o.meaningIn(vm.language), m.testTag("opt_${o.word}"), optState(o), fb == null, native = true) { vm.choose(o.word) } }
        }
        QType.PRODUCE_MCQ -> {
            Label("Which word means this?")
            DefinitionPrompt(w, vm)
            Choices(q.options, fb == null, { vm.choose(it.word) }) { n, o, m -> OptionRow(n, o.word, m.testTag("opt_${o.word}"), optState(o), fb == null, bold = true) { vm.choose(o.word) } }
        }
        QType.CLOZE_MCQ -> {
            val ex = q.example!!
            Label("Fill the gap")
            GapRowWithAudio(ex, vm)
            if (!ex.form.equals(w.word, true)) Note("The word may change form, for example by adding -ed or -s.", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 14f)
            Choices(q.options, fb == null, { vm.choose(it.word) }) { n, o, m -> OptionRow(n, o.word, m.testTag("opt_${o.word}"), optState(o), fb == null, bold = true) { vm.choose(o.word) } }
        }
        QType.CLOZE_TYPE -> {
            Label("Type the missing word")
            GapRowWithAudio(q.example!!, vm)
            Note("Meaning: ${w.definition}", size = 14.5f)
            TypedAnswer(vm, text, { text = it }, fb == null)
        }
        QType.DEF_TYPE -> {
            Label("Type the word")
            DefinitionPrompt(w, vm)
            Note("${w.pos} · ${w.word.length} letters", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 14f)
            TypedAnswer(vm, text, { text = it }, fb == null)
        }
        QType.LISTEN_TYPE -> {
            Label("Listen and spell it")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SayButton({ vm.say(w.word) }, size = 60.dp, desc = "Play the word")
                Note("Tap to hear the word, then type it.")
            }
            TypedAnswer(vm, text, { text = it }, fb == null, placeholder = "Type what you hear", hintLabel = "Show the meaning", idkLabel = "I don't know")
        }
        QType.LISTEN_MCQ -> {
            Label("Listen and choose the meaning")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                SayButton({ vm.say(w.word) }, Modifier.testTag("listen_play"), size = 60.dp, desc = "Play the word")
                if (fb == null) Note("Tap to hear the word again.") else Txt(w.word, display(30.sp))
            }
            Choices(q.options, fb == null, { vm.choose(it.word) }) { n, o, m -> OptionRow(n, o.meaningIn(vm.language), m.testTag("opt_${o.word}"), optState(o), fb == null, native = true) { vm.choose(o.word) } }
        }
        QType.PICTURE_MCQ -> {
            Label("Which word is this?")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(132.dp).clip(CircleShape).background(LevelLook.of(w.level).tint), contentAlignment = Alignment.Center) {
                    Txt(w.emoji, sans(68.sp), Modifier.testTag("picture"))
                }
            }
            Choices(q.options, fb == null, { vm.choose(it.word) }) { n, o, m -> OptionRow(n, o.word, m.testTag("opt_${o.word}"), optState(o), fb == null, bold = true) { vm.choose(o.word) } }
        }
        QType.TRUE_FALSE -> {
            val shown = q.shown!!
            Label("True or false?")
            BigWord(36)
            Note("means")
            Txt("“${shown.meaningIn(vm.language)}”", display(24.sp, FontWeight.Bold, lineHeight = 31.sp), Modifier.testTag("tf_meaning"))
            OnKey(fb == null) { key -> (key == "1" || key == "2").also { if (it) vm.answerTrueFalse(key == "1") } }
            if (fb == null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(if (wide) "1 · Yes" else "Yes", Modifier.weight(1f).testTag("tf_yes"), color = Ella.doneText, icon = EllaIcons.tick) { vm.answerTrueFalse(true) }
                PrimaryButton(if (wide) "2 · No" else "No", Modifier.weight(1f).testTag("tf_no"), color = Ella.missText, icon = EllaIcons.close) { vm.answerTrueFalse(false) }
            }
        }
        QType.SPELL_TILES -> {
            Label("Build the word")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WordPicture(w)
                Txt(w.meaningIn(vm.language), sans(19.sp, FontWeight.SemiBold, lineHeight = 25.sp), Modifier.weight(1f).testTag("prompt"))
                SayButton({ vm.say(w.word) }, desc = "Hear the word")
            }
            LetterTiles(vm, q, fb == null)
        }
        QType.GAPS_TYPE -> {
            Label("Fill in the missing letters")
            DefinitionPrompt(w, vm)
            Txt(q.pattern!!, display(32.sp).copy(letterSpacing = 2.sp), Modifier.fillMaxWidth().testTag("pattern"), color = Ella.purple, align = TextAlign.Center)
            TypedAnswer(vm, text, { text = it }, fb == null, placeholder = "Type the whole word")
        }
        QType.SPEAK -> {
            Label("Say it out loud")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { WordPicture(w, size = 72) }
            DefinitionPrompt(w, vm)
            vm.language?.takeIf { it.showsSeparateMeaning }?.let { lang -> w.meanings[lang]?.let { Note("${lang.nativeName}: $it", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 16f) } }
            if (fb == null) SpeakAnswer(vm)
        }
        QType.USE_IT -> {
            Label("Use it yourself")
            WordHeader(w, vm, big = false)
            Txt("Write your own sentence with “${w.word}” about your life.", sans(18.sp, FontWeight.SemiBold, lineHeight = 25.sp))
            Note("Making your own sentence is one of the strongest ways to remember a word.", size = 14f)
            AnswerField(text, { text = it }, fb == null, placeholder = "My sentence…", multiline = true) {}
            vm.inputError?.let { Txt(it, sans(14.sp, FontWeight.SemiBold), Modifier.testTag("input_error"), color = Ella.missText) }
            if (fb == null) {
                PrimaryButton("Done", Modifier.testTag("check")) { vm.submitSentence(text) }
                TextLink("I can't remember what it means", Modifier.testTag("idk"), onClick = vm::dontKnow)
            }
        }
    }
}

/** Tap letters in order to spell the word; tap a placed letter to take it back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterTiles(vm: AppViewModel, q: Question, enabled: Boolean) {
    val used = remember(q) { mutableStateListOf<Int>() }   // indexes into q.tiles, in the order tapped
    val built = used.map { q.tiles[it] }.joinToString("")
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(20.dp)).background(Ella.lilac).padding(8.dp).testTag("tiles_built"),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        if (used.isEmpty()) Txt("Tap the letters in order", sans(15.sp, FontWeight.SemiBold), Modifier.padding(vertical = 14.dp), color = Ella.purpleDark)
        used.toList().forEachIndexed { pos, idx ->
            LetterTile(q.tiles[idx], Ella.purple, Ella.white, Modifier.testTag("built_$pos"), enabled) { used.removeAt(pos) }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        q.tiles.forEachIndexed { i, ch ->
            val taken = i in used
            LetterTile(ch, if (taken) Ella.inkA(0.05f) else Ella.white, if (taken) Color.Transparent else Ella.ink, Modifier.testTag("tile_$i"), enabled && !taken, edge = !taken) { used.add(i) }
        }
    }
    if (enabled) {
        PrimaryButton("Check", Modifier.testTag("check"), enabled = used.isNotEmpty()) { vm.submitSpelling(built) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TextLink("Clear", Modifier.testTag("tiles_clear")) { used.clear() }
            TextLink("Show first letter", Modifier.testTag("hint"), onClick = vm::showHint)
            TextLink("I don't know", Modifier.testTag("idk"), onClick = vm::dontKnow)
        }
        vm.hint?.let { Note(it, Modifier.testTag("hint_text"), size = 14.5f) }
    }
}

/** A letter tile, as Word builder's S U N tiles are in Ella: white, rounded, the letter in Baloo 2. */
@Composable
private fun LetterTile(ch: Char, bg: Color, fg: Color, modifier: Modifier, enabled: Boolean, edge: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.size(48.dp).press(enabled, onClick = onClick).clip(shape).background(bg)
            .then(if (edge) Modifier.border(1.5.dp, Ella.edge, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Txt(ch.toString(), display(26.sp), color = fg) }
}

/** Opens the phone's speech recogniser; what it hears is checked against the word. */
@Composable
private fun SpeakAnswer(vm: AppViewModel) {
    val listen = rememberSpeechInput(onHeard = { if (it.isNotEmpty()) vm.submitSpoken(it) }, onFail = { vm.cantSpeak() })
    PrimaryButton("Tap and say the word", Modifier.testTag("speak"), icon = EllaIcons.mic) { listen("Say the English word") }
    vm.spokenHeard?.let { Txt("We heard “$it”. Try again, a little slower.", sans(14.5.sp, FontWeight.SemiBold), Modifier.testTag("spoken_heard"), color = Ella.missText) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TextLink("Show first letter", Modifier.testTag("hint"), onClick = vm::showHint)
        TextLink("Can't speak now", Modifier.testTag("cant_speak"), onClick = vm::cantSpeak)
        TextLink("I don't remember", Modifier.testTag("idk"), onClick = vm::dontKnow)
    }
    vm.hint?.let { Note(it, Modifier.testTag("hint_text"), size = 14.5f) }
}

@Composable
private fun DefinitionPrompt(w: Word, vm: AppViewModel) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Txt("“${w.definition}”", display(23.sp, FontWeight.Bold, lineHeight = 30.sp), Modifier.fillMaxWidth().testTag("prompt"), align = TextAlign.Center)
        SayButton({ vm.say(w.definition) }, Modifier.testTag("prompt_audio"), desc = "Hear the meaning")
    }
}

@Composable
private fun GapRowWithAudio(ex: Example, vm: AppViewModel) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GapSentence(ex)
        SayButton({ vm.say(gapped(ex)) }, Modifier.testTag("gap_audio"), desc = "Hear the sentence")
    }
}

@Composable
private fun TypedAnswer(vm: AppViewModel, text: String, onText: (String) -> Unit, enabled: Boolean, placeholder: String = "Type the word", hintLabel: String = "Show first letter", idkLabel: String = "I don't remember") {
    AnswerField(text, onText, enabled, placeholder) { vm.submitTyped(text) }
    if (enabled) {
        PrimaryButton("Check", Modifier.testTag("check")) { vm.submitTyped(text) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TextLink(hintLabel, Modifier.testTag("hint"), onClick = vm::showHint)
            TextLink(idkLabel, Modifier.testTag("idk"), onClick = vm::dontKnow)
        }
        vm.hint?.let { Note(it, Modifier.testTag("hint_text"), size = 14.5f) }
    }
}

@Composable
private fun FeedbackBox(vm: AppViewModel, q: Question, w: Word, fb: Feedback) {
    val title = remember(fb) { listOf("Yes!", "Correct!", "You remembered!", "Nice one!").random() }
    val heard = if (fb.ok) listOf(q.example ?: Example.parse(w.examples[0])) else w.examples.map { Example.parse(it) }
    AutoPlay(fb, listOf(w.word) + heard.map { it.full }, vm)
    Result(fb.ok, Modifier.testTag("feedback")) {
        Txt(if (fb.ok) title else "Not this time", display(24.sp), Modifier.testTag(if (fb.ok) "fb_ok" else "fb_wrong"), color = if (fb.ok) Ella.doneText else Ella.missText)
        fb.note?.let { Txt(it, sans(15.sp, lineHeight = 21.sp)) }
        fb.chosenWrong?.let { val o = WordBank[it]; Txt("You chose “${o.word}”: ${o.meaningIn(vm.language)}", sans(15.sp, lineHeight = 21.sp)) }
        fb.ownSentence?.let { Txt("Your sentence: $it", sans(15.sp, lineHeight = 21.sp)) }
        WordHeader(w, vm, big = false)
        Meanings(w, vm.language)
        heard.forEachIndexed { i, ex -> SentenceRow(ex, vm, tag = "fb_sentence_$i") }
        if (fb.status.isNotBlank()) Txt(fb.status, sans(14.5.sp, FontWeight.SemiBold, lineHeight = 20.sp))
    }
}

// ---------------------------------------------------------------- summary

@Composable
fun SummaryScreen(vm: AppViewModel, s: Summary, newBadges: List<Milestone> = emptyList()) {
    vm.tick // recompose when learner data changes
    val words = (s.learned + s.reviewed).distinct()
    SystemBack { vm.goHome() }
    Box(Modifier.fillMaxSize()) {
        StudyFrame("Word practice", "Complete", 1f, null) {
            Label("Practice complete")
            val title = when {
                s.accuracy == 100 && words.size >= 3 -> "Perfect practice!"
                s.accuracy >= 80 -> "Great practice!"
                words.isEmpty() -> "Good start"
                else -> "Well done for practising"
            }
            Txt(title, display(34.sp, lineHeight = 36.sp), Modifier.testTag("summary_title"))
            if (s.newBest) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("new_best")) {
                StreakFlame(22.dp); Spacer(Modifier.width(8.dp))
                Txt("New best streak: ${s.streak} days!", sans(16.sp, FontWeight.Bold), color = Ella.orangeText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Stat("${s.learned.size}", "new words learned", Modifier.weight(1f).testTag("sum_learned")); Stat("${s.reviewed.size}", "words reviewed", Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("${s.accuracy}%", "answers correct", Modifier.weight(1f))
                Stat("${s.streak}", "day streak", Modifier.weight(1f)) { StreakFlame(22.dp, lit = s.streak > 0) }
            }
            if (s.grown.isNotEmpty()) Note("Got stronger: ${s.grown.joinToString(", ")}", color = Ella.ink)
            if (newBadges.isNotEmpty()) NewBadgesCard(vm, newBadges)
            if (words.isNotEmpty()) SecondaryButton("Share today's result", Modifier.testTag("share_session"), icon = EllaIcons.share) { vm.share(Growth.session(s.learned.size, s.reviewed.size, s.accuracy, s.streak)) }
            if (words.isNotEmpty()) {
                EllaCard(vm, words, title = "Now say them out loud", body = "Ella will chat with you and get you to use these words in your own sentences.", tag = "summary_ella")
                GrammarCard(vm, vm.grammarForWords(words), "Grammar for these words", "summary")
                Label("Today's words")
                words.take(15).forEach { w -> WordRow(vm, WordBank[w], Modifier.testTag("sum_word_$w")) { vm.say(w) } }
            }
            if (s.missed.isNotEmpty()) SecondaryButton("Practise the ${s.missed.size} you missed", Modifier.testTag("practise_missed")) { vm.startSession(only = s.missed) }
            PrimaryButton("Back to home", Modifier.testTag("summary_home")) { vm.goHome() }
        }
        if (s.accuracy >= 80 && words.isNotEmpty()) Confetti(Modifier.fillMaxSize())
    }
}
