package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.*
import kotlin.random.Random

/** Version 2 features: tour flag, history, best streak, tricky words, focused sessions, word of the day, milestones, the Ella link. */
class FeaturesTest {
    init { TestContent.load() }
    private var now = 1_800_000_000_000L
    private fun state() = LearnerState().apply { language = Language.HINDI }
    private fun engine(st: LearnerState, seed: Int = 1) = SessionEngine(st, { now }, Random(seed), { true })
    private fun w(i: Int) = WordBank.all[i].word

    @Test fun newSettingsRoundTrip() {
        val st = state().apply {
            tourSeen = true; reminderOn = true; reminderHour = 21; reminderAsked = true; autoPlay = false; slowSpeech = true; bestStreak = 9
            history["2026-12-01"] = 12; history["2026-12-02"] = 30
        }
        val back = Codec.decode(Codec.encode(st))
        assertTrue(back.tourSeen); assertTrue(back.reminderOn); assertEquals(21, back.reminderHour); assertTrue(back.reminderAsked)
        assertFalse(back.autoPlay); assertTrue(back.slowSpeech); assertEquals(9, back.bestStreak)
        assertEquals(mapOf("2026-12-01" to 12, "2026-12-02" to 30), back.history.toMap())
        assertEquals(Codec.encode(st), Codec.encode(back))
    }

    @Test fun dailyReminderIsOnByDefaultAndStaysOffForPeopleWhoTurnedItOff() {
        val fresh = LearnerState()
        assertTrue(fresh.reminderOn); assertEquals(19, fresh.reminderHour); assertFalse(fresh.reminderAsked)
        assertTrue(Codec.decode(null).reminderOn)
        // Saved before reminders were on by default: never chose -> on; chose "off" -> stays off; chose "on" -> on.
        assertTrue(Codec.decode("v1\nrem=0|19|0\n").reminderOn)
        assertTrue(Codec.decode("v1\nrem=0|19\n").reminderOn)
        assertFalse(Codec.decode("v1\nrem=0|20|1\n").reminderOn)
        assertTrue(Codec.decode("v1\nrem=1|21|1\n").let { it.reminderOn && it.reminderHour == 21 })
        val off = LearnerState().apply { reminderOn = false; reminderAsked = true }
        assertFalse(Codec.decode(Codec.encode(off)).reminderOn)
    }

    @Test fun oldSavesSkipTheTourOnlyForPeopleAlreadyLearning() {
        val learning = Codec.decode("v1\nlang=hi\nstreak=4|2026-12-06\nc=borrow|1.0|5.0|1|1|0|1|0")
        assertTrue(learning.tourSeen)
        assertEquals(4, learning.bestStreak)
        assertTrue(learning.autoPlay) // default on
        val fresh = Codec.decode("v1\nlang=hi")
        assertFalse(fresh.tourSeen)
    }

    @Test fun answersAreCountedPerDayAndHistoryIsCapped() {
        val st = state()
        val e = engine(st); assertTrue(e.start())
        var n = 0
        while (e.current != null) { val it = e.current!!; if (it.kind != Kind.INTRO) { e.pickType(it.word); e.grade(it.word, Grade.GOOD); n++ }; e.advance() }
        assertEquals(n, st.history[Days.key(now)])
        repeat(200) { st.recordAnswer("2020-%02d-%02d".format(it / 28 + 1, it % 28 + 1)) }
        assertEquals(LearnerState.HISTORY_DAYS, st.history.size)
    }

    @Test fun bestStreakFollowsTheLongestRun() {
        val st = state()
        st.recordPractice("2026-12-01", "2026-11-30"); st.recordPractice("2026-12-02", "2026-12-01"); st.recordPractice("2026-12-03", "2026-12-02")
        assertEquals(3, st.bestStreak)
        st.recordPractice("2026-12-10", "2026-12-09")
        assertEquals(1, st.streak); assertEquals(3, st.bestStreak)
    }

