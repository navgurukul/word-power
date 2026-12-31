package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.domain.*

class SchedulerTest {
    private val t0 = 1_800_000_000_000L
    private fun card(s: Double, d: Double = 5.0, lastDaysAgo: Double = s) =
        Card(s, d, t0, 1, 0, t0 - (lastDaysAgo * DAY_MS).toLong())

    @Test fun forgettingShrinksStabilityAndCountsALapse() {
        val c = Scheduler.review(card(10.0), Grade.AGAIN, t0, 0.5)
        assertEquals(3.0, c.s, 1e-9)
        assertEquals(6.0, c.d, 1e-9)
        assertEquals(1, c.lapses)
        assertTrue(c.due > t0)
    }

    @Test fun stabilityNeverDropsBelowAFloor() {
        assertEquals(0.2, Scheduler.review(card(0.3), Grade.AGAIN, t0, 0.5).s, 1e-9)
    }

    @Test fun betterGradesGrowStabilityMore() {
        val hard = Scheduler.review(card(4.0), Grade.HARD, t0, 0.5).s
        val good = Scheduler.review(card(4.0), Grade.GOOD, t0, 0.5).s
        val easy = Scheduler.review(card(4.0), Grade.EASY, t0, 0.5).s
        assertTrue("$hard < $good < $easy", hard < good && good < easy)
        assertTrue(hard > 4.0)
    }

    @Test fun reviewingEarlyGrowsLessThanReviewingOnTime() {
        val early = Scheduler.review(card(10.0, lastDaysAgo = 1.0), Grade.GOOD, t0, 0.5).s
        val onTime = Scheduler.review(card(10.0, lastDaysAgo = 10.0), Grade.GOOD, t0, 0.5).s
        assertTrue("$early < $onTime", early < onTime)
    }

    @Test fun harderWordsGrowSlower() {
        val easyWord = Scheduler.review(card(5.0, d = 2.0), Grade.GOOD, t0, 0.5).s
        val hardWord = Scheduler.review(card(5.0, d = 9.0), Grade.GOOD, t0, 0.5).s
        assertTrue(easyWord > hardWord)
    }

    @Test fun difficultyStaysInRange() {
        var c = card(1.0, d = 9.8)
        repeat(5) { c = Scheduler.review(c, Grade.AGAIN, t0, 0.5) }
        assertEquals(10.0, c.d, 1e-9)
        var e = card(1.0, d = 1.2)
        repeat(5) { e = Scheduler.review(e, Grade.EASY, t0, 0.5) }
        assertEquals(1.0, e.d, 1e-9)
    }

    @Test fun dueDateMatchesStabilityWithinJitter() {
        val c = Scheduler.review(card(5.0), Grade.GOOD, t0, 0.0)
        val days = (c.due - t0).toDouble() / DAY_MS
        assertEquals(c.s * 0.95, days, 1e-6)
        val c2 = Scheduler.review(card(5.0), Grade.GOOD, t0, 1.0)
        assertEquals(c2.s * 1.05, (c2.due - t0).toDouble() / DAY_MS, 1e-6)
    }

    @Test fun repeatedGoodReviewsReachMasteryWithinAboutSixReviews() {
        var c = Scheduler.graduate(0, false, t0); var now = t0; var n = 0
        while (c.s < 30 && n < 20) { now = c.due; c = Scheduler.review(c, Grade.GOOD, now, 0.5); n++ }
        assertTrue("took $n reviews", n in 3..7)
    }

    @Test fun graduationReflectsFirstSession() {
        assertEquals(1.2, Scheduler.graduate(0, false, t0).s, 1e-9)
        assertEquals(0.8, Scheduler.graduate(0, true, t0).s, 1e-9)
        assertEquals(0.45, Scheduler.graduate(2, false, t0).s, 1e-9)
        assertTrue(Scheduler.graduate(2, false, t0).d > Scheduler.graduate(0, false, t0).d)
    }

