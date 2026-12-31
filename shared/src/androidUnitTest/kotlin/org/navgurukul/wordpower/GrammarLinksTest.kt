package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.Word
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.AppLinks
import org.navgurukul.wordpower.domain.GrammarLinks

/** Which Grammar Power lesson goes with a topic or word, and the links between the apps. */
class GrammarLinksTest {
    init { TestContent.load() }

    private fun word(w: String, pos: String, group: String) = Word(w, pos, "", "", emptyMap(), emptyList(), emptyList(), 1, group = group)

    @Test fun everyTopicHasALessonAndEveryLessonIsKnown() {
        Groups.all.forEach { g -> assertTrue(g.slug, GrammarLinks.byGroup[g.slug].orEmpty().isNotEmpty()) }
        GrammarLinks.byGroup.values.flatten().forEach { assertNotNull(it, GrammarLinks.lessons[it]) }
        GrammarLinks.lessons.forEach { (id, l) -> assertEquals(id, l.id); assertTrue(l.level in 1..8) }
        // every word in the bank gets a lesson, at every level
        (1..5).forEach { lv -> WordBank.all.forEach { assertNotNull(it.word, GrammarLinks.forWord(it, lv)) } }
    }

    @Test fun lessonsFitTheLearnersLevel() {
        assertEquals("ed-ing-adjectives", GrammarLinks.forGroup("feelings", 1)?.id)
        assertEquals("wishes", GrammarLinks.forGroup("feelings", 4)?.id)
        assertEquals("some-any-much-many", GrammarLinks.forGroup("food", 1)?.id)
        assertEquals("countable-uncountable", GrammarLinks.forGroup("food", 5)?.id)
        assertEquals("prepositions-movement", GrammarLinks.forGroup("places", 2)?.id)
        // never harder than the learner's level allows, unless the topic has nothing easier
        (1..5).forEach { lv -> Groups.all.forEach { g ->
            val l = GrammarLinks.forGroup(g.slug, lv)!!
            val easiest = GrammarLinks.byGroup.getValue(g.slug).minOf { GrammarLinks.lessons.getValue(it).level }
            assertTrue("${g.slug} $lv", l.level <= maxOf(GrammarLinks.cap(lv), easiest))
        } }
        assertNull(GrammarLinks.forGroup("nope", 1))
    }

    @Test fun aWordsPartOfSpeechCanPickTheLesson() {
        assertEquals("ed-ing-adjectives", GrammarLinks.forWord(word("bored", "adjective", "feelings"), 3)?.id)
        assertEquals("ed-ing-adjectives", GrammarLinks.forWord(word("boring", "adjective", "describe"), 1)?.id)
        assertEquals("adverbs", GrammarLinks.forWord(word("quickly", "adverb", "describe"), 1)?.id)
        assertEquals("comparatives", GrammarLinks.forWord(word("big", "adjective", "describe"), 1)?.id)
        assertEquals("past-simple", GrammarLinks.forWord(word("boil", "verb", "food"), 1)?.id)
        assertEquals("countable-uncountable", GrammarLinks.forWord(word("boil", "verb", "food"), 5)?.id)
        assertEquals("possessive-s", GrammarLinks.forWord(word("cousin", "noun", "family"), 1)?.id)
    }

    @Test fun theMainTopicOfASession() {
        assertEquals("food", GrammarLinks.mainGroup(listOf("food", "home", "food")))
        assertEquals("home", GrammarLinks.mainGroup(listOf("home", "food")))
        assertNull(GrammarLinks.mainGroup(emptyList()))
    }

    @Test fun linksToGrammarPower() {
        val l = GrammarLinks.lessons.getValue("past-simple")
        assertEquals("grammarpower://lesson/past-simple?src=wordpower", GrammarLinks.uri(l))
        val store = GrammarLinks.storeUrl("topic")
        assertTrue(store.startsWith("https://play.google.com/store/apps/details?id=org.navgurukul.grammarpower&referrer="))
        assertTrue(store.contains("utm_source%3Dwordpower") && store.contains("utm_campaign%3Dtopic"))
    }

    @Test fun linksFromGrammarPower() {
        assertEquals(AppLinks.Topic("feelings"), AppLinks.parse("wordpower://topic/feelings?src=grammarpower"))
        assertEquals(AppLinks.OneWord("give up"), AppLinks.parse("wordpower://word/give%20up"))
        assertEquals(AppLinks.OneWord("don't"), AppLinks.parse("wordpower://word/don%27t"))
        assertEquals(AppLinks.Topic("food"), AppLinks.parse("wordpower://topic/Food"))
        assertNull(AppLinks.parse("wordpower://topic/fo%3Cscript"))
        assertNull(AppLinks.parse("wordpower://lesson/food"))
        assertNull(AppLinks.parse("https://example.com/topic/food"))
        assertNull(AppLinks.parse("wordpower://word/" + "x".repeat(30)))
        assertNull(AppLinks.parse(null))
        assertEquals("grammarpower", AppLinks.source("wordpower://topic/food?src=grammarpower"))
        assertEquals("other", AppLinks.source("wordpower://topic/food"))
    }
}
