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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Days
import org.navgurukul.wordpower.domain.Growth
import org.navgurukul.wordpower.domain.Milestone
import org.navgurukul.wordpower.domain.Milestones
import org.navgurukul.wordpower.domain.Scheduler

@Composable
fun ProgressTab(vm: AppViewModel, onOpenBadge: (Milestone) -> Unit) {
    vm.tick // recompose when learner data changes
    val st = vm.state
    val now = vm.now()
    val streak = st.currentStreak(Days.key(now), Days.key(now - DAY_MS))
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = Dims.gutter).padding(top = 18.dp, bottom = TabBarClearance).testTag("progress_tab"),
    ) {
        Txt("Progress", display(30.sp))
        Note("Every answer makes a memory a little stronger.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${st.cards.size}", "words learned", Modifier.weight(1f).testTag("p_learned"))
            Stat("${st.mastered()}", "mastered", Modifier.weight(1f), color = Ella.blueWash)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("$streak", "day streak", Modifier.weight(1f), color = Ella.orangeWash) { StreakFlame(22.dp, lit = streak > 0) }
            Stat("${maxOf(st.bestStreak, streak)}", "best streak", Modifier.weight(1f), color = Ella.orangeWash)
        }
        if (streak >= 2 || st.cards.size >= 10) {
            Spacer(Modifier.height(10.dp))
            SecondaryButton(if (streak >= 2) "Share my $streak-day streak" else "Share my progress", Modifier.testTag("share_streak"), icon = EllaIcons.share) {
                vm.share(if (streak >= 2) Growth.streak(streak, st.cards.size) else Growth.invite(st.cards.size))
            }
        }

        SectionTitle("Last 5 weeks")
        Card(Modifier.fillMaxWidth()) { Calendar(vm) }

        SectionTitle("Word strength")
        Card(Modifier.fillMaxWidth()) { Strength(vm) }

        SectionTitle("Reviews coming up")
        Card(Modifier.fillMaxWidth()) { Forecast(vm) }

        SectionTitle("Your level")
        LevelSwitcher(vm)
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth().testTag("level_progress"), gap = 10.dp) {
            val (learned, total) = st.levelProgress(st.activeLevel)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt("Words learned", sans(15.sp, FontWeight.Bold), Modifier.weight(1f))
                Txt("$learned / $total", sans(13.sp, FontWeight.SemiBold), color = Ella.muted)
            }
            Bar(if (total == 0) 0f else learned.toFloat() / total, color = LevelLook.of(st.activeLevel).color, height = 6.dp)
            val topics = WordBank.groupsIn(st.activeLevel)
            val done = topics.count { (_, ws) -> ws.all { it.word in st.cards } }
            Txt("$done of ${topics.size} topics complete", sans(13.sp, FontWeight.SemiBold), color = Ella.muted)
        }

        SectionTitle("Badges")
        val ms = Milestones.of(st)
        Note("${ms.count { it.earned }} of ${ms.size} earned. Tap one to share it.", Modifier.padding(start = 2.dp, bottom = 10.dp), size = 14f)
        ms.chunked(3).forEach { row ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { m -> BadgeTile(m, Modifier.weight(1f)) { onOpenBadge(m) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(14.dp))
        InviteCard(vm)
    }
}

@Composable
private fun BadgeTile(m: Milestone, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.press(onClick = onClick).clip(shape).background(Ella.white).border(1.5.dp, Ella.hairline, shape)
            .semantics(mergeDescendants = true) { contentDescription = "${m.title}: ${if (m.earned) "earned" else "${m.value} of ${m.goal}"}" }
            .padding(horizontal = 8.dp, vertical = 14.dp).testTag("badge_${m.goal}_${m.title.first()}"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BadgeDisc(m, 60.dp)
        Txt(m.title, sans(13.sp, FontWeight.Bold), color = if (m.earned) Ella.ink else Ella.muted, align = TextAlign.Center, maxLines = 2)
        if (!m.earned) Bar(m.fraction, Modifier.padding(horizontal = 6.dp), color = badgeLook(m).color, height = 5.dp)
    }
}

