package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.ContentParser
import org.navgurukul.wordpower.data.Csv
import org.navgurukul.wordpower.data.Groups
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank

/** Checks every entry in the word bank, so a bad entry fails the build instead of confusing a learner. */
class WordBankTest {
    init { TestContent.load() }
    private val words = WordBank.all
    private val posAllowed = setOf("noun", "verb", "adjective", "adverb")

    @Test fun headwordsAreUniqueLowercaseSingleWords() {
        assertEquals("duplicate words", words.size, words.map { it.word }.toSet().size)
        words.forEach { assertTrue("bad headword '${it.word}'", Regex("^[a-z]+$").matches(it.word)) }
    }

    /** The slugs in the table of wordbank/GROUPS.md, which the sheet's editors follow. */
    private val documentedGroups: List<String> by lazy {
        val md = listOf(java.io.File("../wordbank/GROUPS.md"), java.io.File("wordbank/GROUPS.md")).first { it.isFile }.readText()
        Regex("""^\| ([a-z]+) \|""", RegexOption.MULTILINE).findAll(md).map { it.groupValues[1] }.filter { it != "slug" }.toList()
    }

    @Test fun appGroupsMatchGroupsMd() {
        assertEquals("Groups.all and the table in wordbank/GROUPS.md", documentedGroups.sorted(), Groups.all.map { it.slug }.sorted())
    }

