package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.domain.SpeedRound
import org.navgurukul.wordpower.Tab
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Days
import kotlin.time.Instant

/** The phone's calendar day for [ms]. */
internal fun localDate(ms: Long): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.currentSystemDefault()).date

internal fun dayName(d: DayOfWeek) = d.name.lowercase().replaceFirstChar { it.uppercase() }
internal fun dayLetter(d: DayOfWeek) = d.name.first().toString()
private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** "Thursday, 10 December". */
internal fun longDate(d: LocalDate) = "${dayName(d.dayOfWeek)}, ${d.day} ${MONTHS[d.month.ordinal]}"

@Composable
fun HomeTab(vm: AppViewModel, onOpenWord: (String) -> Unit) {
    vm.tick // recompose when learner data changes
    val st = vm.state
    val now = vm.now()
    val today = Days.key(now)
    val due = st.dueWords(now).size
    val newLeft = st.newLeftToday()
    val streak = st.currentStreak(today, Days.key(now - DAY_MS))
    val hasWork = due + newLeft > 0
    val doneToday = st.streakLast == today
    val tricky = st.trickyWords()
    val recent = st.recentWords()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = Dims.gutter).padding(top = 14.dp, bottom = TabBarClearance),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt("Namaste!", display(30.sp, lineHeight = 32.sp))
                Txt(longDate(localDate(now)), sans(14.sp, FontWeight.SemiBold), color = Ella.muted)
            }
            RoundButton(EllaIcons.info, "How Word Power works", Modifier.testTag("open_tour")) { vm.openTour() }
            Spacer(Modifier.width(8.dp))
            RoundButton(EllaIcons.settings, "Settings", Modifier.testTag("open_settings")) { vm.openSettings() }
        }
        Spacer(Modifier.height(16.dp))
        LevelSwitcher(vm)
        Spacer(Modifier.height(10.dp))
        WeekStrip(vm, streak)

        // Ella peeks over today's practice, as she stands over her cards in the Ella app.
        EllaMascot(Modifier.width(150.dp).align(Alignment.CenterHorizontally).padding(top = 18.dp).offset(y = 2.dp))
        Card(Modifier.fillMaxWidth(), radius = Dims.bigCardRadius, gap = 10.dp) {
            Label("Today's practice")
            val title = when {
                !hasWork -> "All done for today"
                due > 0 && newLeft > 0 -> "$due to review · $newLeft new"
                due > 0 -> "$due ${if (due == 1) "word" else "words"} to review"
                else -> "$newLeft new words"
            }
            Txt(title, display(26.sp, lineHeight = 28.sp), Modifier.testTag("today_title"))
            Note(
                when {
                    hasWork -> "About ${maxOf(2, (due * 8 + newLeft * 40) / 60)} minutes. Words you're about to forget come first."
                    doneToday -> "Nice work today! Come back tomorrow: that gap is what makes words stick."
                    else -> "Come back tomorrow. That gap is what makes words stick."
                },
            )
            Spacer(Modifier.height(2.dp))
            if (hasWork) PrimaryButton("Start practice", Modifier.testTag("start_practice")) { vm.startSession() }
            else SecondaryButton("Learn 5 extra words", Modifier.testTag("extra_words")) { vm.startSession(5) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val mine = st.learnedInLevel()
                Stat("${mine.size}", "learned", Modifier.weight(1f))
                Stat("${mine.count { st.cards.getValue(it).s >= 30 }}", "mastered", Modifier.weight(1f))
                Stat("${st.history[today] ?: 0}", "answers today", Modifier.weight(1.25f))
            }
        }

        if (!st.reminderAsked && st.cards.isNotEmpty() && vm.hasReminders) AskToNotifyOnce(vm)

        if (st.levelFinished()) LevelUpCard(vm)

        SectionTitle("Topics")
        Note("Pick a topic to learn and practise just those words.", Modifier.padding(start = 2.dp, bottom = 10.dp).offset(y = (-4).dp), size = 14f)
        TopicGrid(vm)

        st.wordOfTheDay(today)?.let { w ->
            Spacer(Modifier.height(14.dp))
            WordOfTheDay(vm, w, learned = w in st.cards) { onOpenWord(w) }
        }

        if (vm.showRateCard) RateCard(vm)

        Spacer(Modifier.height(14.dp))
        EllaCard(
            vm, recent,
            title = if (recent.isEmpty()) "Practise speaking English" else "Use your words in a real talk",
            body = if (recent.isEmpty()) "Ella is NavGurukul's free AI speaking partner. Learn a few words here first, then talk about them with her."
            else "Ella starts a conversation that gets you saying these words out loud, in your own sentences.",
            tag = "tile_ella",
        )

        SectionTitle("More practice")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeTile("5 extra words", "Learn · ~4 min", Ella.doneWash, Ella.green, EllaIcons.star, Modifier.weight(1f).testTag("tile_extra"), enabled = st.nextNew(1).isNotEmpty()) { vm.startSession(5) }
            ModeTile("Tricky words", if (tricky.isEmpty()) "None yet" else "${tricky.size} to strengthen", Ella.missWash, Ella.pink, EllaIcons.again, Modifier.weight(1f).testTag("tile_tricky"), enabled = tricky.isNotEmpty()) { vm.startSession(only = tricky.take(15)) }
        }
        Spacer(Modifier.height(10.dp))
        val speedWords = SpeedRound.pool(st).size
        ModeTile(
            "Speed round",
            when {
                speedWords < SpeedRound.MIN_WORDS -> "Learn ${SpeedRound.MIN_WORDS - speedWords} more ${if (SpeedRound.MIN_WORDS - speedWords == 1) "word" else "words"} to play"
                st.speedBest > 0 -> "60 seconds · your best is ${st.speedBest}"
                else -> "60 seconds · match as many as you can"
            },
            Ella.blueWash, Ella.blue, EllaIcons.bolt, Modifier.fillMaxWidth().testTag("tile_speed"), enabled = vm.canPlaySpeed,
        ) { vm.startSpeedRound() }
        Spacer(Modifier.height(10.dp))
        val (lvLearned, lvTotal) = st.levelProgress(st.activeLevel)
        ModeTile("My words", "$lvLearned of $lvTotal learned in this level", Ella.orangeWash, Ella.orange, EllaIcons.book, Modifier.fillMaxWidth().testTag("tile_words")) { vm.tab = Tab.WORDS }
        if (vm.showsGrammarPower) AlsoFromNavGurukul(vm, recent)
        Txt("Your progress is saved on this ${vm.device}.", sans(13.sp), Modifier.fillMaxWidth().padding(top = 22.dp), color = Ella.inkA(0.5f), align = TextAlign.Center)
        PrivacyLink(vm, Modifier.align(Alignment.CenterHorizontally))
    }
}

