package org.navgurukul.wordpower.domain

import org.navgurukul.wordpower.data.WordBank

/** Badges on the Progress tab. Each is earned once a number reaches its goal. */
data class Milestone(val emoji: String, val title: String, val goal: Int, val value: Int) {
    val earned: Boolean get() = value >= goal
    val fraction: Float get() = (value.toFloat() / goal).coerceIn(0f, 1f)
}

object Milestones {
    fun of(st: LearnerState): List<Milestone> {
        val learned = st.cards.size
        val mastered = st.mastered()
        val best = maxOf(st.bestStreak, st.streak)
        val answers = st.history.values.sum()
        return listOf(
            Milestone("🌱", "First word", 1, learned),
            Milestone("🔥", "3-day streak", 3, best),
            Milestone("📚", "50 words", 50, learned),
            Milestone("⚡", "500 answers", 500, answers),
            Milestone("🗓️", "7-day streak", 7, best),
            Milestone("💯", "100 words", 100, learned),
            Milestone("🏅", "25 mastered", 25, mastered),
            Milestone("🚀", "30-day streak", 30, best),
            Milestone("🧠", "250 words", 250, learned),
            Milestone("👑", "100 mastered", 100, mastered),
            Milestone("🏆", "1000 words", 1000, learned),
        )
    }
}

/**
 * The link that opens Ella straight into a spoken practice of some words (Ella handles
 * `ellatutor://practice/words`). Kept free of Android classes so it can be unit tested.
 */
object EllaLink {
    const val PACKAGE = "org.navgurukul.ellatutor"
    const val EXTRA_WORDS = "org.navgurukul.ella.extra.WORDS"
    const val EXTRA_SOURCE = "org.navgurukul.ella.extra.SOURCE"
    const val SOURCE = "wordpower"
    const val MAX_WORDS = 8
    private val OK = Regex("^[a-z][a-z' -]{0,23}$")

    /** Lower-case, plain words only, no repeats, at most [MAX_WORDS]. */
    fun clean(words: List<String>): List<String> =
        words.map { it.trim().lowercase() }.filter { OK.matches(it) }.distinct().take(MAX_WORDS)

    /** Percent-encodes a cleaned word, as java.net.URLEncoder did: only letters, ' and - and spaces get this far. */
    private fun encode(w: String) = buildString {
        w.forEach { c ->
            when {
                c.isLetterOrDigit() && c.code < 128 || c in ".-*_" -> append(c)
                else -> c.toString().encodeToByteArray().forEach { b -> append('%').append(HEX[(b.toInt() shr 4) and 15]).append(HEX[b.toInt() and 15]) }
            }
        }
    }
    private const val HEX = "0123456789ABCDEF"

    /** Most words Ella asks in one sentence. */
    const val MAX_GROUP = 3
    /** Topics too broad to make a sentence of their words together: each of their words goes alone. */
    val ALONE_TOPICS = setOf("time", "describe", "actions")

    /** Words Ella asks together, under their topic slug (null when the word has none). */
    data class WordGroup(val topic: String?, val words: List<String>)

    /**
     * Puts [words] (already cleaned) that share a topic together, at most [MAX_GROUP] in a group, in the order
     * their first word came. Words in [ALONE_TOPICS] or with no topic go alone. Every word is in exactly one group.
     */
    fun group(words: List<String>, topicOf: (String) -> String?): List<WordGroup> {
        val groups = mutableListOf<MutableList<String>>()
        val topics = mutableListOf<String?>()
        val open = mutableMapOf<String, Int>()
        words.forEach { w ->
            val topic = topicOf(w)?.takeIf { it.isNotBlank() }
            val at = topic?.takeIf { it !in ALONE_TOPICS }?.let { open[it] }?.takeIf { groups[it].size < MAX_GROUP }
            if (at != null) groups[at].add(w) else {
                groups.add(mutableListOf(w)); topics.add(topic)
                if (topic != null && topic !in ALONE_TOPICS) open[topic] = groups.lastIndex
            }
        }
        return groups.indices.map { WordGroup(topics[it], groups[it]) }
    }

    /** A word's topic slug from the words on the phone, or null for a word it doesn't know. */
    fun bankTopic(word: String): String? = if (WordBank.has(word)) WordBank[word].group else null

    /**
     * `g=topic:word,word` once per group (what Ella asks in one sentence), then `w=` for every word, for Ella
     * versions that read only `w`.
     */
    fun uri(words: List<String>, lang: String?, topicOf: (String) -> String? = ::bankTopic): String = buildString {
        append("ellatutor://practice/words?")
        val clean = clean(words)
        group(clean, topicOf).forEach { g ->
            append("g=")
            g.topic?.let { append(it).append(':') }
            append(g.words.joinToString(",") { encode(it) }).append('&')
        }
        clean.forEach { append("w=").append(encode(it)).append('&') }
        append("src=").append(SOURCE)
        if (!lang.isNullOrBlank()) append("&lang=").append(lang)
    }
}
