package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import kotlin.random.Random

/**
 * Speed round: as many meanings as the learner can match in [seconds], from the words they have learned (any level).
 * One point per right answer. It does not change when words come back for review.
 */
class SpeedRound(
    pool: List<String>,
    private val lang: Language?,
    private val rnd: Random,
    val startedAt: Long,
    val seconds: Int = SECONDS,
) {
    private val words = pool.filter(WordBank::has).distinct()
    private val queue = ArrayDeque<String>()

    var current: String = ""; private set
    var options: List<Word> = emptyList(); private set
    /** The learner's pick for [current], once answered; null while the question is open. */
    var chosen: String? = null; private set
    var score = 0; private set
    var answered = 0; private set
    /** Words missed in this round, each once, in the order missed. */
    val missed = linkedSetOf<String>()

    init {
        require(words.size >= MIN_WORDS) { "A speed round needs $MIN_WORDS words" }
        next()
    }

    fun msLeft(now: Long): Long = (startedAt + seconds * 1000L - now).coerceAtLeast(0)
    fun isOver(now: Long): Boolean = msLeft(now) == 0L

    /** Records the answer to the open question. Returns whether it was right, or null if it is closed or time is up. */
    fun answer(word: String, now: Long): Boolean? {
        if (chosen != null || isOver(now)) return null
        chosen = word
        answered++
        val right = word == current
        if (right) score++ else missed += current
        return right
    }

    /** The next word: each learned word once in a shuffled run, then another run, never the same word twice in a row. */
    fun next() {
        if (queue.isEmpty()) queue.addAll(words.shuffled(rnd).let { if (it.first() == current) it.drop(1) + it.first() else it })
        current = queue.removeFirst()
        options = (distractorsFor(current, lang, rnd) + WordBank[current]).shuffled(rnd)
        chosen = null
    }

    companion object {
        const val SECONDS = 60
        const val MIN_WORDS = 8

        /** The learner's own words that the word bank still has. */
        fun pool(st: LearnerState): List<String> = st.cards.keys.filter(WordBank::has)
        fun canPlay(st: LearnerState): Boolean = pool(st).size >= MIN_WORDS
    }
}
