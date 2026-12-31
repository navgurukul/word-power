package org.navgurukul.voice.engine

/**
 * Checks the voice's tokens.txt the way the engine reads it. On a bad line the engine ends the whole app
 * (sherpa-onnx 1.13.8, piper-phonemize-lexicon.cc, ReadTokens), which no try/catch can stop, so a file that fails
 * here is never given to it. Windows line endings are such a mistake: 1.2.12 (34) closed at every start because of them.
 */
object VoiceTokens {
    fun valid(text: String): Boolean {
        if ('\r' in text) return false
        val seen = HashSet<Int>()
        for (line in text.split('\n')) {
            if (line.isEmpty()) continue
            // "a 14", and for the space itself "  3".
            val symbol = line.substringBeforeLast(' ')
            if (line.substringAfterLast(' ').toIntOrNull() == null) return false
            if (symbol.isEmpty() || symbol.codePointCount(0, symbol.length) != 1) return false
            if (!seen.add(symbol.codePointAt(0))) return false
        }
        return "_^$".all { it.code in seen } // the engine needs these three
    }
}
