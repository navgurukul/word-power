package org.navgurukul.wordpower

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.Syllables

/** "Sound it out": every word's syllables, from the Moby list (tools/build_syllables.py). */
class SyllablesTest {
    init { TestContent.load() }

    @Test fun knownWordsSplitAsADictionaryDoes() {
        assertEquals(listOf("ba", "na", "na"), Syllables.of("banana"))
        assertEquals(listOf("el", "e", "phant"), Syllables.of("elephant"))
        assertEquals(listOf("im", "por", "tant"), Syllables.of("important"))
        assertEquals(listOf("beau", "ti", "ful"), Syllables.of("beautiful"))
        assertEquals(listOf("veg", "e", "ta", "ble"), Syllables.of("vegetable"))
        assertEquals(listOf("at", "tach"), Syllables.of("attach")) // a hand fix: Moby has at-ta-ch
    }

    @Test fun oneSyllableAndUnknownWordsHaveNoSplit() {
        assertNull(Syllables.of("cat"))
        assertNull(Syllables.of("drag")) // Moby's dra-g, left out by hand
        assertNull(Syllables.of("touch"))
        assertNull(Syllables.of("qwertyzzz"))
    }

    @Test fun aSplitKeepsTheWordsOwnCase() {
        assertEquals(listOf("Ba", "na", "na"), Syllables.of("Banana"))
    }

    @Test fun everySplitSpellsItsWordAndEverySyllableHasAVowel() {
        val vowel = Regex("[aeiouy]", RegexOption.IGNORE_CASE)
        var split = 0
        WordBank.all.forEach { w ->
            val parts = Syllables.of(w.word) ?: return@forEach
            split++
            assertEquals(w.word, parts.joinToString(""))
            assertTrue("${w.word}: $parts", parts.size >= 2 && parts.all { vowel.containsMatchIn(it) })
        }
        // Most two-or-more-syllable words in the lists have a split (1,823 of 2,662 words when it was built).
        assertTrue("only $split words split", split > 1500)
    }
}

/** The voice accent picked in Settings is saved with the learner's progress. */
class VoiceAccentTest {
    @Test fun accentIsSavedAndNeverPickedMeansTheUsualVoice() {
        val st = org.navgurukul.wordpower.domain.LearnerState()
        assertEquals("", org.navgurukul.wordpower.domain.Codec.decode(org.navgurukul.wordpower.domain.Codec.encode(st)).accent)
        st.accent = "en-GB"
        val text = org.navgurukul.wordpower.domain.Codec.encode(st)
        assertTrue(text.contains("accent=en-GB"))
        assertEquals("en-GB", org.navgurukul.wordpower.domain.Codec.decode(text).accent)
    }
}
