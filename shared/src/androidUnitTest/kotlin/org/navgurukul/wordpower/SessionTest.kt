package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*
import kotlin.random.Random

class SessionTest {
    init { TestContent.load() }
    private var now = 1_800_000_000_000L
    private fun state(lang: Language? = Language.HINDI) = LearnerState().apply { language = lang }
    private fun engine(st: LearnerState, seed: Int = 1, listen: Boolean = true) = SessionEngine(st, { now }, Random(seed), { listen })

    /** Plays a whole session; [correct] decides each answer. Returns how many questions were asked. */
    private fun play(e: SessionEngine, correct: (Item, Int) -> Boolean = { _, _ -> true }): Int {
        var asked = 0
        while (e.current != null && asked < 500) {
            val it = e.current!!
            if (it.kind != Kind.INTRO) { e.pickType(it.word); e.grade(it.word, if (correct(it, asked)) Grade.GOOD else Grade.AGAIN); asked++ }
            e.advance()
        }
        assertTrue("session never ended", asked < 500)
        return asked
    }

    @Test fun firstSessionTeachesNewPerDayWords() {
        val st = state(); st.newPerDay = 7
        val e = engine(st)
        assertTrue(e.start())
        assertEquals(7, e.queue.count { it.kind == Kind.INTRO } + if (e.current!!.kind == Kind.INTRO) 1 else 0)
        val asked = play(e)
        assertEquals(14, asked) // two correct answers per new word
        assertEquals(7, st.cards.size)
        assertEquals(7, st.newDone)
        assertEquals(7, e.learned.size)
        assertEquals(100, e.finish().accuracy)
    }

    /** Home counts the new words before any practice of the day has started, so yesterday's count must not hold them back. */
    @Test fun aNewDayBringsNewWordsBeforePracticeStarts() {
        val st = state(); st.newPerDay = 7
        val e = engine(st); e.start(); play(e)
        assertEquals(0, st.newLeftToday(Days.key(now)))
        now += DAY_MS
        assertTrue("nothing is due yet, so new words are all there is", st.dueWords(now - DAY_MS / 2).isEmpty())
        assertEquals(7, st.newLeftToday(Days.key(now)))
        // The same after the app is closed and opened again, and once practice starts.
        assertEquals(7, Codec.decode(Codec.encode(st)).newLeftToday(Days.key(now)))
        assertTrue(engine(st).start())
        assertEquals(7, st.newLeftToday(Days.key(now)))
    }

    @Test fun introAlwaysComesBeforeItsQuiz() {
        val st = state(); val e = engine(st); e.start()
        val seen = mutableSetOf<String>()
        while (e.current != null) {
            val it = e.current!!
            if (it.kind == Kind.INTRO) seen += it.word else {
                assertTrue("${it.word} quizzed before intro", it.word in seen)
                e.grade(it.word, Grade.GOOD)
            }
            e.advance()
        }
    }

    @Test fun quizIsNotRightAfterIntro() {
        for (n in listOf(2, 3, 5, 7, 10)) for (reviews in listOf(0, 1, 4)) {
            val st = state(); st.newPerDay = n
            WordBank.all.takeLast(reviews).forEach { st.cards[it.word] = Card(3.0, 5.0, now - 1, 2, 0, now - 3 * DAY_MS) }
            val e = engine(st, seed = n * 10 + reviews); e.start()
            val order = mutableListOf(e.current!!); order += e.queue
            order.forEachIndexed { i, it ->
                if (it.kind == Kind.INTRO && i + 1 < order.size)
                    assertFalse("n=$n reviews=$reviews: ${it.word} quizzed right after intro: $order", order[i + 1].word == it.word)
            }
        }
    }