    @Test fun trickyWordsAreMissedOrHardOnesHardestFirst() {
        val st = state()
        st.cards[w(0)] = Card(3.0, 4.0, now + DAY_MS, 3, 0, now)          // easy: not tricky
        st.cards[w(1)] = Card(1.0, 5.0, now + DAY_MS, 3, 2, now)          // missed twice
        st.cards[w(2)] = Card(1.0, 7.5, now + DAY_MS, 3, 0, now)          // hard
        st.cards[w(3)] = Card(6.0, 7.5, now + DAY_MS, 1, 0, now, known = true) // known from the level check: not tricky
        assertEquals(listOf(w(1), w(2)), st.trickyWords())
    }

    @Test fun focusedSessionReviewsOnlyTheChosenWordsEvenIfNotDue() {
        val st = state()
        (0 until 5).forEach { st.cards[w(it)] = Card(5.0, 5.0, now + 3 * DAY_MS, 2, 1, now - DAY_MS) }
        val e = engine(st)
        assertTrue(e.start(only = listOf(w(1), w(3), "notaword", w(900))))
        val seen = mutableSetOf<String>()
        while (e.current != null) { val it = e.current!!; assertEquals(Kind.REV, it.kind); seen += it.word; e.pickType(it.word); e.grade(it.word, Grade.GOOD); e.advance() }
        assertEquals(setOf(w(1), w(3)), seen)
        assertEquals(0, st.newDone) // no new words in a focused session
        assertTrue(st.cards.getValue(w(1)).due > now)
    }

    @Test fun focusedSessionWithNothingLearnedDoesNotStart() {
        assertFalse(engine(state()).start(only = listOf(w(0))))
    }

    @Test fun summaryListsMissedWordsAndNewBestStreak() {
        val st = state(); st.streak = 2; st.bestStreak = 2; st.streakLast = Days.key(now - DAY_MS)
        val e = engine(st); e.start()
        var first = true
        while (e.current != null) {
            val it = e.current!!
            if (it.kind != Kind.INTRO) { e.pickType(it.word); e.grade(it.word, if (first) Grade.AGAIN else Grade.GOOD); first = false }
            e.advance()
        }
        val s = e.finish()
        assertEquals(1, s.missed.size)
        assertEquals(3, s.streak); assertTrue(s.newBest)
    }

    @Test fun wordOfTheDayIsStableForADayAndFallsBackToTheNextNewWord() {
        val st = state()
        assertEquals(st.nextNew(1).first(), st.wordOfTheDay("2026-12-07"))
        (0 until 20).forEach { st.cards[w(it)] = Card(3.0, 5.0, now, 1, 0, now) }
        val a = st.wordOfTheDay("2026-12-07")
        assertEquals(a, st.wordOfTheDay("2026-12-07"))
        assertTrue(a in st.cards)
        val days = (1..28).map { st.wordOfTheDay("2026-12-%02d".format(it)) }.toSet()
        assertTrue("should vary across days", days.size > 3)
    }

    @Test fun recentWordsPreferWordsLearnedHereNewestFirst() {
        val st = state()
        st.cards[w(0)] = Card(3.0, 5.0, now, 1, 0, now - 3 * DAY_MS)
        st.cards[w(1)] = Card(3.0, 5.0, now, 1, 0, now - DAY_MS)
        st.cards[w(2)] = Card(6.0, 3.5, now, 1, 0, now, known = true)
        assertEquals(listOf(w(1), w(0), w(2)), st.recentWords())
        assertEquals(1, st.recentWords(1).size)
    }

    @Test fun milestonesTrackLearnedMasteredAndStreaks() {
        val st = state()
        assertTrue(Milestones.of(st).none { it.earned })
        (0 until 50).forEach { st.cards[w(it)] = Card(if (it < 25) 40.0 else 2.0, 5.0, now, 1, 0, now) }
        st.bestStreak = 7
        val earned = Milestones.of(st).filter { it.earned }.map { it.title }.toSet()
        assertEquals(setOf("First word", "3-day streak", "50 words", "7-day streak", "25 mastered"), earned)
        val hundred = Milestones.of(st).first { it.title == "100 words" }
        assertEquals(0.5f, hundred.fraction, 0.001f)
    }

