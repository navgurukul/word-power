package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.domain.NudgeFacts
import org.navgurukul.wordpower.domain.Nudges

/** The daily reminder messages: enough of them, every one shown before any repeats, placeholders always filled. */
class NudgesTest {
    private val full = NudgeFacts(streak = 6, due = 4, word = "borrow", learned = 40)
    private val newcomer = NudgeFacts(streak = 0, due = 0, word = null, learned = 0)

    @Test fun poolIsBetween100And200Unique() {
        assertTrue(Nudges.pool.size in 100..200)
        assertEquals(Nudges.pool.size, Nudges.pool.map { it.title + "|" + it.body }.toSet().size)
        assertEquals(Nudges.pool.size, Nudges.pool.map { it.title }.toSet().size)
    }

    @Test fun eachRoundShowsEveryMessageOnce() {
        val n = Nudges.pool.size
        var pos = 0
        val seen = (1..n).map { val (m, next) = Nudges.pick(pos, full); pos = next; m.title }
        assertEquals(n, seen.toSet().size)
    }

    @Test fun noRepeatAcrossManyRoundsBackToBack() {
        var pos = 0; var last = ""
        repeat(Nudges.pool.size * 5) {
            val (m, next) = Nudges.pick(pos, full); pos = next
            assertNotEquals(last, m.title); last = m.title
        }
    }

    @Test fun roundsComeInDifferentOrders() {
        assertFalse(Nudges.order(0).contentEquals(Nudges.order(1)))
        assertTrue(Nudges.order(3).contentEquals(Nudges.order(3)))
    }

    @Test fun placeholdersAreAlwaysFilled() {
        for (f in listOf(full, newcomer, NudgeFacts(2, 1, "a", 5))) {
            var pos = 0
            repeat(Nudges.pool.size * 2) {
                val (m, next) = Nudges.pick(pos, f); pos = next
                assertFalse(m.title + m.body, ('{' in m.title + m.body))
            }
        }
    }

    @Test fun newcomersNeverHearAboutStreaksOrDueWords() {
        var pos = 0
        repeat(Nudges.pool.size) {
            val (m, next) = Nudges.pick(pos, newcomer); pos = next
            val t = (m.title + m.body).lowercase()
            assertFalse(t, "day streak" in t || "words ready" in t || "0 words" in t)
        }
    }

    @Test fun oneDueWordIsSingular() {
        var pos = 0
        repeat(Nudges.pool.size) {
            val (m, next) = Nudges.pick(pos, NudgeFacts(0, 1, null, 0)); pos = next
            assertFalse(m.body, "1 words" in m.body)
        }
    }

    @Test fun messagesStayShort() {
        for (m in Nudges.pool) {
            assertTrue(m.title, m.title.length <= 40)
            assertTrue(m.body, m.body.length <= 110)
        }
    }
}
