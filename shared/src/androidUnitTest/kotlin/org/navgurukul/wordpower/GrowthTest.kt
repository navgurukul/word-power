package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*

/** Sharing, badges and the "Rate on Play" card. */
class GrowthTest {
    init { TestContent.load() }
    private fun state() = LearnerState().apply { language = Language.HINDI }

    @Test fun growthCountersRoundTrip() {
        val st = state().apply { sessionsDone = 17; reviewAsks = 1; reviewAskedAt = 15; shares = 4 }
        val back = Codec.decode(Codec.encode(st))
        assertEquals(17, back.sessionsDone); assertEquals(1, back.reviewAsks); assertEquals(15, back.reviewAskedAt); assertEquals(4, back.shares)
    }

    @Test fun oldSavesCountPracticeDaysAsSessions() {
        val st = Codec.decode("v1\nlang=hi\nh=2026-12-01|10\nh=2026-12-02|8\nh=2026-12-03|5")
        assertEquals(3, st.sessionsDone)
    }

    private fun opened(n: Int, s: RateAsk = RateAsk()) = (1..n).fold(s) { a, _ -> a.opened() }

    @Test fun rateCardWaitsForOpensAndPractice() {
        assertFalse(opened(2).didSomething().didSomething().shouldAsk)   // only 2 opens
        assertFalse(opened(5).didSomething().shouldAsk)                  // only 1 practice
        assertTrue(opened(3).didSomething().didSomething().shouldAsk)
    }

    @Test fun rateStopsTheCard() {
        assertFalse(opened(10).didSomething().didSomething().rate().shouldAsk)
    }

    @Test fun notNowWaitsFiveOpensThenStopsAfterTwo() {
        val first = opened(3).didSomething().didSomething().later()
        assertFalse(opened(4, first).shouldAsk)
        val again = opened(5, first)
        assertTrue(again.shouldAsk)
        assertFalse(opened(20, again.later()).shouldAsk)
    }

    @Test fun rateStateRoundTripsAndFollowsTheLearner() {
        val st = state().apply { opens = 9; sessionsDone = 4; rateNotNow = 1; rateNextAt = 8; rated = false }
        val back = Codec.decode(Codec.encode(st))
        assertEquals(RateAsk(9, 4, false, 1, 8), back.rateAsk)
        assertTrue(back.rateAsk.shouldAsk)
        back.rated = true
        assertFalse(Codec.decode(Codec.encode(back)).rateAsk.shouldAsk)
    }

    @Test fun oldSavesCountPlayRatingSheetsAsNotNow() {
        // Saved by 1.2.12 or older, which showed Play's rating sheet: once shown, one "Not now"; twice, never again.
        val once = Codec.decode("v1\nlang=hi\ng=20|1|15|0")
        assertEquals(1, once.rateNotNow)
        val twice = Codec.decode("v1\nlang=hi\ng=50|2|45|0").apply { opens = 30 }
        assertFalse(twice.rateAsk.shouldAsk)
    }

    @Test fun newBadgesAreOnlyTheOnesJustEarned() {
        val st = state()
        val before = Growth.earned(st)
        assertTrue(before.isEmpty())
        st.cards[WordBank.all[0].word] = Card(1.0, 5.0, 0, 1, 0, 0, false)
        val fresh = Growth.newBadges(before, st)
        assertEquals(listOf("First word"), fresh.map { it.title })
        assertTrue(Growth.newBadges(Growth.earned(st), st).isEmpty())
    }

    @Test fun shareTextsEndWithThePlainPlayLink() {
        val m = Milestones.of(state()).first()
        val all = listOf(
            Growth.badge(m, 12), Growth.session(5, 3, 90, 4), Growth.streak(7, 40),
            Growth.word("borrow", "उधार लेना", "Can I borrow your pen?"), Growth.invite(0),
        )
        all.forEach { s ->
            assertTrue(s.text, s.text.endsWith(": https://play.google.com/store/apps/details?id=org.navgurukul.wordpower"))
            assertFalse(s.text, s.text.contains("referrer") || s.text.contains("utm_"))
            assertTrue(s.title.isNotBlank())
        }
        assertEquals("+5 new words today", Growth.session(5, 3, 90, 4).title)
        assertEquals("+1 new word today", Growth.session(1, 0, 100, 0).title)
        assertEquals("4 words practised today", Growth.session(0, 4, 75, 2).title)
        assertFalse(Growth.invite(0).text.contains("0 English words"))
    }

    @Test fun hindiAndHinglishLearnersGetALineInTheirLanguageBeforeTheLink() {
        val s = Growth.streak(7, 40)
        val hi = Growth.forLearner(s, Language.HINDI).text
        assertTrue(hi, hi.endsWith("\n${Growth.HINDI_LINE}: ${Growth.PLAY_LINK}"))
        assertTrue(hi.startsWith("7 days in a row"))
        assertEquals(1, Regex("https://").findAll(hi).count())
        assertTrue(Growth.forLearner(s, Language.HINGLISH).text.contains(Growth.HINGLISH_LINE))
        assertEquals(s, Growth.forLearner(s, Language.ENGLISH))
        assertEquals(s, Growth.forLearner(s, Language.MARATHI))
        assertEquals(s, Growth.forLearner(s, null))
    }
}