    @Test fun aSessionOfOnlyNewWordsAsksItsFirstQuestionOnTheThirdCard() {
        for (n in listOf(2, 3, 5, 10)) {
            val st = state(); st.newPerDay = n
            val e = engine(st, seed = n); e.start()
            val order = mutableListOf(e.current!!); order += e.queue
            assertEquals("n=$n: $order", 2, order.indexOfFirst { it.kind != Kind.INTRO })
        }
        // With reviews due, reviews still come first and a new word's quiz stays ~3 cards after its intro.
        val st = state(); st.newPerDay = 3
        WordBank.all.takeLast(4).forEach { st.cards[it.word] = Card(3.0, 5.0, now - 1, 2, 0, now - 3 * DAY_MS) }
        val e = engine(st, seed = 7); e.start()
        assertEquals(Kind.REV, e.current!!.kind)
    }

    @Test fun firstQuestionForANewWordIsRecognition() {
        val st = state(); val e = engine(st); e.start()
        while (e.current!!.kind == Kind.INTRO) e.advance()
        assertEquals(QType.RECOG, e.pickType(e.current!!.word))
    }

    @Test fun missedNewWordComesBackUntilRight() {
        val st = state(); st.newPerDay = 1
        val e = engine(st); e.start()
        var misses = 0
        val asked = play(e) { _, i -> if (i < 2) { misses++; false } else true }
        assertEquals(2, misses)
        assertEquals(4, asked)
        val c = st.cards.values.single()
        assertEquals(0.45, c.s, 1e-9) // errors in the first session → shorter first gap
    }

    @Test fun reviewsComeFirstWhenDue() {
        val st = state(); st.newPerDay = 0
        WordBank.all.take(5).forEach { st.cards[it.word] = Card(3.0, 5.0, now - 1000, 2, 0, now - 3 * DAY_MS) }
        WordBank.all.drop(5).take(5).forEach { st.cards[it.word] = Card(3.0, 5.0, now + DAY_MS, 2, 0, now) }
        val e = engine(st); e.start()
        assertEquals(5, play(e))
        assertEquals(5, e.reviewed.size)
        WordBank.all.take(5).forEach { assertTrue(st.cards[it.word]!!.due > now) }
    }

    @Test fun missedReviewIsGradedOnceButRetriedInSession() {
        val st = state(); st.newPerDay = 0
        val w = WordBank.all.first().word
        st.cards[w] = Card(10.0, 5.0, now - 1, 3, 0, now - 10 * DAY_MS)
        val e = engine(st); e.start()
        val asked = play(e) { _, i -> i > 0 }
        assertEquals(2, asked)
        assertEquals(3.0, st.cards[w]!!.s, 1e-9) // the retry did not undo the lapse
        assertEquals(1, st.cards[w]!!.lapses)
    }

    @Test fun questionsGetHarderAsWordsGetStronger() {
        val st = state(); st.newPerDay = 0
        fun typeAt(w: String, s: Double, listen: Boolean = true, speak: Boolean = false): Set<QType> = (1..80).map { seed ->
            st.cards.clear()
            st.cards[w] = Card(s, 5.0, now - 1, 3, 0, now - (s * DAY_MS).toLong())
            val e = SessionEngine(st, { now }, Random(seed), { listen }, { speak }); e.start(); e.pickType(w)
        }.toSet()
        // An advanced word: sentences, typing and writing, no letter tiles or pictures.
        val hard = WordBank.inLevel(5).first { it.word.length > 9 }.word
        assertEquals(setOf(QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.TRUE_FALSE, QType.LISTEN_MCQ), typeAt(hard, 0.5))
        assertEquals(setOf(QType.CLOZE_TYPE, QType.GAPS_TYPE), typeAt(hard, 2.0))
        assertEquals(setOf(QType.DEF_TYPE, QType.CLOZE_TYPE, QType.LISTEN_TYPE), typeAt(hard, 6.0))
        assertEquals(setOf(QType.DEF_TYPE, QType.CLOZE_TYPE, QType.LISTEN_TYPE, QType.USE_IT), typeAt(hard, 40.0))
        assertEquals(setOf(QType.DEF_TYPE, QType.CLOZE_TYPE, QType.LISTEN_TYPE, QType.USE_IT, QType.SPEAK), typeAt(hard, 40.0, speak = true))
        assertFalse(QType.LISTEN_TYPE in typeAt(hard, 40.0, listen = false))
        // A starter noun: pictures, tiles and sound, and never "write your own sentence".
        val easy = WordBank.inLevel(1).first { it.pos == "noun" && it.word.length in 3..5 }.word
        assertEquals(setOf(QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.TRUE_FALSE, QType.LISTEN_MCQ, QType.SPELL_TILES, QType.PICTURE_MCQ), typeAt(easy, 0.5))
        assertEquals(setOf(QType.CLOZE_TYPE, QType.GAPS_TYPE, QType.SPELL_TILES, QType.LISTEN_MCQ), typeAt(easy, 2.0))
        assertFalse(QType.USE_IT in typeAt(easy, 40.0))
    }

