package org.navgurukul.voice

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.sqrt

/**
 * On a phone with two of our apps: the other one has the voice (its single APK, with the module inside), this one
 * doesn't. This app must speak through it. How to run it: docs/shared-voice.md.
 */
@RunWith(AndroidJUnit4::class)
class SharedVoiceOnPhoneTest {
    private val app: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun thisAppSpeaksWithTheOtherAppsVoice() {
        val other = OurApps.certificates.keys.first { it != app.packageName }
        assertNotNull("install $other too", app.packageManager.resolveContentProvider(other + VoiceProvider.SUFFIX, 0))
        val voice = SharedVoice.of(app)
        assertFalse("this app must not have its own copy", voice.own.here())

        val from = SystemClock.elapsedRealtime()
        voice.start()
        while (voice.state == SharedVoice.State.DOWNLOADING && SystemClock.elapsedRealtime() - from < 90_000) Thread.sleep(50)
        assertEquals(SharedVoice.State.READY, voice.state)
        assertEquals(other, voice.speaker)
        Log.i("SharedVoiceTest", "ready after ${SystemClock.elapsedRealtime() - from} ms")

        for (line in listOf("She goes to school every day.", "They have been waiting for the bus since morning.", "I am happy to see you.")) {
            val t = SystemClock.elapsedRealtime()
            val s = voice.say(line, 1f)
            val took = SystemClock.elapsedRealtime() - t
            assertNotNull(line, s)
            val seconds = s!!.samples.size.toFloat() / s.rate
            val loud = sqrt(s.samples.fold(0.0) { a, x -> a + x * x } / s.samples.size)
            Log.i("SharedVoiceTest", "\"$line\" $seconds s of sound in $took ms, loudness $loud")
            assertEquals(22050, s.rate)
            assertTrue("$seconds s", seconds in 0.8f..8f)
            assertTrue("silent: $loud", loud > 0.01)
        }
        val slow = voice.say("I am happy to see you.", 0.8f)!!.samples.size
        val normal = voice.say("I am happy to see you.", 1.0f)!!.samples.size
        assertTrue("slower is longer: $slow $normal", slow > normal)
    }
}
