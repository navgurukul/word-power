package org.navgurukul.wordpower.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.Screen
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.SpeedRound

/** How long a right or wrong answer stays coloured before the next word. */
private const val SHOW_ANSWER_MS = 450L
private const val SHOW_MISS_MS = 900L

/** The speed round: a clock running down, one word, four meanings. Each tap scores and moves on. */
@Composable
fun SpeedScreen(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    val r = vm.speed ?: return
    var now by remember { mutableLongStateOf(vm.now()) }
    // The clock: tick a few times a second; at zero the round ends.
    LaunchedEffect(r) {
        while (true) {
            now = vm.now()
            if (r.isOver(now)) { vm.finishSpeedRound(); break }
            delay(100)
        }
    }
    // After an answer, show it briefly, then the next word.
    LaunchedEffect(r.answered) {
        val chosen = r.chosen ?: return@LaunchedEffect
        delay(if (chosen == r.current) SHOW_ANSWER_MS else SHOW_MISS_MS)
        vm.nextSpeed()
    }
    SystemBack { vm.finishSpeedRound() }
    val left = ((r.msLeft(now) + 999) / 1000).toInt()
    StudyFrame("Speed round", "${left}s · score ${r.score}", r.msLeft(now).toFloat() / (r.seconds * 1000f), vm::finishSpeedRound, card = r.current) {
        Label("Choose the meaning")
        Txt(r.current, display(40.sp, lineHeight = 42.sp), Modifier.testTag("speed_word"))
        Choices(r.options, r.chosen == null, { vm.answerSpeed(it.word) }) { n, o, m ->
            val st = when {
                r.chosen == null -> OptState.IDLE
                o.word == r.current -> OptState.RIGHT
                o.word == r.chosen -> OptState.WRONG
                else -> OptState.IDLE
            }
            OptionRow(n, o.meaningIn(vm.language), m.testTag("speed_opt_${o.word}"), st, enabled = r.chosen == null, native = true) {
                vm.answerSpeed(o.word)
            }
        }
    }
}

/** The result: the score, the best score, and the words to look at again. */
@Composable
fun SpeedDoneScreen(vm: AppViewModel, s: Screen.SpeedDone) {
    var detail by remember { mutableStateOf<String?>(null) }
    SystemBack { vm.goHome() }
    Box(Modifier.fillMaxSize()) {
        StudyFrame("Speed round", "Time's up", 1f, null) {
            Label("Your score")
            Txt("${s.score}", display(64.sp, lineHeight = 64.sp), Modifier.testTag("speed_score"))
            Txt(
                when {
                    s.newBest && s.best > 0 -> "New best score!"
                    else -> "Your best is ${s.best}."
                },
                sans(17.sp, FontWeight.Bold), Modifier.testTag("speed_best"), color = if (s.newBest) Ella.orangeText else Ella.ink,
            )
            Note("You answered ${s.answered} and got ${s.score} right in ${SpeedRound.SECONDS} seconds.", size = 15f)
            if (s.missed.isNotEmpty()) {
                Label("Look at these again")
                s.missed.filter(WordBank::has).take(10).forEach { w ->
                    WordRow(vm, WordBank[w], Modifier.testTag("speed_missed_$w")) { detail = w }
                }
            }
            PrimaryButton("Play again", Modifier.testTag("speed_again"), enabled = vm.canPlaySpeed) { vm.startSpeedRound() }
            SecondaryButton("Back to home", Modifier.testTag("speed_home")) { vm.goHome() }
        }
        if (s.newBest && s.score >= 5) Confetti(Modifier.fillMaxSize())
        detail?.let { WordSheet(vm, it) { detail = null } }
    }
}