    @Test fun stagesFollowStability() {
        assertEquals(0, Scheduler.stage(null))
        assertEquals(listOf(1, 2, 3, 4, 5), listOf(0.5, 1.0, 4.0, 12.0, 30.0).map { Scheduler.stage(card(it)) })
    }

    @Test fun whenTextReadsNaturally() {
        assertEquals("now", Scheduler.whenText(t0 - 1, t0))
        assertEquals("in under an hour", Scheduler.whenText(t0 + 1_000_000, t0))
        assertEquals("in 5 hours", Scheduler.whenText(t0 + 5 * 3_600_000L, t0))
        assertEquals("in 1 day", Scheduler.whenText(t0 + DAY_MS, t0))
        assertEquals("in 3 days", Scheduler.whenText(t0 + 3 * DAY_MS, t0))
    }
}

class AnswersTest {
    @Test fun normalisesCaseSpacesAndPunctuation() {
        assertEquals("borrow", Answers.norm("  Borrow! "))
        assertEquals("don't go", Answers.norm("Don't   go."))
    }

    @Test fun levenshteinBasics() {
        assertEquals(0, Answers.levenshtein("abc", "abc"))
        assertEquals(1, Answers.levenshtein("recieve", "receive".replace("ei", "eie")).coerceAtLeast(1))
        assertEquals(1, Answers.levenshtein("borow", "borrow"))
        assertEquals(3, Answers.levenshtein("", "abc"))
    }

    private fun typed(input: String, target: String = "borrowed", base: String = "borrow", hint: Boolean = false, secs: Double = 10.0, cloze: Boolean = true, alts: List<String> = emptyList()) =
        Answers.checkTyped(input, target, base, alts, hint, secs, cloze)

    @Test fun exactAnswerIsGood() = assertEquals(TypedResult(Grade.GOOD), typed("borrowed"))
    @Test fun exactAnswerIgnoresCase() = assertEquals(Grade.GOOD, typed("BORROWED ").grade)
    @Test fun hintMakesItHard() = assertEquals(Grade.HARD, typed("borrowed", hint = true).grade)
    @Test fun fastTypedRecallIsEasy() = assertEquals(Grade.EASY, typed("borrow", target = "borrow", cloze = false, secs = 3.0).grade)
    @Test fun fastClozeIsOnlyGood() = assertEquals(Grade.GOOD, typed("borrowed", secs = 2.0).grade)
    @Test fun baseFormInGapIsWrongForm() = assertEquals(TypedResult(Grade.HARD, Note.WRONG_FORM), typed("borrow"))
    @Test fun oneLetterTypoIsHard() = assertEquals(TypedResult(Grade.HARD, Note.TYPO), typed("borowed"))
    @Test fun shortWordsGetNoTypoMercy() = assertEquals(Grade.AGAIN, typed("lnd", target = "lend", base = "lend").grade)
    @Test fun wrongWordIsAgain() = assertEquals(Grade.AGAIN, typed("lend").grade)
    @Test fun blankIsAgain() = assertEquals(Grade.AGAIN, typed("   ").grade)
    @Test fun americanSpellingAccepted() =
        assertEquals(Grade.GOOD, typed("neighbor", target = "neighbour", base = "neighbour", alts = listOf("neighbor"), cloze = false).grade)

    @Test fun sentenceMustContainWord() {
        assertEquals(SentenceResult.MISSING_WORD, Answers.checkSentence("I like my friends a lot", "borrow", listOf("borrowed")))
        assertEquals(SentenceResult.TOO_SHORT, Answers.checkSentence("I borrow", "borrow", emptyList()))
        assertEquals(SentenceResult.OK, Answers.checkSentence("I often borrow books from the library", "borrow", emptyList()))
        assertEquals(SentenceResult.OK, Answers.checkSentence("Yesterday I borrowed my sister's bike", "borrow", listOf("borrowed")))
        assertEquals(SentenceResult.OK, Answers.checkSentence("She is preparing for her exams now", "prepare", listOf("preparing")))
        assertEquals(SentenceResult.OK, Answers.checkSentence("My uncle lent me his scooter today", "lend", listOf("lent")))
    }
}
