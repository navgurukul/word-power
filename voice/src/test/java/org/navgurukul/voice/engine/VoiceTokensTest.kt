package org.navgurukul.voice.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The engine ends the whole app on a tokens.txt it can't read, so the one we ship is checked on every push. */
class VoiceTokensTest {
    private val good = "_ 0\n^ 1\n$ 2\n  3\na 14\n3 133\n"

    @Test fun theVoiceWeShipIsReadable() =
        assertTrue(VoiceTokens.valid(File("src/main/assets/voice/tokens.txt").readText()))

    @Test fun aGoodFilePasses() = assertTrue(VoiceTokens.valid(good))

    @Test fun windowsLineEndingsFail() = assertFalse(VoiceTokens.valid(good.replace("\n", "\r\n")))

    @Test fun whatEndsTheAppFails() {
        assertFalse("twice", VoiceTokens.valid(good + "a 15\n"))
        assertFalse("two characters", VoiceTokens.valid(good + "ab 15\n"))
        assertFalse("no number", VoiceTokens.valid(good + "b x\n"))
        assertFalse("a needed one is missing", VoiceTokens.valid(good.replace("^ 1\n", "")))
        assertFalse("empty", VoiceTokens.valid(""))
    }
}
