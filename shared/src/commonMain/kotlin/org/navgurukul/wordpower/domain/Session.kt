package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** New words in one topic practice, and learned words in a topic run-through once it has nothing new or due. */
const val TOPIC_NEW = 5
const val TOPIC_REVIEW = 12

enum class Kind { INTRO, NEW, REV }
data class Item(val word: String, val kind: Kind)

/**
 * Question types, roughly from easiest (recognise) to hardest (produce). Each word climbs this ladder as it gets
 * stronger, meeting the same word in different ways: by sight, by sound, by picture, in a sentence, spelled
 * out letter by letter, typed from memory, spoken aloud and finally used in the learner's own sentence.
 */
enum class QType {
    /** See the word, choose its meaning. */
    RECOG,
    /** Hear the word (not shown), choose its meaning. */
    LISTEN_MCQ,
    /** See a picture (emoji), choose the word. For easy, concrete nouns. */
    PICTURE_MCQ,
    /** "Does X mean Y?" Yes or no: a quick check. */
    TRUE_FALSE,
    /** See the meaning, choose the word. */
    PRODUCE_MCQ,
    /** Choose the word that fills the gap in a sentence. */
    CLOZE_MCQ,
    /** Build the word from letter tiles. */
    SPELL_TILES,
    /** Type the word, with some of its letters shown (b _ r r _ w). */
    GAPS_TYPE,
    /** Type the word that fills the gap. */
    CLOZE_TYPE,
    /** Type the word from its meaning. */
    DEF_TYPE,
    /** Hear the word, type it. */
    LISTEN_TYPE,
    /** See the meaning, say the word out loud (speech recognition). */
    SPEAK,
    /** Write your own sentence with the word. */
    USE_IT,
}

class WordProgress(val isNew: Boolean) {
    var need = if (isNew) 2 else 1
    var corrects = 0
    var errors = 0
    var hard = false
    var first = true
}

data class GradeOutcome(val graduated: Boolean, val grew: Boolean)
data class Summary(
    val learned: List<String>, val reviewed: List<String>, val grown: List<String>, val accuracy: Int, val streak: Int,
    val missed: List<String> = emptyList(), val newBest: Boolean = false,
)

/**
 * One practice session. Pure Kotlin so it can be unit tested with a fixed clock and random seed.
 * Reviews come first in random order; each new word is introduced, quizzed ~3 cards later (2 with no reviews), and must be
 * answered correctly twice before it is scheduled. Missed words come back until answered correctly.
 */