/**
 * Word Power's sister app, Grammar Power, for the sentences around the words: the lesson that goes with the learner's
 * latest words, or before they have any, the app itself.
 */
@Composable
private fun AlsoFromNavGurukul(vm: AppViewModel, recent: List<String>) {
    Spacer(Modifier.height(22.dp))
    val lesson = vm.grammarForWords(recent.take(5))
    if (lesson != null) {
        GrammarCard(vm, lesson, "Also from NavGurukul · Grammar for your words", "home_card", Modifier.testTag("also_grammar_power"))
        return
    }
    Card(Modifier.fillMaxWidth().testTag("also_grammar_power")) {
        Label("Also from NavGurukul")
        Txt("Grammar Power", display(20.sp))
        Txt("Put your new words into correct sentences, with short and free grammar practice.", sans(14.5.sp, lineHeight = 20.sp), color = Ella.muted)
        SecondaryButton(if (vm.hasGrammarPower()) "Open Grammar Power" else "Get Grammar Power", Modifier.testTag("open_grammar_power")) { vm.openGrammarPower(null, "home_card") }
    }
}

/**
 * A quiet ask for a Play rating, after the app has been opened a few times and a few practices are done
 * (domain/RateAsk). Never a pop-up; "Not now" puts it away for a while, and after two it stops for good.
 */
@Composable
private fun RateCard(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.rateCardShown() }
    Spacer(Modifier.height(14.dp))
    Card(Modifier.fillMaxWidth().testTag("rate_card")) {
        Txt("Is Word Power helping you learn?", display(20.sp, lineHeight = 23.sp))
        Note("A rating on Google Play helps other learners find this free app.", color = Ella.ink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TextLink("Not now", Modifier.testTag("rate_later")) { vm.rateLater() }
            SecondaryButton("Rate on Play", Modifier.weight(1f).testTag("rate_now"), icon = EllaIcons.star) { vm.rateFromCard() }
        }
    }
}