    @Test fun consecutiveQuestionsAreDifferentKindsWhenPossible() {
        val st = state(); st.newPerDay = 0
        WordBank.inLevel(1).take(30).forEach { st.cards[it.word] = Card(0.6, 5.0, now - 1, 2, 0, now - DAY_MS) }
        val e = SessionEngine(st, { now }, Random(4), { true }); e.start()
        var last: QType? = null
        while (e.current != null) {
            val t = e.pickType(e.current!!.word)
            assertNotEquals(last, t); last = t
            e.grade(e.current!!.word, Grade.GOOD); e.advance()
        }
    }

    @Test fun lettersForTilesAndGapsGiveNothingAway() {
        val e = engine(state())
        WordBank.all.take(300).forEach { w ->
            val t = e.tiles(w.word, decoys = 2)
            assertEquals(w.word.length + 2, t.size)
            w.word.forEach { ch -> assertTrue(t.count { it == ch } >= w.word.count { it == ch }) }
            val p = e.gapsPattern(w.word).replace(" ", "")
            assertEquals(w.word.length, p.length)
            assertEquals(w.word.first(), p.first())
            assertTrue("${w.word}: pattern shows the whole word", '_' in p)
            p.forEachIndexed { i, ch -> if (ch != '_') assertEquals(w.word[i], ch) }
        }
    }

    @Test fun pictureOptionsHaveDistinctEmoji() {
        val e = engine(state())
        WordBank.inLevel(1).filter { it.pos == "noun" }.forEach { w ->
            val o = e.pictureOptions(w.word)
            assertTrue(o.size >= 3); assertEquals(o.size, o.map { it.emoji }.toSet().size); assertEquals(1, o.count { it.word == w.word })
        }
    }

    @Test fun newWordsComeOnlyFromTheLearnersLevel() {
        for (lv in WordBank.levelNumbers) {
            val st = state(); st.level = lv; st.newPerDay = 10
            val e = engine(st); e.start(); play(e)
            assertEquals(10, st.cards.size)
            assertTrue(st.cards.keys.all { WordBank[it].level == lv })
        }
    }

    @Test fun distractorsAreDistinctAndHaveDifferentHindiMeanings() {
        val st = state(); val e = engine(st)
        WordBank.all.forEach { w ->
            val d = e.distractors(w.word)
            assertEquals("${w.word}: needs 3 distractors", 3, d.size)
            assertFalse(d.any { it.word == w.word })
            val meanings = (d + w).map { it.meaningIn(Language.HINDI) }
            assertEquals("${w.word}: options repeat a Hindi meaning $meanings", 4, meanings.toSet().size)
        }
    }

    @Test fun optionsContainTheAnswerOnce() {
        val st = state(); val e = engine(st)
        WordBank.all.take(50).forEach { w -> assertEquals(1, e.options(w.word).count { it.word == w.word }) }
    }

