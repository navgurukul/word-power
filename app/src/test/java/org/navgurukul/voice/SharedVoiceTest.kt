package org.navgurukul.voice

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One copy of the voice for all our apps on a phone: who downloads it, who speaks, and who may ask. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 35])
class SharedVoiceTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val words = "org.navgurukul.wordpower"
    private val grammar = "org.navgurukul.grammarpower"
    private val other = if (app.packageName == words) grammar else words
    private val hello = Sound(floatArrayOf(0f, 0.5f, -1f), 22050)

    private inner class App(override val pkg: String = other, override val since: Long = 5, var has: Offer = Offer.HERE, var speaks: Boolean = true) : Neighbour {
        var said = 0
        override fun offer() = has
        override fun say(text: String, speed: Float) = if (speaks) hello.also { said++ } else null
    }
    private class Play(var on: Boolean = false, val brings: () -> Boolean = { true }) : Delivery {
        var fetched = 0; var removed = 0
        override fun coming() = on
        override fun fetch(done: (Boolean) -> Unit) { fetched++; done(brings()) }
        override fun remove() { removed++ }
    }
    private inner class Own(var here: Boolean = false) : SharedVoice.OwnVoice {
        override fun here() = here
        override fun say(text: String, speed: Float) = if (here) hello else null
    }
    /** Runs what is due at once; what is planned for later waits in [later]. */
    private class Clock : ScheduledThreadPoolExecutor(1) {
        val later = ArrayDeque<Runnable>()
        override fun execute(r: Runnable) = r.run()
        override fun schedule(r: Runnable, delay: Long, unit: TimeUnit): ScheduledFuture<*> { later += r; return super.schedule(Runnable {}, 0, unit) }
    }
    private val clock = Clock()
    private fun voice(play: Play, own: Own, vararg near: Neighbour) = SharedVoice(app, play, { near.toList() }, own, clock)

    @Test fun theFirstAppDownloadsIt() {
        val own = Own(); val play = Play { own.here = true; true }
        val v = voice(play, own)
        assertNull("not before it is ready", v.say("A line.", 1f))
        v.start(); v.start()
        assertEquals(SharedVoice.State.READY, v.state)
        assertEquals(1, play.fetched)
        assertEquals(app.packageName, v.speaker)
        assertEquals(Offer.HERE, v.offer())
    }

    @Test fun theNextAppAsksTheFirstAndDownloadsNothing() {
        val first = App(); val play = Play()
        val v = voice(play, Own(), first).apply { start() }
        assertEquals(SharedVoice.State.READY, v.state)
        assertEquals(other, v.speaker)
        assertNotNull(v.say("A line.", 1f))
        assertEquals(2, first.said) // a silent hello, and the line
        assertEquals(0, play.fetched)
        assertEquals("it can't speak for others", Offer.NOTHING, v.offer())
    }

    @Test fun itWaitsWhileTheFirstIsStillDownloading() {
        val first = App(has = Offer.COMING); val play = Play()
        val v = voice(play, Own(), first).apply { start() }
        assertEquals(SharedVoice.State.DOWNLOADING, v.state)
        first.has = Offer.HERE
        clock.later.removeFirst().run()
        assertEquals(other, v.speaker)
        assertEquals(0, play.fetched)
    }

    @Test fun whenTheFirstAppIsRemovedTheNextDownloadsIt() {
        val first = App(); val near = mutableListOf<Neighbour>(first)
        val own = Own(); val play = Play { own.here = true; true }
        val v = SharedVoice(app, play, { near }, own, clock).apply { start() }
        first.speaks = false; near.clear()
        assertNull(v.say("One.", 1f)); assertNull(v.say("Two.", 1f)) // the phone's voice reads these
        clock.later.removeFirst().run()
        assertEquals(app.packageName, v.speaker)
        assertEquals(1, play.fetched)
    }

    @Test fun ifThePhoneKeepsTheOtherAppAsleepThisOneGetsItsOwnTheSecondTime() {
        val asleep = App(has = Offer.SILENT); val own = Own(); val play = Play { own.here = true; true }
        val first = voice(play, own, asleep).apply { start() }
        assertEquals(SharedVoice.State.MISSING, first.state)
        assertEquals(0, play.fetched)
        val second = voice(play, own, asleep).apply { start() }
        assertEquals(app.packageName, second.speaker)
        assertEquals(1, play.fetched)
        // and from then on it keeps its own, even next to an older app that has one
        val third = voice(play, own, App(since = -1)).apply { start() }
        assertEquals(app.packageName, third.speaker)
        assertEquals(0, play.removed)
    }

    @Test fun ofTwoCopiesOnlyTheOldestAppsStays() {
        val play = Play()
        val v = voice(play, Own(here = true), App(since = -1)).apply { start() }
        assertEquals(other, v.speaker)
        assertEquals(1, play.removed)
        val keeps = voice(Play(), Own(here = true), App(since = Long.MAX_VALUE)).apply { start() }
        assertEquals(app.packageName, keeps.speaker)
    }

    @Test fun aCopyIsKeptWhenTheOlderAppDoesNotSpeak() {
        val play = Play()
        val v = voice(play, Own(here = true), App(since = -1, speaks = false)).apply { start() }
        assertEquals(app.packageName, v.speaker)
        assertEquals(0, play.removed)
    }

    @Test fun withoutPlayThePhonesVoiceReads() {
        val v = voice(Play { false }, Own()).apply { start() }
        assertEquals(SharedVoice.State.MISSING, v.state)
        assertNull(v.say("A line.", 1f))
    }

    /** Found on a real phone: the first app was removed while the phone was offline, and the voice never came back. */
    @Test fun aDownloadThatFailedIsTriedAgain() {
        var online = false; val own = Own()
        val play = Play { if (online) own.here = true; online }
        val v = voice(play, own).apply { start() }
        assertEquals(SharedVoice.State.MISSING, v.state)
        clock.later.removeFirst().run() // still offline
        assertEquals(SharedVoice.State.MISSING, v.state)
        assertEquals("one try at a time", 1, clock.later.size)
        online = true
        clock.later.removeFirst().run()
        assertEquals(app.packageName, v.speaker)
        assertEquals(3, play.fetched)
        assertTrue("and then it stops", clock.later.isEmpty())
    }

    @Test fun ofTwoDownloadsAtTheSameMomentOnlyTheOldestAppsStays() {
        val older = App(since = -1, has = Offer.NOTHING); val own = Own()
        val play = Play { own.here = true; older.has = Offer.HERE; true }
        val v = voice(play, own, older).apply { start() }
        assertEquals(other, v.speaker)
        assertEquals(1, play.removed)
    }

    // ---- calls that hang ----
    @Test fun aCallThatHangsGivesTheTurnToThePhonesVoice() {
        val patient = Patient("test", seconds = 1); val let = CountDownLatch(1)
        assertNull(patient.run { let.await(); "late" })
        assertTrue(patient.stuck)
        assertNull("the queue behind it doesn't wait for ever", patient.run { "next" })
        let.countDown()
        assertEquals("works again", "after", patient.run { "after" })
        assertFalse(patient.stuck)
        assertNull(patient.run<String> { error("fails") })
    }

    // ---- the sound between two apps ----
    @Test fun aSoundArrivesWhole() {
        val long = Sound(FloatArray(200_000) { (it % 200 - 100) / 100f }, 22050)
        val got = VoiceProvider.unpack(VoiceProvider.pack(long).inputStream()) // the pipe itself: SharedVoiceOnPhoneTest
        assertEquals(22050, got.rate)
        assertArrayEquals(long.samples, got.samples, 0.0001f)
        assertThrows(IllegalArgumentException::class.java) { VoiceProvider.unpack(VoiceProvider.pack(Sound(FloatArray(0), 22050)).inputStream()) }
        val line = VoiceProvider.line(other, "Rock & roll? 50% हाँ", 0.8f)
        assertEquals("Rock & roll? 50% हाँ", line.getQueryParameter("text"))
        assertEquals("0.8", line.getQueryParameter("speed"))
    }

    // ---- who may ask ----
    private fun install(pkg: String, key: String) {
        @Suppress("DEPRECATION")
        shadowOf(app.packageManager).installPackage(PackageInfo().apply { packageName = pkg; signatures = arrayOf(Signature(key)) })
    }
    private fun askAs(caller: String?): Bundle? {
        val provider = Robolectric.buildContentProvider(VoiceProvider::class.java).create(app.packageName + VoiceProvider.SUFFIX).get()
        shadowOf(provider).setCallingPackage(caller)
        return provider.call(VoiceProvider.HAVE, null, null)
    }

    @Test fun onlyOurAppsGetAnAnswer() {
        install(app.packageName, "0a")
        install("com.example.stranger", "0b")
        install(other, "0b") // our app's name, somebody else's key
        for (caller in listOf("com.example.stranger", other, "not.installed", null)) assertThrows(SecurityException::class.java) { askAs(caller) }
        install(other, "0a") // both built together
        assertEquals("NOTHING", askAs(other)!!.getString(VoiceProvider.HAVE))
    }

    @Test fun anotherAppAtOurVoiceAddressIsNotAsked() {
        install(app.packageName, "0a"); install(other, "0a") // a version from before the shared voice
        val pm = shadowOf(app.packageManager)
        val name = ComponentName("com.example.stranger", "com.example.stranger.P")
        pm.addOrUpdateProvider(ProviderInfo().apply { packageName = name.packageName; this.name = name.className; authority = other + VoiceProvider.SUFFIX })
        assertEquals(emptyList<String>(), OurApps.others(app))
    }

    @Test fun aKnownCertificateIsAccepted() {
        install(other, "0c")
        assertTrue(OurApps.signedWith(app.packageManager, other, setOf(OurApps.sha256(byteArrayOf(0x0c)))))
        assertFalse(OurApps.signedWith(app.packageManager, other, setOf(OurApps.sha256(byteArrayOf(0x0d)))))
    }

    @Test fun thisAppIsOnTheListAndOffersTheVoice() {
        assertTrue(app.packageName in OurApps.certificates)
        assertNotNull(app.packageManager.resolveContentProvider(app.packageName + VoiceProvider.SUFFIX, 0))
    }
}