    @Test fun ellaLinkCarriesCleanWordsSourceAndLanguage() {
        val none: (String) -> String? = { null }
        assertEquals("ellatutor://practice/words?g=boil&g=brave&w=boil&w=brave&src=wordpower&lang=hi", EllaLink.uri(listOf("boil", " Brave ", "boil"), "hi", none))
        assertEquals("ellatutor://practice/words?g=give%20up&g=don't&w=give%20up&w=don't&src=wordpower", EllaLink.uri(listOf("give up", "don't"), null, none).replace("%27", "'"))
        val topics = mapOf("road" to "places", "traffic" to "places", "infrastructure" to "places", "borrow" to "money", "brave" to "describe")
        assertEquals(
            "ellatutor://practice/words?g=places:road,traffic,infrastructure&g=money:borrow&g=describe:brave" +
                "&w=road&w=traffic&w=infrastructure&w=borrow&w=brave&src=wordpower&lang=hi",
            EllaLink.uri(listOf("road", "traffic", "infrastructure", "borrow", "brave"), "hi", topics::get),
        )
        assertEquals(listOf("ok"), EllaLink.clean(listOf("ok", "bad&w=x", "<script>", "", "x".repeat(30), "१२३")))
        assertEquals(EllaLink.MAX_WORDS, EllaLink.clean(WordBank.all.take(20).map { it.word }).size)
        // every word in the bank is a valid Ella word
        assertTrue(WordBank.all.all { EllaLink.clean(listOf(it.word)).size == 1 })
    }

    private fun groups(words: List<String>, topics: Map<String, String>) =
        EllaLink.group(words, topics::get).map { (it.topic ?: "-") + ":" + it.words.joinToString(",") }

    @Test fun ellaGroupsPutWordsOfOneTopicTogether() {
        val topics = mapOf("road" to "places", "borrow" to "money", "traffic" to "places", "cheap" to "money", "bus" to "places")
        assertEquals(listOf("places:road,traffic,bus", "money:borrow,cheap"), groups(listOf("road", "borrow", "traffic", "cheap", "bus"), topics))
    }

    @Test fun ellaGroupsHoldAtMostThreeWords() {
        val words = listOf("a", "b", "c", "d", "e", "f", "g")
        assertEquals(listOf("food:a,b,c", "food:d,e,f", "food:g"), groups(words, words.associateWith { "food" }))
    }

    @Test fun ellaGroupsKeepCatchAllTopicsAndUnknownWordsAlone() {
        val topics = mapOf("today" to "time", "early" to "time", "tall" to "describe", "short" to "describe", "run" to "actions", "jump" to "actions")
        assertEquals(
            listOf("time:today", "time:early", "describe:tall", "describe:short", "actions:run", "actions:jump", "-:zebra", "-:yak"),
            groups(listOf("today", "early", "tall", "short", "run", "jump", "zebra", "yak"), topics),
        )
    }

    @Test fun ellaGroupsHaveEveryWordOnceFromTheWordBank() {
        val words = EllaLink.clean(WordBank.all.shuffled(Random(3)).map { it.word })
        val sent = EllaLink.group(words, EllaLink::bankTopic)
        assertEquals(words.sorted(), sent.flatMap { it.words }.sorted())
        assertTrue(sent.all { it.words.size in 1..EllaLink.MAX_GROUP })
        assertTrue(sent.all { g -> g.words.all { EllaLink.bankTopic(it) == g.topic } })
        assertTrue(sent.filter { it.topic in EllaLink.ALONE_TOPICS }.all { it.words.size == 1 })
        // A topic is split only once it has a full group.
        sent.groupBy { it.topic }.filterKeys { it !in EllaLink.ALONE_TOPICS }.values.forEach { same -> assertTrue(same.dropLast(1).all { it.words.size == EllaLink.MAX_GROUP }) }
        // The link carries the same words in g and in w.
        val link = EllaLink.uri(words, "hi")
        assertEquals(words.size, Regex("[?&]w=").findAll(link).count())
        assertEquals(sent.size, Regex("[?&]g=").findAll(link).count())
    }

    @Test fun resetKeepsSettingsButClearsProgress() {
        val st = state().apply { reminderOn = true; autoPlay = false; bestStreak = 5; history["2026-12-01"] = 3; cards[w(0)] = Card(1.0, 5.0, now, 1, 0, now) }
        st.reset()
        assertTrue(st.cards.isEmpty()); assertTrue(st.history.isEmpty()); assertEquals(0, st.bestStreak)
        assertTrue(st.reminderOn); assertFalse(st.autoPlay)
    }
}