    @Test fun clozeMultipleChoicePrefersBaseFormExample() {
        val st = state(); val e = engine(st)
        WordBank.all.forEach { w ->
            val ex = e.exampleFor(w.word, QType.CLOZE_MCQ)
            val hasBase = w.examples.map(Example::parse).any { it.form.equals(w.word, true) }
            if (hasBase) assertTrue(w.word, ex.form.equals(w.word, true))
        }
    }

    @Test fun knowItSkipsTheLesson() {
        val st = state(); st.newPerDay = 2
        val e = engine(st); e.start()
        val w = e.current!!.word
        assertEquals(Kind.INTRO, e.current!!.kind)
        e.knowIt(w, true)
        assertTrue(st.cards[w]!!.known)
        assertTrue(e.queue.none { it.word == w })
        e.advance(); play(e)
        assertEquals(2, st.cards.size)
        assertEquals(2, st.newDone)
    }

    @Test fun wrongKnowItKeepsTheLesson() {
        val st = state(); val e = engine(st); e.start()
        val w = e.current!!.word
        e.knowIt(w, false)
        assertNull(st.cards[w])
        assertTrue(e.queue.any { it.word == w })
    }

    @Test fun dailyNewWordLimitIsRespectedAcrossSessions() {
        val st = state(); st.newPerDay = 5
        engine(st).also { it.start(); play(it) }
        val e2 = engine(st)
        assertFalse("nothing should be left today", e2.start())
        val e3 = engine(st); assertTrue(e3.start(extraNew = 5)); play(e3)
        assertEquals(10, st.cards.size)
    }

    @Test fun newDayResetsTheNewWordCount() {
        val st = state(); st.newPerDay = 3
        engine(st).also { it.start(); play(it) }
        now += DAY_MS
        val e = engine(st); assertTrue(e.start())
        play(e)
        assertEquals(6, st.cards.size)
    }

    @Test fun streakCountsConsecutiveDays() {
        val st = state(); st.newPerDay = 1
        repeat(3) { engine(st).also { it.start(); play(it); it.finish() }; now += DAY_MS }
        assertEquals(3, st.streak)
        now += 2 * DAY_MS
        engine(st).also { it.start(); play(it); it.finish() }
        assertEquals(1, st.streak)
    }

    @Test fun progressFractionStaysInRange() {
        val st = state(); val e = engine(st); e.start()
        while (e.current != null) {
            assertTrue(e.fraction() in 0f..1f)
            val it = e.current!!
            if (it.kind != Kind.INTRO) e.grade(it.word, Grade.GOOD)
            e.advance()
        }
    }

    @Test fun longSimulationKeepsEverythingConsistent() {
        val st = state(); st.newPerDay = 10
        val r = Random(42)
        repeat(60) { day ->
            val e = engine(st, day)
            if (e.start()) { play(e) { _, _ -> r.nextDouble() < 0.85 }; e.finish() }
            now += DAY_MS
        }
        assertEquals(minOf(600, WordBank.inLevel(1).size), st.cards.size)
        assertTrue(st.cards.values.all { it.s > 0 && it.d in 1.0..10.0 })
        assertTrue("some words should be mastered after 60 days", st.mastered() > 0)
        assertEquals(st.cards.size, st.cards.keys.toSet().size)
    }

    @Test fun topicPracticeTeachesOnlyThatTopicOfTheLevel() {
        val st = state().apply { level = 2; placed = true }
        val e = engine(st)
        assertTrue(e.start(group = "food"))
        val news = e.queue.plus(listOfNotNull(e.current)).filter { it.kind == Kind.INTRO }.map { it.word }.distinct()
        assertEquals(TOPIC_NEW, news.size)
        assertTrue(news.all { WordBank[it].group == "food" && WordBank[it].level == 2 })
        // A food word from another level, due now, is not part of level 2's food practice.
        val other = WordBank.inLevel(1).first { it.group == "food" }.word
        st.cards[other] = Card(1.0, 5.0, 0, 1, 0, 0)
        val e2 = engine(st)
        assertTrue(e2.start(group = "food"))
        assertFalse(e2.queue.plus(listOfNotNull(e2.current)).any { it.word == other })
    }