/** Five weeks of practice, Monday to Sunday: deeper purple on days with more answers. */
@Composable
private fun Calendar(vm: AppViewModel) {
    val today = localDate(vm.now())
    val start = today.minus(today.dayOfWeek.isoDayNumber - 1 + 28, DateTimeUnit.DAY)
    val days = (0 until 35).map { start.plus(it, DateTimeUnit.DAY) }
    val counts = days.map { vm.state.history[it.toString()] ?: 0 }
    val active = days.indices.count { counts[it] > 0 && days[it] <= today }
    val total = counts.sum()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { d -> Txt(dayLetter(d), mono(), Modifier.weight(1f), align = TextAlign.Center) }
    }
    days.chunked(7).forEachIndexed { wi, week ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            week.forEachIndexed { di, d ->
                val n = counts[wi * 7 + di]
                val level = when { n == 0 -> 0f; n < 10 -> .35f; n < 25 -> .65f; else -> 1f }
                val shape = RoundedCornerShape(8.dp)
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(shape)
                        .background(if (d > today) Color.Transparent else if (level == 0f) Ella.inkA(0.06f) else Ella.purple.copy(alpha = level))
                        .then(if (d == today) Modifier.border(2.dp, Ella.purple, shape) else Modifier),
                )
            }
        }
    }
    Txt("$active ${if (active == 1) "day" else "days"} of practice · $total answers", sans(13.sp, FontWeight.SemiBold), Modifier.testTag("calendar_summary"), color = Ella.muted)
}

/** How many words sit at each strength, as one stacked bar with a key. */
@Composable
private fun Strength(vm: AppViewModel) {
    val stages = (1..5).map { s -> s to vm.state.cards.values.count { Scheduler.stage(it) == s } }
    val total = stages.sumOf { it.second }
    val shades = listOf(.2f, .4f, .6f, .8f, 1f)
    if (total == 0) {
        Note("Learn some words and you'll see them grow from New to Mastered here.", size = 14f); return
    }
    Row(Modifier.fillMaxWidth().height(16.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        stages.forEachIndexed { i, (_, n) -> if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(Ella.purple.copy(alpha = shades[i]))) }
    }
    stages.forEachIndexed { i, (s, n) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(Ella.purple.copy(alpha = shades[i])))
            Spacer(Modifier.width(10.dp))
            Txt(Scheduler.STAGE_NAMES[s], sans(14.sp, FontWeight.Bold), Modifier.width(78.dp))
            Txt(Scheduler.STAGE_DESC[s], sans(13.sp), Modifier.weight(1f), color = Ella.muted)
            Txt("$n", display(17.sp))
        }
    }
}

/** Reviews due on each of the next seven days. */
@Composable
private fun Forecast(vm: AppViewModel) {
    val zone = TimeZone.currentSystemDefault()
    val today = localDate(vm.now())
    val today0 = today.atStartOfDayIn(zone).toEpochMilliseconds()
    val counts = (0 until 7).map { i ->
        val end = today0 + (i + 1) * DAY_MS
        val start = if (i == 0) Long.MIN_VALUE else today0 + i * DAY_MS
        vm.state.cards.values.count { it.due in start until end }
    }
    val max = maxOf(4, counts.max())
    Row(Modifier.fillMaxWidth().height(104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        counts.forEachIndexed { i, n ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                Txt(if (n > 0) "$n" else "", display(13.sp))
                Box(
                    Modifier.fillMaxWidth(0.7f).fillMaxHeight(0.6f * n / max + 0.03f)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(if (i == 0) Ella.purple else Ella.lilac),
                )
                Txt(if (i == 0) "Today" else dayName(today.plus(i, DateTimeUnit.DAY).dayOfWeek).take(3), sans(11.sp, FontWeight.SemiBold), color = Ella.muted, maxLines = 1)
            }
        }
    }
}