class SessionEngine(
    private val state: LearnerState,
    private val clock: () -> Long,
    private val rnd: Random,
    private val canListen: () -> Boolean,
    private val canSpeak: () -> Boolean = { false },
) {
    /** The previous question's type, so two questions in a row are different kinds when there is a choice. */
    private var lastType: QType? = null
    val queue = mutableListOf<Item>()
    var current: Item? = null; private set
    var total = 0; private set
    var answered = 0; private set
    var correct = 0; private set
    val learned = mutableListOf<String>()
    val reviewed = linkedSetOf<String>()
    val grown = mutableListOf<String>()
    val progress = mutableMapOf<String, WordProgress>()

    val language: Language? get() = state.language

    /**
     * Builds the queue. With [only], it is a focused review of those learned words (tricky words, a filter on
     * My words), whether or not they are due, with no new words. With [group], it is practice for one topic of the
     * learner's level: that topic's due words and up to [TOPIC_NEW] new ones; once it has neither, a run through
     * the topic's learned words.
     */
    fun start(extraNew: Int = 0, maxReviews: Int = 40, only: List<String>? = null, group: String? = null): Boolean {
        val now = clock()
        state.rollDay(Days.key(now))
        val inGroup = { w: String -> WordBank[w].group == group && WordBank[w].level == state.activeLevel }
        val reviews = only?.filter { it in state.cards && WordBank.has(it) }?.distinct()?.take(maxReviews)
            ?: group?.let { g ->
                val due = state.dueWords(now).filter(inGroup)
                if (due.isNotEmpty() || state.nextNew(1, g).isNotEmpty()) due.take(maxReviews)
                else state.learnedInLevel().filter(inGroup).shuffled(rnd).take(TOPIC_REVIEW)
            }
            ?: state.dueWords(now).take(maxReviews)
        val room = max(0, state.newPerDay - state.newDone)
        val news = when {
            only != null -> emptyList()
            group != null -> state.nextNew(TOPIC_NEW, group)
            else -> state.nextNew(room + extraNew)
        }
        val q = reviews.shuffled(rnd).map { Item(it, Kind.REV) }.toMutableList()
        news.forEachIndexed { i, w ->
            val at = min(q.size, ((i + 1) * (reviews.size.toDouble() / (news.size + 1))).roundToInt() + i)
            q.add(at, Item(w, Kind.INTRO))
        }
        // A session of only new words (a learner's first) asks its first question on the third card, not the fourth:
        // learners who meet three introductions in a row before anything to answer often leave.
        val gap = if (reviews.isEmpty()) 2 else 3
        val placed = mutableSetOf<String>()
        var i = 0
        while (i < q.size) {
            val it = q[i]
            if (it.kind == Kind.INTRO && placed.add(it.word)) q.add(min(i + gap, q.size), Item(it.word, Kind.NEW))
            i++
        }
        // A quiz straight after its own introduction tests nothing: move the intro one step earlier.
        for (j in 2 until q.size) {
            if (q[j].kind == Kind.NEW && q[j - 1].kind == Kind.INTRO && q[j - 1].word == q[j].word && q[j - 2].word != q[j].word) {
                val intro = q.removeAt(j - 1); q.add(j - 2, intro)
            }
        }
        news.forEach { progress[it] = WordProgress(true) }
        reviews.forEach { progress[it] = WordProgress(false) }
        total = q.size + news.size // second quiz for each new word is added later
        queue.clear(); queue.addAll(q)
        if (queue.isEmpty()) return false
        advance()
        return true
    }

    fun advance(): Item? {
        current = if (queue.isEmpty()) null else queue.removeAt(0)
        return current
    }

    /** 0..1 share of the session done. */
    fun fraction(): Float = if (total == 0) 0f else ((total - queue.size - 1).toFloat() / total).coerceIn(0f, 1f)

    private fun insertLater(item: Item, pos: Int) { queue.add(min(pos, queue.size), item) }

    fun pickType(w: String): QType = choices(w).let { all ->
        val varied = all.filter { it != lastType }.ifEmpty { all }
        varied.random(rnd).also { lastType = it }
    }

    /**
     * The kinds of question that suit word [w] right now. A new word is first recognised, then recalled with
     * support; a word gets typed, heard and spoken as it gets stronger. Easy levels lean on pictures, sound and
     * letter tiles; harder levels on sentences and writing.
     */
    fun choices(w: String): List<QType> {
        val p = progress.getValue(w)
        val c = state.cards[w]
        val word = WordBank[w]
        val easy = word.level <= 2
        val listen = canListen()
        val tiles = word.word.length in 3..9 && word.level <= 3
        val picture = easy && word.pos == "noun"
        fun MutableList<QType>.addIf(ok: Boolean, t: QType) { if (ok) add(t) }
        if (p.isNew) {
            if (p.corrects == 0) return listOf(QType.RECOG)
            return mutableListOf(QType.PRODUCE_MCQ, QType.CLOZE_MCQ).apply { addIf(tiles, QType.SPELL_TILES); addIf(picture, QType.PICTURE_MCQ) }
        }
        if (p.errors > 0 || c == null) return listOf(QType.CLOZE_MCQ)
        return when {
            c.s < 1 -> mutableListOf(QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.TRUE_FALSE).apply {
                addIf(listen, QType.LISTEN_MCQ); addIf(tiles, QType.SPELL_TILES); addIf(picture, QType.PICTURE_MCQ)
            }
            c.s < 4 -> mutableListOf(QType.CLOZE_TYPE, QType.GAPS_TYPE).apply {
                addIf(tiles && easy, QType.SPELL_TILES); addIf(listen && easy, QType.LISTEN_MCQ)
            }
            c.s < 12 -> mutableListOf(QType.DEF_TYPE, QType.CLOZE_TYPE).apply {
                addIf(listen, QType.LISTEN_TYPE); addIf(canSpeak(), QType.SPEAK); addIf(easy, QType.GAPS_TYPE)
            }
            !easy && rnd.nextDouble() < 0.25 -> listOf(QType.USE_IT)
            else -> mutableListOf(QType.DEF_TYPE).apply { addIf(listen, QType.LISTEN_TYPE); addIf(canSpeak(), QType.SPEAK); addIf(!easy, QType.CLOZE_TYPE) }
        }
    }

    /** For a yes/no question: the meaning to show, the word's own half the time, else a wrong option's. */
    fun trueFalseShown(w: String): Word = if (rnd.nextBoolean()) WordBank[w] else distractors(w, 1).firstOrNull() ?: WordBank[w]

    /** Letters to build [form] from: its own letters, shuffled, plus [decoys] extra letters. */
    fun tiles(form: String, decoys: Int = 0): List<Char> {
        val letters = form.lowercase().toMutableList()
        val extra = ('a'..'z').filter { it !in letters }.shuffled(rnd).take(decoys)
        var out = (letters + extra).shuffled(rnd)
        // Never hand over the word already spelled out.
        var tries = 0
        while (out.take(letters.size).joinToString("") == form.lowercase() && letters.toSet().size > 1 && tries++ < 10) out = out.shuffled(rnd)
        return out
    }

    /** "b _ r r _ w": the first letter and about half of the rest shown, never the whole word. */
    fun gapsPattern(form: String): String {
        val n = form.length
        val hide = (1 until n).shuffled(rnd).take(maxOf(1, (n - 1 + 1) / 2)).toSet()
        return form.mapIndexed { i, ch -> if (i in hide) '_' else ch }.joinToString(" ")
    }

    /** Picks an example; for multiple-choice gaps prefer one where the word is in its base form. */
    fun exampleFor(w: String, type: QType): Example {
        val word = WordBank[w]
        val exs = word.examples.map(Example::parse)
        if (type == QType.CLOZE_MCQ) exs.firstOrNull { it.form.equals(w, ignoreCase = true) }?.let { return it }
        return exs.random(rnd)
    }

    /** Three wrong options: same part of speech, nearby level, and a different meaning in the learner's language. */
    fun distractors(w: String, n: Int = 3): List<Word> = distractorsFor(w, state.language, rnd, n)

    fun options(w: String): List<Word> = (distractors(w) + WordBank[w]).shuffled(rnd)

    /** Options for a picture question: no two may share an emoji, or the picture can't tell them apart. */
    fun pictureOptions(w: String): List<Word> {
        val me = WordBank[w]
        val out = mutableListOf(me)
        for (x in distractors(w, 12)) if (out.size < 4 && out.none { it.emoji == x.emoji }) out += x
        return out.shuffled(rnd)
    }

    fun grade(w: String, g: Int): GradeOutcome {
        val p = progress.getValue(w)
        val now = clock()
        answered++
        if (g > Grade.AGAIN) correct++
        state.reviewsToday++
        state.recordAnswer(Days.key(now))
        var graduated = false; var grew = false
        if (p.isNew) {
            if (g == Grade.AGAIN) {
                p.errors++; total++
                insertLater(Item(w, Kind.NEW), 2)
            } else {
                p.corrects++
                if (g == Grade.HARD) p.hard = true
                if (p.corrects >= p.need) {
                    state.cards[w] = Scheduler.graduate(p.errors, p.hard, now)
                    learned += w; state.newDone++; graduated = true
                } else insertLater(Item(w, Kind.NEW), 4 + rnd.nextInt(3))
            }
        } else {
            val c = state.cards.getValue(w)
            if (p.first) {
                val before = Scheduler.stage(c)
                val next = Scheduler.review(c, g, now, rnd.nextDouble())
                state.cards[w] = next
                p.first = false; reviewed += w
                if (Scheduler.stage(next) > before) { grown += w; grew = true }
            }
            if (g == Grade.AGAIN) {
                p.errors++; total++
                insertLater(Item(w, Kind.REV), 3)
            }
        }
        return GradeOutcome(graduated, grew)
    }

    /** "I already know this": a correct typed answer skips the lessons for the word. */
    fun knowIt(w: String, wasCorrect: Boolean) {
        if (!wasCorrect) return
        state.cards[w] = Scheduler.known(5.0, clock(), rnd.nextDouble())
        progress[w]?.need = 0
        queue.removeAll { it.word == w }
        state.newDone++
    }

    fun finish(): Summary {
        val now = clock()
        val bestBefore = state.bestStreak
        state.recordPractice(Days.key(now), Days.key(now - DAY_MS))
        val acc = if (answered == 0) 0 else (correct * 100.0 / answered).roundToInt()
        val missed = progress.filter { it.value.errors > 0 }.keys.toList()
        return Summary(learned.toList(), reviewed.toList(), grown.toList(), acc, state.streak, missed, state.streak > bestBefore && state.streak >= 3)
    }
}