    @Test fun aFinishedTopicCanStillBePractised() {
        val st = state().apply { level = 1; placed = true }
        val food = WordBank.inLevel(1).filter { it.group == "food" }
        food.forEach { st.cards[it.word] = Card(10.0, 5.0, now + 5 * 86_400_000L, 3, 0, now) } // none due
        val e = engine(st)
        assertTrue(e.start(group = "food"))
        val words = e.queue.plus(listOfNotNull(e.current)).map { it.word }.toSet()
        assertEquals(minOf(TOPIC_REVIEW, food.size), words.size)
        assertTrue(words.all { WordBank[it].group == "food" })
    }

    @Test fun listsShowOnlyTheLearnersLevel() {
        val st = state().apply { level = 2; placed = true }
        val l1 = WordBank.inLevel(1).first().word
        val l2 = WordBank.inLevel(2).first().word
        listOf(l1, l2).forEach { st.cards[it] = Card(1.0, 9.0, 0, 3, 2, 0) } // both missed before: tricky
        assertEquals(listOf(l2), st.learnedInLevel())
        assertEquals(listOf(l2), st.trickyWords())
        assertEquals(l2, st.wordOfTheDay("2026-12-11"))
        assertTrue(l1 in st.dueWords(now)) // reviews still keep words from other levels fresh
        val g = WordBank[l2].group
        assertEquals(1, st.groupProgress(g).first)
        assertEquals(WordBank.inLevel(2).count { it.group == g }, st.groupProgress(g).second)
    }
}

class PlacementAndCodecTest {
    init { TestContent.load() }
    private val now = 1_800_000_000_000L

    private fun placement(seed: Int = 3) = Placement(TestContent.repo.placementWords(), Random(seed))

    /** Answers the level test as someone who knows every word up to level [knows] and none above. */
    private fun take(p: Placement, knows: Int): Placement {
        while (!p.done) { val w = p.current!!; p.answer(if (w.level <= knows) w.word else null) }
        return p
    }

    @Test fun levelTestStartsWithAnEasyBasicWord() {
        val p = placement()
        assertEquals(2, p.current!!.level)
        assertTrue("first word ${p.current!!.word}", p.current!!.word.length <= 4)
        assertEquals(WordBank.levelNumbers, p.levels)
    }

    @Test fun levelTestPlacesEachKindOfLearnerAtTheirLevel() {
        for (knows in 0..5) for (seed in 1..5) {
            val p = take(placement(seed), knows)
            assertEquals("knows up to $knows", maxOf(1, minOf(5, knows + 1)), p.result)
            assertTrue("knows up to $knows: ${p.asked} words", p.asked <= 6)
        }
    }

    @Test fun levelTestGoesUpOnARightAnswerAndDownOnAMiss() {
        val p = placement()
        assertEquals(2, p.level)
        p.answer(p.current!!.word); assertEquals(3, p.level)
        p.answer(null); assertEquals(2, p.level)
        p.answer(null); assertEquals(1, p.level)
        p.answer(null); assertEquals(1, p.level) // can't go below the lowest level
    }

    @Test fun beginnersFinishTheTestQuickly() {
        val p = take(placement(), 0)
        assertEquals(1, p.result)
        assertEquals(3, p.asked) // a miss at Basic, then two at Starter
    }

