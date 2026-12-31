package org.navgurukul.wordpower.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.navgurukul.wordpower.Speaker

/** The Kotlin text step matches the voice's own (aarzoo-piper-fresh train/text_step.py) on all its test vectors. */
class TextStepTest {
    /** text_step_vectors.json: a list of {"typed": ..., "cleaned": ...}; read without a JSON library. */
    private fun vectors(): List<Pair<String, String>> {
        val raw = javaClass.classLoader!!.getResource("text_step_vectors.json")!!.readText(Charsets.UTF_8)
        val str = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"")
        val tokens = str.findAll(raw).map { unescape(it.groupValues[1]) }.toList()
        val out = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i + 3 < tokens.size) {
            check(tokens[i] == "typed" && tokens[i + 2] == "cleaned") { "unexpected layout at $i" }
            out += tokens[i + 1] to tokens[i + 3]; i += 4
        }
        return out
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\') { sb.append(c); i++; continue }
            when (val n = s[i + 1]) {
                'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                'u' -> { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                else -> sb.append(n)
            }
            i += 2
        }
        return sb.toString()
    }

    @Test fun allVoiceVectorsPass() {
        val v = vectors()
        assertEquals(20, v.size)
        v.forEach { (typed, cleaned) -> assertEquals("typed: $typed", cleaned, TextStep.rewrite(typed)) }
    }

    @Test fun englishCasesFromThePack() {
        mapOf(
            "plan" to "plan.",
            "What is your plan for Sunday" to "What is your plan for Sunday.",
            "I can\u2019t untie this knot" to "I can't untie this knot.",
            "great-grandmother -" to "great-grandmother.",
            "A \"quoted\" (word)..." to "A quoted word.",
            "Wait... what?" to "Wait, what?",
            "What is your {plan} for Sunday?" to "What is your plan for Sunday?",
            // The gapped sentence of a fill-the-gap question.
            "I lost my \u2026 yesterday." to "I lost my, yesterday.",
        ).forEach { (typed, cleaned) -> assertEquals(cleaned, TextStep.rewrite(typed)) }
    }

    @Test fun numbersAreEnglishWords() {
        assertEquals("There are two guards at the bank.", TextStep.forSpeech("There are 2 guards at the bank."))
        assertEquals("one thousand two hundred people.", TextStep.forSpeech("1,200 people"))
        assertEquals("at nine thirty.", TextStep.forSpeech("at 9 30"))
        assertEquals("three point five km.", TextStep.forSpeech("3.5 km"))
        assertEquals("twenty one", TextStep.words(21))
        assertEquals("one hundred five", TextStep.words(105))
    }

    @Test fun emojiAndSignsAreNotSpoken() {
        assertEquals("kitchen.", TextStep.forSpeech("\uD83C\uDF73 kitchen"))
        assertEquals("salt and pepper.", TextStep.forSpeech("salt & pepper"))
        assertEquals("a b.", TextStep.forSpeech("a *#b"))
        // Devanagari stays as it is.
        assertEquals("\u0930\u0938\u094B\u0908.", TextStep.forSpeech("\u0930\u0938\u094B\u0908"))
    }

    @Test fun loneWordsAreToldApartFromSentences() {
        assertTrue(Speaker.isLoneWord("plan"))
        assertTrue(Speaker.isLoneWord("great-grandmother"))
        assertFalse(Speaker.isLoneWord("This is how I will sound."))
        assertFalse(Speaker.isLoneWord("look after"))
        assertEquals("Plan!", TextStep.forSpeech(Speaker.loneWordText("plan")))
    }
}