/**
 * The level test, adaptive: it starts at level [start] (Basic), and each right answer moves the next word up a level,
 * each miss (or "I don't know") moves it down one. It stops as soon as the level is clear:
 *  - two right at a level and two missed at the level above: the learner is placed at that level above, where their new words are;
 *  - two missed at the lowest level: the lowest level;
 *  - two right at the top level: the top level.
 * A learner who answers consistently is done in 3 to 6 words. Mixed answers stop at [maxQuestions], placed from the last
 * few answers (a right answer at level L counts as L + 1, a miss as L).
 */
class Placement(pool: Map<Int, List<Word>>, rnd: Random, val maxQuestions: Int = 10, start: Int = 2) {
    /** Each level's words, easiest (shortest) first; a word is never asked twice. */
    private val byLevel: Map<Int, ArrayDeque<Word>> = pool.filterValues { it.isNotEmpty() }.entries.sortedBy { it.key }
        .associate { (lv, ws) -> lv to ArrayDeque(ws.shuffled(rnd).sortedBy { it.word.length }) }
    val levels: List<Int> = byLevel.keys.toList()
    /** The level of the word being asked now. */
    var level: Int = levels.minByOrNull { kotlin.math.abs(it - start) } ?: 1; private set
    var asked = 0; private set
    val right = linkedSetOf<String>()
    /** Right answers and words asked per level, for the result screen. */
    val score = linkedMapOf<Int, Pair<Int, Int>>()
    private val missed = mutableMapOf<Int, Int>()
    /** What each answer says about the learner's level, in order (see the class note). */
    private val estimates = mutableListOf<Int>()
    /** The level the learner is placed at, once the test is over. */
    var result: Int? = if (levels.isEmpty()) 1 else null; private set