    @Test fun anUnsureLearnerIsPlacedWithinTenWords() {
        for (seed in 1..40) {
            val rnd = Random(seed)
            val p = placement(seed)
            // Knows most of level 1-2, half of level 3, little above: answers are noisy.
            while (!p.done) { val w = p.current!!; val chance = listOf(0.0, 0.95, 0.8, 0.5, 0.2, 0.05)[w.level]; p.answer(if (rnd.nextDouble() < chance) w.word else null) }
            assertTrue("seed $seed: ${p.asked}", p.asked <= 10)
            assertTrue("seed $seed: level ${p.result}", p.result!! in 2..5)
        }
    }

    @Test fun levelTestMarksKnownWordsAndSetsTheLevel() {
        val p = take(placement(), 2)
        val st = LearnerState()
        assertEquals(3, p.apply(st, now, Random(1)))
        assertEquals(3, st.level); assertTrue(st.placed)
        assertEquals(p.right.toSet(), st.cards.keys)
        assertTrue(st.cards.values.all { it.known && it.s == 6.0 })
        assertTrue(st.nextNew(5).all { WordBank[it].level == 3 })
    }

    @Test fun newWordsTakeTurnsAcrossTopics() {
        val st = LearnerState().apply { level = 2 }
        val next = st.nextNew(20).map { WordBank[it].group }
        val topics = WordBank.inLevel(2).map { it.group }.toSet().size
        assertEquals(minOf(topics, 20), next.take(topics).toSet().size)
        assertEquals(WordBank.inLevel(2).size, st.newOrder().toSet().size)
    }

    @Test fun finishingALevelIsNoticed() {
        val st = LearnerState().apply { level = 1 }
        assertFalse(st.levelFinished())
        WordBank.inLevel(1).forEach { st.cards[it.word] = Card(1.0, 5.0, 0, 1, 0, 0) }
        assertTrue(st.levelFinished())
        assertTrue(st.nextNew(1).isEmpty())
        assertEquals(WordBank.inLevel(1).size to WordBank.inLevel(1).size, st.levelProgress(1))
    }

    @Test fun codecRoundTripsEverything() {
        val st = LearnerState().apply {
            language = Language.HINDI; newPerDay = 10; day = "2026-12-06"; newDone = 4; reviewsToday = 22
            streak = 5; streakLast = "2026-12-06"; placed = true; level = 4
            cards["borrow"] = Card(3.5, 4.2, now, 3, 1, now - DAY_MS, false)
            cards["lend"] = Card(6.0, 3.5, now + DAY_MS, 1, 0, now, true)
        }
        val back = Codec.decode(Codec.encode(st))
        assertEquals(Codec.encode(st), Codec.encode(back))
        assertEquals(Language.HINDI, back.language)
        assertEquals(st.cards, back.cards)
        assertEquals(4, back.level)
        assertEquals(5, back.streak)
    }

    @Test fun codecSurvivesEmptyOrDamagedData() {
        assertTrue(Codec.decode(null).cards.isEmpty())
        assertTrue(Codec.decode("garbage").cards.isEmpty())
        val st = Codec.decode("v1\nnpd=x\nc=borrow|1.0|5.0|1|1|0|1|0\nc=broken|line\nlang=hi")
        assertEquals(7, st.newPerDay)
        assertEquals(1, st.cards.size)
        assertEquals(Language.HINDI, st.language)
    }

    @Test fun savesFromBeforeLevelsCarryOnAtLevelThree() {
        val learning = Codec.decode("v1\nlang=hi\nplaced=1\nc=borrow|1.0|5.0|1|1|0|1|0")
        assertEquals(LearnerState.LEGACY_LEVEL, learning.level)
        assertEquals(0, Codec.decode("v1\nlang=hi").level) // never started: takes the level test
        assertEquals(0, Codec.decode(Codec.encode(LearnerState())).level)
    }

    @Test fun unknownWordsInSavedDataAreIgnoredForReviews() {
        val st = LearnerState(); st.cards["notaword"] = Card(1.0, 5.0, 0, 1, 0, 0)
        assertTrue(st.dueWords(now).isEmpty())
    }
}
