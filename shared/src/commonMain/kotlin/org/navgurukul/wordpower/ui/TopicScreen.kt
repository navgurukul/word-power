package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.TOPIC_NEW

/** A topic's colours: Ella's washes in turn, by the topic's place in the list. */
internal fun topicLook(slug: String) = LevelLook.of(Groups.order(slug) % 5 + 1)

/**
 * The one place the learner's level is shown and changed: "Your level · Level 3 Everyday · Change". Everything below it
 * (topics, word of the day, My words) comes from that level; other levels appear only after switching here.
 */
@Composable
fun LevelSwitcher(vm: AppViewModel, modifier: Modifier = Modifier) {
    vm.tick // recompose when learner data changes
    val lv = WordBank.level(vm.state.activeLevel)
    val shape = RoundedCornerShape(Dims.cardRadius)
    Row(
        modifier.fillMaxWidth().press { vm.openLevels(fromSettings = false) }.clip(shape).background(Ella.white)
            .border(1.5.dp, Ella.hairline, shape).padding(horizontal = 14.dp, vertical = 12.dp).testTag("level_switcher")
            .semantics { contentDescription = "Your level: ${lv.title}. Change level" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LevelDisc(lv.n, size = 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Label("Your level")
            Txt(lv.title, sans(16.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Txt("Change", sans(14.sp, FontWeight.Bold), color = Ella.purple)
        Spacer(Modifier.width(6.dp))
        EllaIcon(EllaIcons.chevron, 14.dp, Ella.purple)
    }
}

/** The topics of the learner's level in their usual order (topics with only a few words in this level last), two to a row. */
@Composable
fun TopicGrid(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    val groups = WordBank.groupsIn(vm.state.activeLevel).sortedBy { it.second.size < SMALL_TOPIC }
    TileGrid(groups, phone = 2, min = 180.dp, Modifier.padding(bottom = 10.dp)) { (g, _), m -> TopicTile(vm, g.slug, m) }
}

/** A topic with fewer words than this in a level goes to the end of the grid. */
private const val SMALL_TOPIC = 5

@Composable
private fun TopicTile(vm: AppViewModel, slug: String, modifier: Modifier) {
    vm.tick // recompose when learner data changes
    val g = Groups[slug]
    val look = topicLook(slug)
    val (learned, total) = vm.state.groupProgress(slug)
    Column(
        modifier.press { vm.openTopic(slug) }.clip(RoundedCornerShape(Dims.cardRadius)).background(look.tint)
            .padding(horizontal = 14.dp, vertical = 14.dp).testTag("topic_$slug"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Txt(g.name, display(17.sp, lineHeight = 19.sp), if (wide) Modifier.weight(1f) else Modifier, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Txt(if (learned == total) "All $total learned" else "$learned of $total learned", sans(12.5.sp, FontWeight.SemiBold), color = look.label, maxLines = 1)
        Bar(if (total == 0) 0f else learned.toFloat() / total, color = look.color, track = Ella.whiteA(0.8f), height = 6.dp)
    }
}

/** One topic of the learner's level: practise it, and the words already learned in it. New words stay hidden until met in practice. */
@Composable
fun TopicScreen(vm: AppViewModel, slug: String, onOpenWord: (String) -> Unit) {
    vm.tick // recompose when learner data changes
    val st = vm.state
    val g = Groups[slug]
    val look = topicLook(slug)
    val lv = WordBank.level(st.activeLevel)
    val words = WordBank.inLevel(st.activeLevel).filter { it.group == slug }
    val learned = words.filter { it.word in st.cards }
    val left = words.size - learned.size
    val due = st.dueWords(vm.now()).count { w -> words.any { it.word == w } }
    SystemBack { vm.goHome() }

    BoxWithConstraints { val side = sidePadding(maxWidth); val columns = if (wide) columnsIn(maxWidth - side * 2, 300.dp, 10.dp) else 1; LazyColumn(
        Modifier.fillMaxSize().systemBarsPadding().testTag("topic_screen"),
        contentPadding = PaddingValues(start = side, end = side, top = if (wide) 28.dp else 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(EllaIcons.back, "Back", Modifier.testTag("topic_back")) { vm.goHome() }
                Spacer(Modifier.width(12.dp))
                Txt(lv.title, sans(14.sp, FontWeight.SemiBold), color = Ella.muted)
            }
        }
        item {
            Card(Modifier.fillMaxWidth().padding(top = 10.dp), color = look.tint, radius = Dims.bigCardRadius) {
                Label("Topic", color = look.label)
                Txt(g.name, display(28.sp, lineHeight = 30.sp), Modifier.testTag("topic_title"))
                Txt("${learned.size} of ${words.size} words learned", sans(14.sp, FontWeight.SemiBold), color = look.label)
                Bar(if (words.isEmpty()) 0f else learned.size.toFloat() / words.size, color = look.color, track = Ella.whiteA(0.8f), height = 8.dp)
                val (label, note) = when {
                    left > 0 -> "Learn ${minOf(left, TOPIC_NEW)} new ${g.name.lowercase()} words" to
                        (if (due > 0) "Plus $due of your words from this topic that are due." else "$left still to discover in this topic.")
                    due > 0 -> "Review $due ${if (due == 1) "word" else "words"}" to "You've met every word in this topic. Keep them fresh."
                    learned.isNotEmpty() -> "Practise this topic again" to "You've learned every word here. A quick run keeps them strong."
                    else -> "" to ""
                }
                if (label.isNotEmpty()) {
                    Note(note, color = Ella.ink, size = 14f)
                    PrimaryButton(label, Modifier.then(if (wide) Modifier.widthIn(max = Wide.button) else Modifier).testTag("topic_practise")) { vm.startSession(group = slug) }
                }
            }
        }
        if (learned.isEmpty()) item {
            Note("Words you learn in this topic will collect here.", Modifier.fillMaxWidth().padding(vertical = 18.dp).testTag("topic_empty"))
        } else {
            item { SectionTitle("Your ${g.name.lowercase()} words") }
            rows(learned, columns, key = { it.word }) { w, m -> WordRow(vm, w, m.testTag("word_${w.word}")) { onOpenWord(w.word) } }
        }
        if (left > 0 && learned.isNotEmpty()) item {
            Row(Modifier.padding(top = 10.dp).testTag("topic_left"), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Ella.lilac), contentAlignment = Alignment.Center) { EllaIcon(EllaIcons.lock, 14.dp, Ella.purple) }
                Spacer(Modifier.width(10.dp))
                Note("$left more to discover in practice", size = 14f)
            }
        }
        if (vm.showsGrammarPower) item {
            GrammarCard(vm, vm.grammarFor(slug), "Grammar for ${g.name.lowercase()} words", "topic", Modifier.padding(top = 14.dp))
        }
    } }
}
