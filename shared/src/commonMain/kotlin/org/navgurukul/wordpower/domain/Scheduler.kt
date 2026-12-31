package org.navgurukul.wordpower.domain

import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.min

const val DAY_MS = 86_400_000L

/**
 * Memory state of one word.
 * [s] stability in days: roughly how long until recall drops to ~90%.
 * [d] difficulty from 1 (easy) to 10 (hard).
 */
data class Card(
    val s: Double,
    val d: Double,
    val due: Long,
    val reps: Int,
    val lapses: Int,
    val last: Long,
    val known: Boolean = false,
)

/** 1 forgot · 2 hard (hint, typo, wrong form) · 3 good · 4 easy (fast typed recall). */
object Grade { const val AGAIN = 1; const val HARD = 2; const val GOOD = 3; const val EASY = 4 }

object Scheduler {
    private fun clamp(x: Double, lo: Double, hi: Double) = max(lo, min(hi, x))

    /** [jitter] in 0..1 spreads due dates a little so reviews don't bunch up. */
    fun review(c: Card, grade: Int, now: Long, jitter: Double): Card {
        require(grade in 1..4)
        val elapsed = max(0.01, (now - c.last).toDouble() / DAY_MS)
        val s: Double; val d: Double; var lapses = c.lapses
        if (grade == Grade.AGAIN) {
            s = max(0.2, c.s * 0.3)
            d = clamp(c.d + 1.0, 1.0, 10.0)
            lapses++
        } else {
            val base = when (grade) { Grade.HARD -> 1.25; Grade.GOOD -> 2.3; else -> 3.1 }
            val diffAdj = 1 + (6 - c.d) * 0.07
            val timing = clamp(elapsed / c.s, 0.3, 1.6)   // early reviews grow less, late successes more
            val growth = 1 + (base * diffAdj - 1) * timing
            s = max(c.s * growth, c.s + if (grade >= Grade.GOOD) 0.8 else 0.3)
            d = clamp(c.d + (3 - grade) * 0.5, 1.0, 10.0)
        }
        return c.copy(s = s, d = d, lapses = lapses, reps = c.reps + 1, last = now, due = dueAt(now, s, jitter))
    }

    /** A new word that has been answered correctly twice in its first session. */
    fun graduate(errors: Int, hard: Boolean, now: Long): Card {
        val s = if (errors > 0) 0.45 else if (hard) 0.8 else 1.2
        val d = clamp(5 + errors * 1.2 + if (hard) 0.5 else 0.0, 1.0, 10.0)
        return Card(s, d, now + (s * DAY_MS).toLong(), 1, 0, now)
    }

    /** A word the learner proved they already knew. */
    fun known(s: Double, now: Long, jitter: Double): Card =
        Card(s, 3.5, now + (s * DAY_MS * (0.9 + jitter * 0.2)).toLong(), 1, 0, now, known = true)

    private fun dueAt(now: Long, s: Double, jitter: Double) = now + (s * DAY_MS * (0.95 + jitter * 0.1)).toLong()

    /** 0 not started · 1 new · 2 learning · 3 familiar · 4 strong · 5 mastered */
    fun stage(c: Card?): Int = when {
        c == null -> 0
        c.s < 1 -> 1
        c.s < 4 -> 2
        c.s < 12 -> 3
        c.s < 30 -> 4
        else -> 5
    }

    val STAGE_NAMES = listOf("Not started", "New", "Learning", "Familiar", "Strong", "Mastered")
    val STAGE_DESC = listOf(
        "not learned yet", "just learned", "remembered for a day or more",
        "remembered for 4+ days", "remembered for 12+ days", "remembered for a month or more",
    )

    fun whenText(due: Long, now: Long): String {
        val d = due - now
        if (d <= 0) return "now"
        val h = d / 3_600_000.0
        if (h < 1) return "in under an hour"
        if (h < 24) return "in ${h.roundToLong()} hours"
        val days = (d.toDouble() / DAY_MS).roundToLong()
        return "in $days " + if (days == 1L) "day" else "days"
    }
}
