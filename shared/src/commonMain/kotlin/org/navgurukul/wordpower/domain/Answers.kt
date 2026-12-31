package org.navgurukul.wordpower.domain

import kotlin.math.max
import kotlin.math.min

enum class Note { WRONG_FORM, TYPO }
data class TypedResult(val grade: Int, val note: Note? = null)
enum class SentenceResult { OK, MISSING_WORD, TOO_SHORT }

object Answers {
    fun norm(s: String): String =
        s.lowercase().trim().replace(Regex("[^a-z' -]"), "").replace(Regex("\\s+"), " ").trim()

    fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    /**
     * Grades a typed answer.
     * [target] is the exact form expected (e.g. "borrowed"), [base] the dictionary word ("borrow").
     * For a sentence gap ([isCloze]) the base form counts as hard: right word, wrong form.
     */
    fun checkTyped(
        input: String, target: String, base: String, alts: List<String>,
        hintUsed: Boolean, seconds: Double, isCloze: Boolean,
    ): TypedResult {
        val a = norm(input)
        if (a.isEmpty()) return TypedResult(Grade.AGAIN)
        val accept = (listOf(target) + alts).map(::norm)
        val bases = (listOf(base) + alts).map(::norm)
        return when {
            a in accept -> TypedResult(if (hintUsed) Grade.HARD else if (!isCloze && seconds < 6) Grade.EASY else Grade.GOOD)
            isCloze && a in bases -> TypedResult(Grade.HARD, Note.WRONG_FORM)
            accept.any { it.length >= 5 && levenshtein(a, it) == 1 } -> TypedResult(Grade.HARD, Note.TYPO)
            else -> TypedResult(Grade.AGAIN)
        }
    }

    /** The learner's own sentence must contain the word (any form) and have at least 4 words. */
    fun checkSentence(input: String, word: String, forms: List<String>): SentenceResult {
        val n = norm(input)
        val tokens = n.split(" ").filter { it.isNotBlank() }
        val stem = word.replace(Regex("(e|y)$"), "").let { it.take(max(4, word.length - 2)) }
        val has = (listOf(word) + forms).map(::norm).any { f -> tokens.any { it == f } || n.contains(" $f ") } ||
            tokens.any { it.startsWith(stem) }
        return when {
            !has -> SentenceResult.MISSING_WORD
            tokens.size < 4 -> SentenceResult.TOO_SHORT
            else -> SentenceResult.OK
        }
    }

    /**
     * Did the speech recogniser hear the word? [heard] is its list of guesses. A guess counts if any of its words
     * is the word or one of its [forms], or (for longer words) one letter away, since recognisers often slip
     * on Indian accents for reasons that have nothing to do with knowing the word.
     */
    fun checkSpoken(heard: List<String>, word: String, forms: List<String>): Boolean {
        val accept = (listOf(word) + forms).map(::norm).filter { it.isNotBlank() }
        return heard.any { guess ->
            norm(guess).split(" ").any { t -> t in accept || accept.any { it.length >= 5 && levenshtein(t, it) <= 1 } }
        }
    }
}