    /** Exactly a slug from GROUPS.md: no blank, no fallback, no stray case or space, in every bundled word. */
    @Test fun everyWordsGroupIsADocumentedSlugExactly() {
        val known = documentedGroups.toSet()
        var checked = 0
        val bad = TestContent.assets.listFiles { f -> f.name.startsWith("level-") }!!.sortedBy { it.name }.flatMap { f ->
            Csv.records(f.readText()).also { checked += it.size }
                .filter { it["group"] !in known }.map { "${f.name} ${it["word"]}: '${it["group"]}'" }
        }
        assertTrue("words with an unknown group:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertEquals("every word read", words.size, checked)
    }

    @Test fun everyWordIsInAKnownTopicGroupAndEveryLevelHasTopics() {
        TestContent.assets.listFiles { f -> f.name.startsWith("level-") }!!.forEach { f ->
            val rows = Csv.records(f.readText())
            rows.forEach { r -> assertNotNull("${f.name} ${r["word"]}: group '${r["group"]}'", Groups.of(r["group"])) }
        }
        WordBank.levelNumbers.forEach { n ->
            val groups = WordBank.groupsIn(n)
            assertTrue("level $n has only ${groups.size} topics", groups.size >= 8)
            assertTrue("level $n: no topic of 10+ words", groups.count { it.second.size >= 10 } >= 6)
        }
    }

    @Test fun everyWordHasAllFields() {
        words.forEach {
            assertTrue("${it.word}: pos ${it.pos}", it.pos in posAllowed)
            assertTrue("${it.word}: emoji", it.emoji.isNotBlank())
            assertTrue("${it.word}: definition", it.definition.isNotBlank())
            assertEquals("${it.word}: needs 2 examples", 2, it.examples.size)
            assertTrue("${it.word}: level ${it.level}", it.level in WordBank.levelNumbers)
        }
    }

    @Test fun everyWordHasHindiMarathiAndGujaratiMeaningsInTheirOwnScripts() {
        val scripts = mapOf(Language.HINDI to Regex("[\\u0900-\\u097F]"), Language.MARATHI to Regex("[\\u0900-\\u097F]"), Language.GUJARATI to Regex("[\\u0A80-\\u0AFF]"))
        words.forEach { w ->
            scripts.forEach { (lang, rx) ->
                val m = w.meanings[lang]
                assertNotNull("${w.word}: no ${lang.englishName}", m)
                assertTrue("${w.word}: ${lang.englishName} not in its script: $m", rx.containsMatchIn(m!!))
                assertFalse("${w.word}: ${lang.englishName} contains Latin letters: $m", Regex("[A-Za-z]").containsMatchIn(m))
            }
        }
    }

    @Test fun everyWordHasAHinglishMeaningInEnglishLetters() {
        words.forEach { w ->
            val m = w.meanings[Language.HINGLISH]
            assertNotNull("${w.word}: no Hinglish", m)
            assertTrue("${w.word}: Hinglish must be plain English letters: $m", Regex("^[A-Za-z ,'-]+$").matches(m!!))
        }
    }

    @Test fun everyLevelIsBigEnough() {
        assertEquals(listOf(1, 2, 3, 4, 5), WordBank.levelNumbers)
        WordBank.levelNumbers.forEach { assertTrue("level $it has ${WordBank.inLevel(it).size} words", WordBank.inLevel(it).size >= 250) }
    }

    @Test fun levelTestHasClearWordsFromEveryLevel() {
        val p = TestContent.repo.placementWords()
        assertEquals(WordBank.levelNumbers, p.keys.sorted())
        p.forEach { (lv, ws) ->
            assertTrue("level $lv test words", ws.size >= 6)
            assertTrue(ws.all { it.level == lv && it.pos != "adverb" })
            for (lang in listOf(Language.ENGLISH, Language.HINGLISH, Language.HINDI))
                assertEquals("level $lv test words share a ${lang.englishName} meaning", ws.size, ws.map { it.meaningIn(lang) }.toSet().size)
        }
    }

    @Test fun examplesContainTheWordOnceAndNotAtTheStart() {
        words.forEach { w ->
            w.examples.forEach { s ->
                assertEquals("${w.word}: needs exactly one {word} in: $s", 1, Regex("\\{").findAll(s).count())
                val ex = Example.parse(s)
                assertTrue("${w.word}: {word} is first in: $s", ex.pre.isNotBlank())
                val form = ex.form.lowercase()
                val related = form.startsWith(w.word.take(3)) || w.alt.any { form.startsWith(it.take(3)) } || irregular(w.word, form) || w.word.length <= 3
                assertTrue("${w.word}: braced form '$form' doesn't look like the word", related)
            }
            assertNotEquals("${w.word}: both examples identical", w.examples[0], w.examples[1])
        }
    }

    /** Emoji 12+ (U+1FA70 and up) and 13.1 sequences show as empty boxes on many older phones. */
    @Test fun emojisRenderOnOlderPhones() {
        // Everything new in Emoji 12 and 13 below U+1FA70.
        val newerThan11 = listOf(0x1F6D5, 0x1F6D6, 0x1F6D7, 0x1F6FA, 0x1F6FB, 0x1F6FC, 0x1F93F, 0x1F971, 0x1F972, 0x1F977, 0x1F978, 0x1F979, 0x1F97B, 0x1F9CB, 0x1F9CC) +
            (0x1F7E0..0x1F7EB) + (0x1F90C..0x1F90F) + (0x1F9A3..0x1F9AF) + (0x1F9BA..0x1F9BF) + (0x1F9C3..0x1F9CA) + (0x1F9CD..0x1F9CF)
        words.forEach { w ->
            val cps = w.emoji.codePoints().toArray()
            assertFalse("${w.word}: emoji ${w.emoji} too new", cps.any { it >= 0x1FA70 || it in newerThan11 })
            val zwjWithNewParts = cps.contains(0x200D) && cps.any { it == 0x1F4AB || it == 0x1F4A8 || it == 0x1F525 || it == 0x1F9D1 }
            assertFalse("${w.word}: emoji sequence ${w.emoji} too new", zwjWithNewParts)
        }
    }

    @Test fun definitionsDontGiveAwayTheWord() {
        words.forEach {
            val tokens = it.definition.lowercase().split(Regex("[^a-z]+"))
            assertFalse("${it.word}: definition contains the word: ${it.definition}", it.word in tokens)
        }
    }

    @Test fun exampleParsingSplitsAroundTheWord() {
        val ex = Example.parse("She {borrowed} money.")
        assertEquals("She ", ex.pre); assertEquals("borrowed", ex.form); assertEquals(" money.", ex.post)
        assertEquals("She borrowed money.", ex.full)
    }

    @Test fun meaningFallsBackToEnglishDefinition() {
        val w = WordBank.all.first()
        assertEquals(w.definition, w.meaningIn(null))
        assertEquals(w.definition, w.meaningIn(Language.TAMIL))
        assertEquals(w.meanings[Language.HINDI], w.meaningIn(Language.HINDI))
    }

    @Test fun englishComesFirstThenHinglishHindiMarathiAndGujarati() {
        assertEquals(listOf(Language.ENGLISH, Language.HINGLISH, Language.HINDI, Language.MARATHI, Language.GUJARATI), Language.entries.filter { it.available })
        assertEquals(Language.HINGLISH, Language.fromCode("hinglish"))
        assertEquals("hi", Language.HINGLISH.spokenCode); assertEquals("mr", Language.MARATHI.spokenCode)
        assertEquals(Language.GUJARATI, Language.fromCode("gu"))
        assertNull(Language.fromCode("xx"))
        val w = WordBank.all.first()
        assertEquals(w.definition, w.meaningIn(Language.ENGLISH))
    }

    private fun irregular(word: String, form: String) = IRREGULAR[word]?.contains(form) == true
    companion object {
        val IRREGULAR = mapOf(
            "lend" to setOf("lent"), "forget" to setOf("forgot", "forgotten"), "buy" to setOf("bought"), "teach" to setOf("taught"),
            "catch" to setOf("caught"), "think" to setOf("thought"), "bring" to setOf("brought"), "seek" to setOf("sought"),
            "fight" to setOf("fought"), "choose" to setOf("chose", "chosen"), "freeze" to setOf("froze", "frozen"),
            "steal" to setOf("stole", "stolen"), "swim" to setOf("swam"), "sink" to setOf("sank", "sunk"),
            "shake" to setOf("shook"), "hang" to setOf("hung"), "dig" to setOf("dug"), "lie" to setOf("lay", "lying"),
            "feed" to setOf("fed"), "flee" to setOf("fled"), "bleed" to setOf("bled"), "breed" to setOf("bred"),
            "throw" to setOf("threw"), "blow" to setOf("blew"), "grow" to setOf("grew"), "draw" to setOf("drew"),
            "fly" to setOf("flew", "flies"), "wake" to setOf("woke", "woken"), "weep" to setOf("wept"), "sweep" to setOf("swept"),
            "creep" to setOf("crept"), "spend" to setOf("spent"), "send" to setOf("sent"), "bend" to setOf("bent"),
            "build" to setOf("built"), "deal" to setOf("dealt"), "mean" to setOf("meant"), "lose" to setOf("lost"),
            "hold" to setOf("held"), "tear" to setOf("tore", "torn"), "wear" to setOf("wore", "worn"), "swear" to setOf("swore", "sworn"),
            "bear" to setOf("bore", "borne"), "bite" to setOf("bit", "bitten"), "hide" to setOf("hid", "hidden"),
            "ride" to setOf("rode"), "rise" to setOf("rose", "risen"), "arise" to setOf("arose", "arisen"), "drive" to setOf("drove"),
            "strike" to setOf("struck"), "stick" to setOf("stuck"), "sting" to setOf("stung"), "swing" to setOf("swung"),
            "forgive" to setOf("forgave"), "forbid" to setOf("forbade", "forbidden"), "overcome" to setOf("overcame"),
            "undergo" to setOf("underwent"), "withdraw" to setOf("withdrew", "withdrawn"), "seek" to setOf("sought"),
            "tell" to setOf("told"), "sell" to setOf("sold"), "leave" to setOf("left"), "feel" to setOf("felt"),
            "keep" to setOf("kept"), "sleep" to setOf("slept"), "pay" to setOf("paid"), "lay" to setOf("laid"),
            "say" to setOf("said"), "hear" to setOf("heard"), "understand" to setOf("understood"), "stand" to setOf("stood"),
            "begin" to setOf("began", "begun"), "sing" to setOf("sang", "sung"), "ring" to setOf("rang", "rung"),
            "spread" to setOf("spread"), "spit" to setOf("spat"), "slide" to setOf("slid"), "shine" to setOf("shone"),
            "shoot" to setOf("shot"), "light" to setOf("lit"), "speed" to setOf("sped"), "lead" to setOf("led"),
            "mislead" to setOf("misled"), "beat" to setOf("beaten"), "eat" to setOf("ate"), "fall" to setOf("fell"),
            "take" to setOf("took"), "give" to setOf("gave"), "come" to setOf("came"), "go" to setOf("went"),
            "run" to setOf("ran"), "sit" to setOf("sat"), "see" to setOf("saw", "seen"), "drink" to setOf("drank"),
            "write" to setOf("wrote", "written"), "make" to setOf("made"), "find" to setOf("found"), "know" to setOf("knew"),
            "meet" to setOf("met"), "good" to setOf("better", "best"), "bad" to setOf("worse", "worst"),
            "mouse" to setOf("mice"), "child" to setOf("children"), "foot" to setOf("feet"), "tooth" to setOf("teeth"),
            "man" to setOf("men"), "woman" to setOf("women"), "person" to setOf("people"), "knife" to setOf("knives"),
            "leaf" to setOf("leaves"), "wife" to setOf("wives"), "thief" to setOf("thieves"), "shelf" to setOf("shelves"),
            "cling" to setOf("clung"), "foresee" to setOf("foresaw"), "undertake" to setOf("undertook"), "uphold" to setOf("upheld"),
        )
    }
}
