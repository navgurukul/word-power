package org.navgurukul.wordpower.domain

/**
 * How a word splits into syllables, for "Sound it out" on a word's card: "banana" -> ba · na · na.
 *
 * The splits are dictionary syllables from the Moby Hyphenator II list (see tools/build_syllables.py), never worked
 * out on the phone. A word with one syllable, or one the list doesn't have, has no split, and the card shows none.
 */
object Syllables {
    private val table: Map<String, String> by lazy {
        SYLLABLE_DATA.split(';').mapNotNull { row ->
            val i = row.indexOf('=')
            if (i <= 0) null else row.substring(0, i).lowercase() to row.substring(i + 1)
        }.toMap()
    }

    /** The syllables of [word], in its own spelling and case, or null when there is no split to show. */
    fun of(word: String): List<String>? {
        val split = table[word.lowercase()] ?: return null
        val lengths = split.split('-').map { it.length }
        if (lengths.size < 2 || lengths.sum() != word.length) return null
        var at = 0
        return lengths.map { n -> word.substring(at, at + n).also { at += n } }
    }

    /** How many words have a split, for tests. */
    internal val size: Int get() = table.size
}
