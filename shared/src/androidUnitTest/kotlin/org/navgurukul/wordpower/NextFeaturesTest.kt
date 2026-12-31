package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*
import kotlin.random.Random

/** Saved words, the speed round and the home-screen widget's words. */
class NextFeaturesTest {
    init { TestContent.load() }
    private val now = 1_800_000_000_000L
    private fun learner(words: Int, lang: Language? = Language.HINDI) = LearnerState().apply {
        language = lang; level = 2; placed = true
        WordBank.inLevel(2).take(words).forEach { cards[it.word] = Scheduler.graduate(0, false, now) }
    }

    // ---------- saved words ----------

    @Test fun savedWordsAndBestScoreSurviveSaving() {
        val st = learner(3)
        val other = WordBank.inLevel(4).first().word // another level, not learned
        st.saved += WordBank.inLevel(2).first().word; st.saved += other
        st.speedBest = 17
        val back = Codec.decode(Codec.encode(st))
        assertEquals(st.saved.toList(), back.saved.toList())
        assertEquals(17, back.speedBest)
    }

    @Test fun startOverClearsSavedWordsAndBestScore() {
        val st = learner(3); st.saved += "x"; st.speedBest = 9
        st.reset()
        assertTrue(st.saved.isEmpty()); assertEquals(0, st.speedBest)
    }

    @Test fun olderSaveFilesLoadWithNothingSaved() {
        val st = Codec.decode("v1\nlvl=2\nplaced=1\n")
        assertTrue(st.saved.isEmpty()); assertEquals(0, st.speedBest)
    }

    // ---------- speed round ----------

    @Test fun speedRoundNeedsEightLearnedWords() {
        assertFalse(SpeedRound.canPlay(learner(SpeedRound.MIN_WORDS - 1)))
        assertTrue(SpeedRound.canPlay(learner(SpeedRound.MIN_WORDS)))
    }

    @Test fun speedRoundAsksOnlyLearnedWordsWithFourDifferentMeanings() {
        val st = learner(10)
        val r = SpeedRound(SpeedRound.pool(st), st.language, Random(3), now)
        repeat(40) {
            assertTrue(r.current in st.cards)
            assertEquals(4, r.options.size)
            assertTrue(r.options.any { it.word == r.current })
            assertEquals(4, r.options.map { it.meaningIn(st.language) }.distinct().size)
            r.answer(r.current, now + 1000); r.next()
        }
    }

    @Test fun speedRoundScoresRightAnswersAndRemembersMisses() {
        val st = learner(10)
        val r = SpeedRound(SpeedRound.pool(st), st.language, Random(5), now)
        assertEquals(true, r.answer(r.current, now + 100)); r.next()
        val missedWord = r.current
        val wrong = r.options.first { it.word != r.current }.word
        assertEquals(false, r.answer(wrong, now + 200))
        assertNull("a question is answered once", r.answer(r.current, now + 300))
        r.next()
        assertEquals(1, r.score); assertEquals(2, r.answered)
        assertEquals(listOf(missedWord), r.missed.toList())
    }

    @Test fun speedRoundStopsTakingAnswersWhenTimeIsUp() {
        val st = learner(10)
        val r = SpeedRound(SpeedRound.pool(st), st.language, Random(1), now)
        assertEquals(60_000L, r.msLeft(now))
        assertFalse(r.isOver(now + 59_999))
        assertTrue(r.isOver(now + 60_000))
        assertNull(r.answer(r.current, now + 60_000))
        assertEquals(0, r.answered)
    }

    @Test fun speedRoundNeverAsksTheSameWordTwiceInARow() {
        val st = learner(8)
        val r = SpeedRound(SpeedRound.pool(st), st.language, Random(9), now)
        var last = r.current
        repeat(100) { r.next(); assertNotEquals(last, r.current); last = r.current }
    }

    @Test fun speedRoundDoesNotChangeReviews() {
        val st = learner(10)
        val before = st.cards.toMap()
        val r = SpeedRound(SpeedRound.pool(st), st.language, Random(2), now)
        repeat(20) { r.answer(r.options.first().word, now + 10); r.next() }
        assertEquals(before, st.cards.toMap())
    }

    // ---------- widget ----------

    @Test fun widgetGetsAWeekOfWordsMatchingTheWordOfTheDay() {
        val st = learner(10)
        val days = WidgetDays.build(st, now)
        assertEquals(WidgetDays.DAYS, days.size)
        days.forEach { d ->
            assertEquals(st.wordOfTheDay(d.day), d.word)
            assertEquals(WordBank[d.word].meaningIn(Language.HINDI), d.meaning)
            assertFalse(d.example.contains("{"))
        }
        assertEquals(Days.key(now), days.first().day)
    }

    @Test fun widgetTextRoundTripsAndPicksToday() {
        val days = listOf(
            WidgetDay("2026-12-11", "brave", "adjective", "bold\twith a tab", "She was brave."),
            WidgetDay("2026-12-12", "calm", "adjective", "quiet", "Stay calm."),
        )
        val back = WidgetDays.decode(WidgetDays.encode(days))
        assertEquals(2, back.size)
        assertEquals("bold with a tab", back[0].meaning)
        assertEquals("calm", WidgetDays.pick(back, "2026-12-12")?.word)
        assertEquals("calm", WidgetDays.pick(back, "2026-12-30")?.word) // ran out: keep the last
        assertEquals("brave", WidgetDays.pick(back, "2026-12-01")?.word) // clock behind: the first
        assertNull(WidgetDays.pick(WidgetDays.decode(""), "2026-12-11"))
    }
}
