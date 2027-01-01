package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.Scheduler

/** Which learned words My words shows. */
enum class WordFilter(val label: String) { ALL("All"), SAVED("Saved"), DUE("Due now"), TRICKY("Tricky"), LEARNING("Learning"), MASTERED("Mastered") }

/**
 * The learned words of the learner's level matching [filter] and [query], in word-bank order. Words not learned yet
 * are never listed, except under Saved: the learner's starred words from any level, newest first.
 */
fun filterWords(vm: AppViewModel, filter: WordFilter, query: String): List<Word> {
    val st = vm.state
    val now = vm.now()
    val tricky = if (filter == WordFilter.TRICKY) st.trickyWords().toSet() else emptySet()
    val q = query.trim().lowercase()
    fun matches(w: Word) = q.isEmpty() || w.word.contains(q) || w.definition.lowercase().contains(q) || w.meaningIn(vm.language).lowercase().contains(q)
    if (filter == WordFilter.SAVED) return st.saved.filter(WordBank::has).reversed().map { WordBank[it] }.filter(::matches)
    return WordBank.inLevel(st.activeLevel).filter { w ->
        val c = st.cards[w.word] ?: return@filter false
        val keep = when (filter) {
            WordFilter.ALL, WordFilter.SAVED -> true
            WordFilter.DUE -> c.due <= now
            WordFilter.TRICKY -> w.word in tricky
            WordFilter.LEARNING -> Scheduler.stage(c) in 1..3
            WordFilter.MASTERED -> Scheduler.stage(c) == 5
        }
        keep && matches(w)
    }
}

@Composable
fun WordsTab(vm: AppViewModel, onOpen: (String) -> Unit) {
    vm.tick // recompose when learner data changes
    val st = vm.state
    var filter by rememberSaveable { mutableStateOf(WordFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val learnedCount = st.learnedInLevel().size
    val shown = filterWords(vm, filter, query)
    val counts = WordFilter.entries.associateWith { filterWords(vm, it, "").size }

    BoxWithConstraints { val side = sidePadding(maxWidth); val columns = if (wide) columnsIn(maxWidth - side * 2, 300.dp, 10.dp) else 1; LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().testTag("words_list"),
        contentPadding = PaddingValues(start = side, end = side, top = if (wide) 28.dp else 18.dp, bottom = pageEnd),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt("My words", display(30.sp))
                Note(if (learnedCount == 0) "Words you learn in this level will collect here." else "$learnedCount learned in this level. Tap a word to hear it again.", Modifier.testTag("words_count"))
                Spacer(Modifier.height(8.dp))
                LevelSwitcher(vm, if (wide) Modifier.widthIn(max = Wide.button) else Modifier)
            }
        }
        if (learnedCount == 0 && st.saved.isEmpty()) {
            item { EmptyWords(vm) }
        } else {
            item { SearchField(query, { query = it }, Modifier.padding(top = 8.dp)) }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WordFilter.entries.forEach { f ->
                        val sel = f == filter
                        Row(
                            Modifier.height(38.dp).press(role = Role.Tab) { filter = f }.semantics { selected = sel }.clip(CircleShape)
                                .background(if (sel) Ella.purple else Ella.white)
                                .then(if (sel) Modifier else Modifier.border(1.5.dp, Ella.edge, CircleShape))
                                .padding(horizontal = 14.dp).testTag("filter_${f.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Txt(f.label, sans(13.5.sp, FontWeight.Bold), color = if (sel) Ella.white else Ella.ink)
                            Txt("${counts[f]}", sans(13.5.sp, FontWeight.Bold), color = if (sel) Ella.whiteA(0.75f) else Ella.muted)
                        }
                    }
                }
            }
            // Practice is for learned words: a saved word not learned yet comes up in its level's lessons.
            val practisable = shown.filter { it.word in st.cards }
            if (filter in setOf(WordFilter.DUE, WordFilter.TRICKY, WordFilter.SAVED) && practisable.isNotEmpty() && query.isBlank()) item {
                PrimaryButton(if (practisable.size == 1) "Practise this word" else "Practise these ${minOf(practisable.size, 20)} words", Modifier.testTag("practise_filter")) { vm.startSession(only = practisable.map { it.word }.take(20)) }
            }
            if (shown.isEmpty()) item {
                Note(
                    if (query.isNotBlank()) "No learned word matches “${query.trim()}”." else when (filter) {
                        WordFilter.SAVED -> "No saved words yet. Open any word and tap “Save word” to keep it here."
                        WordFilter.DUE -> "Nothing is due. Your words are resting until their next review."
                        WordFilter.TRICKY -> "No tricky words. Words you miss will show up here."
                        WordFilter.MASTERED -> "No mastered words yet. A word is mastered once you remember it for a month."
                        else -> "No words here yet."
                    },
                    Modifier.fillMaxWidth().padding(vertical = 28.dp).testTag("words_empty"), align = TextAlign.Center,
                )
            }
            if (filter == WordFilter.SAVED) rows(shown, columns, key = { it.word }) { w, m -> WordRow(vm, w, m.testTag("word_${w.word}")) { onOpen(w.word) } }
            else shown.groupBy { it.group }.entries.sortedBy { Groups.order(it.key) }.forEach { (g, ws) ->
                item(key = "g$g") { val (l, t) = st.groupProgress(g); GroupHeader(g, t, l) }
                rows(ws, columns, key = { it.word }) { w, m -> WordRow(vm, w, m.testTag("word_${w.word}")) { onOpen(w.word) } }
            }
            if (filter == WordFilter.ALL && query.isBlank()) item { StillToDiscover(vm) }
        }
    } }
}