    val current: Word? get() = if (result != null) null else byLevel[level]?.firstOrNull()
    val done: Boolean get() = result != null
    /** Progress for the bar: the share of the most questions the test can take. */
    val fraction: Float get() = if (done) 1f else (asked.toFloat() / maxQuestions).coerceIn(0f, 1f)

    private fun rightAt(lv: Int) = score[lv]?.first ?: 0
    private fun missedAt(lv: Int) = missed[lv] ?: 0
    private fun clamp(lv: Int) = lv.coerceIn(levels.first(), levels.last())

    fun answer(chosen: String?) {
        val w = current ?: return
        byLevel.getValue(level).removeFirst()
        val ok = chosen == w.word
        asked++
        val (r, n) = score[level] ?: (0 to 0)
        score[level] = (if (ok) r + 1 else r) to n + 1
        if (ok) right += w.word else missed[level] = missedAt(level) + 1
        estimates += clamp(if (ok) level + 1 else level)
        result = clearLevel() ?: if (asked >= maxQuestions) estimates.takeLast(4).average().roundToInt().let(::clamp) else null
        if (result == null) next(if (ok) 1 else -1)
    }

    /** The level, once the answers so far settle it; null while it's still open. */
    private fun clearLevel(): Int? {
        val low = levels.first(); val top = levels.last()
        if (missedAt(low) >= 2) return low
        if (rightAt(top) >= 2) return top
        return levels.zipWithNext().firstOrNull { (a, b) -> rightAt(a) >= 2 && missedAt(b) >= 2 }?.second
    }

    /** Moves one level up or down for the next word, staying in range and skipping a level whose words have run out. */
    private fun next(step: Int) {
        val want = clamp(level + step)
        level = levels.filter { byLevel.getValue(it).isNotEmpty() }.minByOrNull { kotlin.math.abs(it - want) * 2 + (if (it > want) 1 else 0) }
            ?: run { result = estimates.takeLast(4).average().roundToInt().let(::clamp); level }
    }

    /** Marks the words the learner knew as known (checked again in about a week) and sets their level. */
    fun apply(state: LearnerState, now: Long, rnd: Random): Int {
        val lv = result ?: level
        right.forEach { if (it !in state.cards && WordBank.has(it)) state.cards[it] = Scheduler.known(6.0, now, rnd.nextDouble()) }
        state.level = lv
        state.placed = true
        return lv
    }
}

/** [n] wrong options for [w]: same part of speech and level if there are enough, each with its own meaning in [lang]. */
fun distractorsFor(w: String, lang: Language?, rnd: Random, n: Int = 3): List<Word> {
    val me = WordBank[w]
    val myMeaning = me.meaningIn(lang)
    fun ok(x: Word) = x.word != w && x.meaningIn(lang) != myMeaning
    // Same part of speech and level, so the right answer doesn't stand out; widen only if that's too few.
    var pool = WordBank.all.filter { ok(it) && it.pos == me.pos && it.level == me.level }
    if (pool.size < n + 2) pool = WordBank.all.filter { ok(it) && it.pos == me.pos && abs(it.level - me.level) <= 1 }
    if (pool.size < n) pool = WordBank.all.filter { ok(it) }
    val out = mutableListOf<Word>()
    for (x in pool.shuffled(rnd)) {
        if (out.none { it.meaningIn(lang) == x.meaningIn(lang) }) out += x
        if (out.size == n) break
    }
    return out
}