/** Every word in the learner's level is learned: offer the next one. */
@Composable
private fun LevelUpCard(vm: AppViewModel) {
    val lv = vm.state.activeLevel
    val next = WordBank.levelNumbers.firstOrNull { it > lv }
    Spacer(Modifier.height(14.dp))
    Card(Modifier.fillMaxWidth().testTag("level_up"), color = Ella.doneWash) {
        Label("Level complete", color = Ella.doneText)
        Txt("You've learned all of ${WordBank.level(lv).title}!", display(22.sp, lineHeight = 25.sp))
        if (next != null) {
            Note("Ready for ${WordBank.level(next).title}? Words like ${WordBank.level(next).examples.take(3).joinToString(", ")}.", color = Ella.ink)
            PrimaryButton("Move up to level $next", Modifier.testTag("level_up_go")) { vm.chooseLevel(next, fromSettings = false) }
        } else Note("That's every level. Keep reviewing to make the words stick for good.", color = Ella.ink)
    }
}

/** This week, Monday to Sunday: a tick on each day with practice, and the streak with Ella's flame. */
@Composable
private fun WeekStrip(vm: AppViewModel, streak: Int) {
    val today = localDate(vm.now())
    val monday = today.minus(DatePeriod(days = today.dayOfWeek.ordinal))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dims.cardRadius)).background(Ella.white)
            .border(1.5.dp, Ella.hairline, RoundedCornerShape(Dims.cardRadius)).padding(horizontal = 14.dp, vertical = 12.dp).testTag("week_strip"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            StreakFlame(26.dp, lit = streak > 0)
            Txt("$streak", display(18.sp, lineHeight = 18.sp), Modifier.testTag("streak"))
        }
        (0 until 7).forEach { i ->
            val d = monday.plus(DatePeriod(days = i))
            val did = (vm.state.history[d.toString()] ?: 0) > 0 || vm.state.streakLast == d.toString()
            val isToday = d == today
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(dayLetter(d.dayOfWeek), sans(12.sp, if (isToday) FontWeight.Bold else FontWeight.SemiBold), color = if (isToday) Ella.purple else Ella.muted)
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .background(if (did) Ella.purple else if (d > today) Color.Transparent else Ella.inkA(0.06f))
                        .then(if (isToday && !did) Modifier.border(2.dp, Ella.purple, CircleShape) else if (d > today) Modifier.border(1.5.dp, Ella.hairline, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { if (did) EllaIcon(EllaIcons.tick, 16.dp, Ella.white) }
            }
        }
    }
}

/** Today's word, on Word of the day's pink as in the Ella app, with its sentence and its sound. */
@Composable
private fun WordOfTheDay(vm: AppViewModel, word: String, learned: Boolean, onOpen: () -> Unit) {
    val w = WordBank[word]
    val ex = Example.parse(w.examples[0])
    Card(Modifier.fillMaxWidth().press(onClick = onOpen).testTag("word_of_day"), color = Ella.missWash, radius = Dims.bigCardRadius) {
        Label("Word of the day", color = Ella.missText)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(Ella.white), contentAlignment = Alignment.Center) { Txt(w.emoji, sans(28.sp)) }
            Column(Modifier.weight(1f)) {
                Txt(w.word, display(32.sp, lineHeight = 34.sp))
                Txt(if (learned) "${w.pos} · one of your words" else "${w.pos} · coming up next", sans(13.sp, FontWeight.SemiBold), color = Ella.muted)
            }
            ShareButton("Share this word", Modifier.testTag("wotd_share"), light = true) { vm.shareWord(word) }
            SayButton({ vm.sayAll(listOf(w.word, ex.full)) }, Modifier.testTag("wotd_audio"), desc = "Hear the word and a sentence", light = true)
        }
        Txt(w.meaningIn(vm.language), sans(18.sp, FontWeight.Bold, lineHeight = 24.sp))
        SentenceRow(ex, vm, tag = "wotd_sentence")
    }
}

/**
 * Daily reminders are on by default. After the first practice, the phone asks once for permission to show them;
 * if the learner says no, the reminder is switched off (they can turn it on again in Settings).
 */
@Composable
private fun AskToNotifyOnce(vm: AppViewModel) {
    val ask = rememberNotificationAsk()
    LaunchedEffect(Unit) {
        if (vm.state.reminderOn && !vm.canNotify()) ask { granted -> vm.reminderPermissionAnswered(granted) }
        else vm.reminderPermissionAnswered(true)
    }
}

/** Switches the reminder on or off, first asking the phone for permission to notify when it needs it. */
@Composable
internal fun rememberReminderSwitch(vm: AppViewModel, onRefused: () -> Unit): (Boolean, Int) -> Unit {
    val ask = rememberNotificationAsk()
    return { on, hour ->
        if (on && !vm.canNotify()) ask { granted -> vm.setReminder(granted, hour); if (!granted) onRefused() }
        else vm.setReminder(on, hour)
    }
}