/** Ella's search field: a white pill with the search glyph, and a clear button once something is typed. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        query, onChange,
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("word_search"),
        singleLine = true, textStyle = sans(16.sp), cursorBrush = SolidColor(Ella.purple),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(Ella.white)
                    .border(if (focused) 2.dp else 1.5.dp, if (focused) Ella.purple else Ella.edge, CircleShape).padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EllaIcon(EllaIcons.search, 20.dp, Ella.muted)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Txt("Search your words or meanings", sans(16.sp), color = Ella.inkA(0.4f), maxLines = 1)
                    inner()
                }
                if (query.isNotEmpty()) RoundButton(EllaIcons.close, "Clear search", Modifier.size(36.dp)) { onChange("") }
            }
        },
    )
}

/** A topic's heading on My words: its name, and how many of its words in this level are learned. */
@Composable
private fun GroupHeader(slug: String, total: Int, learned: Int) {
    val look = topicLook(slug)
    Column(Modifier.padding(top = 16.dp, bottom = 4.dp).testTag("group_$slug"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(look.color))
            Spacer(Modifier.width(10.dp))
            Txt(Groups[slug].name, display(18.sp), Modifier.weight(1f))
            Txt("$learned / $total", sans(13.sp, FontWeight.SemiBold), color = Ella.muted)
        }
        Bar(if (total == 0) 0f else learned.toFloat() / total, color = look.color, height = 6.dp)
    }
}

/** Words not learned yet stay hidden: this card only says how many of this level's words wait. */
@Composable
private fun StillToDiscover(vm: AppViewModel) {
    val left = WordBank.inLevel(vm.state.activeLevel).count { it.word !in vm.state.cards }
    if (left == 0) return
    Card(Modifier.fillMaxWidth().padding(top = 18.dp).testTag("still_to_discover"), color = Ella.lilac, radius = Dims.bigCardRadius) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Ella.purple), contentAlignment = Alignment.Center) { EllaIcon(EllaIcons.lock, 18.dp, Ella.white) }
            Spacer(Modifier.width(12.dp))
            Txt("$left words still to discover in this level", display(19.sp, lineHeight = 22.sp), Modifier.weight(1f))
        }
        Txt("They unlock as you learn them in practice. Meeting a word first inside a lesson helps you remember it. Pick a topic on Home to learn its words next.", sans(14.sp, lineHeight = 20.sp), color = Ella.inkA(0.75f))
        SecondaryButton("Learn 5 new words", Modifier.testTag("discover_more")) { vm.startSession(5) }
    }
}

@Composable
private fun EmptyWords(vm: AppViewModel) {
    Column(Modifier.pane(Wide.sheet).padding(top = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EllaMascot(Modifier.width(150.dp).offset(y = 2.dp))
        Card(Modifier.fillMaxWidth(), radius = Dims.bigCardRadius) {
            Txt("No words yet", display(22.sp), Modifier.fillMaxWidth(), align = TextAlign.Center)
            Note("Each word you learn appears here with its meaning, sentences and how strong it is in your memory.", Modifier.fillMaxWidth(), align = TextAlign.Center)
            PrimaryButton("Learn my first words", Modifier.testTag("words_start")) { vm.startSession() }
        }
    }
}

/** A word's own sheet: meaning, sentences, how strong it is, and Ella. */
@Composable
fun WordSheet(vm: AppViewModel, word: String, onClose: () -> Unit) {
    vm.tick // recompose when learner data changes
    val w = WordBank[word]; val c = vm.state.cards[word]; val st = Scheduler.stage(c)
    Sheet(onClose, Modifier.testTag("word_dialog")) {
        WordHeader(w, vm, big = false)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(w.pos, bg = Ella.cardWash, fg = Ella.inkA(0.7f))
            val look = topicLook(w.group)
            Chip(Groups[w.group].name, bg = look.tint, fg = look.label)
        }
        SoundItOut(w, vm)
        Meanings(w, vm.language)
        w.examples.forEachIndexed { i, e -> SentenceRow(Example.parse(e), vm, tag = "dialog_sentence_$i") }
        if (c != null) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ella.cardWash).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(Scheduler.STAGE_NAMES[st], display(18.sp), Modifier.weight(1f))
                    Meter(st, Modifier.width(90.dp))
                }
                Txt("Next review ${Scheduler.whenText(c.due, vm.now())}", sans(13.5.sp, FontWeight.SemiBold), color = Ella.muted)
                Txt(
                    if (c.known) "You knew this one already." else "Practised ${c.reps} ${if (c.reps == 1) "time" else "times"}" + if (c.lapses > 0) " · missed ${c.lapses}" else "",
                    sans(13.5.sp, FontWeight.SemiBold), color = Ella.muted,
                )
            }
            if (vm.ellaOn) PrimaryButton("Say it with Ella", Modifier.testTag("dialog_ella"), color = Ella.ink, icon = EllaIcons.bubble) { vm.openElla(listOf(word)) }
        } else {
            Note("Coming up in your lessons. You'll practise it there.", size = 14f)
        }
        GrammarCard(vm, vm.grammarForWord(word), "Use \"$word\" in a sentence", "word")
        val saved = vm.isSaved(word)
        SecondaryButton(
            if (saved) "Saved · tap to remove" else "Save word", Modifier.testTag("dialog_save").semantics { selected = saved },
            icon = EllaIcons.star, iconColor = if (saved) Ella.sun else Ella.ink,
        ) { vm.toggleSaved(word) }
        SecondaryButton("Share this word", Modifier.testTag("dialog_share"), icon = EllaIcons.share) { vm.shareWord(word) }
        SecondaryButton("Close", Modifier.testTag("dialog_close"), onClick = onClose)
    }
}
