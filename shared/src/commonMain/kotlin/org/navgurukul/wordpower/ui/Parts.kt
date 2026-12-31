package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.domain.EllaLink
import org.navgurukul.wordpower.domain.GrammarLinks
import org.navgurukul.wordpower.domain.Scheduler

/** A section's heading between cards: Baloo 2, quiet and small. */
@Composable
internal fun SectionTitle(t: String, modifier: Modifier = Modifier) =
    Txt(t, display(20.sp), modifier.padding(top = 26.dp, bottom = 10.dp, start = 2.dp))

/** One number and what it counts, on Ella's soft purple. */
@Composable
internal fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = Ella.cardWash, lead: (@Composable () -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(color).padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            lead?.let { it(); Spacer(Modifier.width(6.dp)) }
            Txt(value, display(26.sp), maxLines = 1)
        }
        Txt(label, sans(12.5.sp, FontWeight.SemiBold), color = Ella.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A practice card on its own wash, as Ella's mode cards are: the name in Baloo 2, a line under it,
 * and a glyph on a disc of the card's colour. A card that can't be used now goes grey.
 */
@Composable
internal fun ModeTile(
    title: String, meta: String, wash: Color, color: Color, icon: EllaIconData,
    modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit,
) {
    Column(
        modifier.heightIn(min = 128.dp).press(enabled, onClick = onClick).clip(RoundedCornerShape(Dims.cardRadius))
            .background(if (enabled) wash else Ella.lockedWash).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(40.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
            EllaIcon(icon, 22.dp, Ella.white)
        }
        Spacer(Modifier.height(14.dp))
        Txt(title, display(19.sp, lineHeight = 21.sp), color = if (enabled) Ella.ink else Ella.inkA(0.5f))
        Txt(meta, sans(13.sp, FontWeight.SemiBold), color = Ella.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A word's picture: its emoji on the wash of its level. */
@Composable
internal fun WordPicture(w: Word, modifier: Modifier = Modifier, size: Int = 44) {
    Box(modifier.size(size.dp).clip(RoundedCornerShape((size * 0.32f).dp)).background(LevelLook.of(w.level).tint), contentAlignment = Alignment.Center) {
        Txt(w.emoji, sans((size * 0.48f).sp))
    }
}

/** One learned word on a list: picture, word, meaning in the learner's language, and its strength. */
@Composable
internal fun WordRow(vm: AppViewModel, w: Word, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = vm.state.cards[w.word]
    Row(
        modifier.fillMaxWidth().press(onClick = onClick).clip(RoundedCornerShape(20.dp)).background(Ella.white)
            .border(1.5.dp, Ella.hairline, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WordPicture(w)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Txt(w.word, sans(17.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Txt(w.meaningIn(vm.language), sans(14.sp), color = Ella.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (c != null) {
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Meter(Scheduler.stage(c), Modifier.width(54.dp))
                Spacer(Modifier.height(5.dp))
                Txt(Scheduler.STAGE_NAMES[Scheduler.stage(c)], sans(11.5.sp, FontWeight.SemiBold), color = Ella.muted)
            }
        }
    }
}

/**
 * "Speak with Ella": the words to practise and a button that opens Ella straight into a talk about them.
 * Drawn in Ella's ink, as her live cards are, with Ella herself peeking in.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EllaCard(vm: AppViewModel, words: List<String>, title: String, body: String, tag: String = "ella_card", modifier: Modifier = Modifier) {
    if (!vm.ellaOn) return
    val shown = words.take(EllaLink.MAX_WORDS)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Dims.bigCardRadius)).background(Ella.ink).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label("Speak with Ella", color = Ella.whiteA(0.6f))
                Txt(title, display(22.sp, lineHeight = 25.sp), color = Ella.white)
            }
            Spacer(Modifier.width(10.dp))
            EllaMascot(Modifier.width(74.dp))
        }
        Txt(body, sans(14.5.sp, lineHeight = 20.sp), color = Ella.whiteA(0.8f))
        if (shown.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { w ->
                Box(Modifier.clip(CircleShape).background(Ella.whiteA(0.14f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Txt(w, sans(13.sp, FontWeight.Bold), color = Ella.white)
                }
            }
        }
        PrimaryButton(
            if (shown.isEmpty()) "Open Ella" else "Talk about these words", Modifier.testTag(tag),
            color = Ella.white, textColor = Ella.ink, icon = EllaIcons.bubble,
        ) { vm.openElla(shown) }
    }
}

/** Words in 'quotes' (the words a line talks about) in bold colour, the quote marks hidden; apostrophes inside words stay. */
internal fun quotedWords(text: String, color: Color) = buildAnnotatedString {
    var at = 0
    QUOTED.findAll(text).forEach { m ->
        append(text.substring(at, m.range.first))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
        at = m.range.last + 1
    }
    append(text.substring(at))
}
private val QUOTED = Regex("(?<![A-Za-z])'(.+?)'(?![A-Za-z])")

/**
 * A Grammar Power lesson that goes with what the learner is doing here: what kind of link it is ([label]), the
 * lesson, what it teaches, and a button that opens it (or gets Grammar Power). [place] names the card in analytics.
 */
@Composable
internal fun GrammarCard(vm: AppViewModel, lesson: GrammarLinks.Lesson?, label: String, place: String, modifier: Modifier = Modifier) {
    if (!vm.showsGrammarPower || lesson == null) return
    val has = vm.hasGrammarPower()
    Card(modifier.fillMaxWidth().testTag("grammar_$place")) {
        Label(label)
        Txt(lesson.title, display(20.sp, lineHeight = 23.sp))
        Txt(quotedWords(lesson.why, Ella.purple), sans(14.5.sp, lineHeight = 20.sp), color = Ella.muted)
        SecondaryButton(
            if (has) "Open this lesson in Grammar Power" else "Learn it free in Grammar Power",
            Modifier.testTag("open_grammar_$place"), icon = EllaIcons.book,
        ) { vm.openGrammarPower(lesson, place) }
    }
}
