package org.navgurukul.wordpower.desktop

import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.DesktopHost
import org.navgurukul.wordpower.Voice
import org.navgurukul.wordpower.data.ContentRepo
import org.navgurukul.wordpower.data.WordBank
import java.io.File
import java.nio.file.Files

class DesktopTest {
    private object Silent : Voice {
        override val ready = true; override var slow = false
        override fun say(text: String) {}; override fun sayAll(lines: List<String>) {}; override fun stop() {}; override fun shutdown() {}
    }
    private fun host(dir: File = Files.createTempDirectory("wp").toFile()) = DesktopHost(dir, "1.2.5", Silent)

    /** Linux computers often have no fonts for these scripts, so the app brings its own (ScriptFonts.kt). */
    @Test fun theIndianScriptFontsShipAndCoverTheLanguageNames() {
        val loader = DesktopTest::class.java.classLoader
        for (file in scriptFontFiles) {
            val font = loader.getResourceAsStream(file)?.use { java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, it) }
            assertNotNull("$file is missing", font)
            val names = if ("Gujarati" in file) listOf("ગુજરાતી") else listOf("हिंदी", "मराठी")
            for (name in names) assertEquals("$file can't draw $name", -1, font!!.canDisplayUpTo(name))
        }
    }

    @Test fun progressIsSavedReadBackAndWiped() {
        val dir = Files.createTempDirectory("wp").toFile()
        host(dir).saveState("v1\nlvl=2\n")
        assertEquals("v1\nlvl=2\n", host(dir).loadState()) // a new copy of the app reads it
        assertFalse(File(dir, "state.txt.tmp").exists())
        host(dir).wipeState()
        assertNull(host(dir).loadState())
    }

    @Test fun everyWordListShipsInsideTheAppAndNothingIsDownloaded() {
        val h = host()
        assertEquals("", h.contentUrl)
        val repo = ContentRepo(h.contentDir, h::bundled, h.contentUrl, fetch = { fail("downloaded $it"); "" })
        repo.loadWordBank()
        assertEquals(listOf(1, 2, 3, 4, 5), WordBank.all.map { it.level }.distinct().sorted())
        assertTrue("word bank has ${WordBank.all.size} words", WordBank.all.size > 1000)
        assertNotNull(h.bundled(ContentRepo.PLACEMENT))
    }

    @Test fun theAnalyticsChoiceIsRemembered() {
        val dir = Files.createTempDirectory("wp").toFile()
        assertTrue(host(dir).analyticsOn)
        host(dir).analyticsOn = false
        assertFalse(host(dir).analyticsOn)
    }

    @Test fun aComputerHasNoRemindersAndSaysComputer() {
        val h = host()
        assertFalse(h.hasReminders)
        assertFalse("no GA secret in this build, so no stats and no setting", h.hasAnalytics)
        assertEquals("computer", h.device)
    }

    /** A host whose stats go to [sent] while [online] is true. */
    private class Net { var online = false; val sent = mutableListOf<Pair<String, String>>() }
    private fun statsHost(dir: File, net: Net) = DesktopHost(dir, "1.2.9", Silent, gaStream = "1:9:android:abc", gaSecret = "s3",
        send = { url, body -> if (net.online) { net.sent += url to body; true } else false }, startAnalytics = false)

    @Test fun statsWaitOnDiskWhileOfflineAndGoWhenOnline() {
        val dir = Files.createTempDirectory("wp").toFile()
        val net = Net()
        val h = statsHost(dir, net)
        assertTrue(h.hasAnalytics)
        repeat(30) { h.event("lesson_done", listOf("learned" to 5, "kind" to "new")) }
        assertEquals(0, h.analytics.flush()) // offline: nothing sent, nothing lost
        assertTrue(File(dir, "analytics-queue.txt").isFile)
        // The app closes and opens again later, online: the same queue goes, in batches of 25.
        net.online = true
        assertEquals(30, statsHost(dir, net).analytics.flush())
        assertFalse(File(dir, "analytics-queue.txt").exists())
        assertEquals(2, net.sent.size)
        val (url, body) = net.sent[0]
        assertTrue(url, url.contains("firebase_app_id=1%3A9%3Aandroid%3Aabc") && url.contains("api_secret=s3"))
        assertTrue(body, Regex("\"app_instance_id\":\"[0-9a-f]{32}\"").containsMatchIn(body))
        assertTrue(body, body.contains("\"app_platform\":{\"value\":\"desktop\"}"))
        assertTrue(body, body.contains("\"distribution\":{\"value\":\"download\"}"))
        assertTrue(body, body.contains("\"name\":\"lesson_done\",\"params\":{\"learned\":5,\"kind\":\"new\",\"platform\":\"desktop\""))
        assertTrue(body, body.contains("\"timestamp_micros\":"))
        assertEquals(25, Regex("\"name\":").findAll(body).count())
        // The id stays the same from one start to the next.
        val id = Regex("app_instance_id\":\"(\\w+)").find(body)!!.groupValues[1]
        assertTrue(net.sent[1].second.contains(id))
    }

    @Test fun eventsOlderThanGaAcceptsGoWithoutTheirTimeAndSayHowLate() {
        val dir = Files.createTempDirectory("wp").toFile()
        var now = 1_800_000_000_000L
        val a = org.navgurukul.wordpower.DesktopAnalytics(dir, "1:9:android:abc", "s", "sama_rms", "windows", "1.2.9", { "id" },
            send = { _, _ -> true }, now = { now }, startThread = false)
        val old = a.line("app_open", emptyList(), now - 5 * 86_400_000L)
        val fresh = a.line("app_open", emptyList(), now - 60_000)
        val body = a.body(listOf(old, fresh))
        assertTrue(body, body.contains("\"days_late\":5}}"))
        assertEquals(1, Regex("timestamp_micros").findAll(body).count())
        assertTrue(body, body.contains("\"distribution\":{\"value\":\"sama_rms\"}"))
        // A clock set to the past (flat battery) or an event "from the future": sent without a time of its own.
        now = 1_500_000_000_000L
        assertFalse(a.body(listOf(a.line("app_open", emptyList(), now - 60_000))).contains("timestamp_micros"))
        now = 1_800_000_000_000L
        assertFalse(a.body(listOf(a.line("app_open", emptyList(), now + 3_600_000))).contains("timestamp_micros"))
        assertTrue(body, body.contains("\"client_id\"").not() && body.contains("\"app_instance_id\":\"id\""))
    }

    @Test fun withoutTheSecretEventsAreKeptForALaterVersionThatHasIt() {
        val dir = Files.createTempDirectory("wp").toFile()
        val net = Net().apply { online = true }
        val noSecret = DesktopHost(dir, "1.2.9", Silent, gaStream = "1:9:android:abc", gaSecret = "",
            send = { u, b -> net.sent += u to b; true }, startAnalytics = false)
        assertTrue(noSecret.hasAnalytics)
        noSecret.event("app_open", emptyList())
        assertEquals(0, noSecret.analytics.flush())
        assertTrue(net.sent.isEmpty())
        assertEquals(1, statsHost(dir, net).analytics.flush())
        // GA refuses its own names, so the app's lesson "session_start" goes as "wp_session_start".
        noSecret.event("session_start", emptyList())
        statsHost(dir, net).analytics.flush()
        assertTrue(net.sent.last().second.contains("\"name\":\"wp_session_start\""))
    }

    @Test fun switchingStatsOffSendsNothingAndForgetsTheQueue() {
        val dir = Files.createTempDirectory("wp").toFile()
        val net = Net()
        val h = statsHost(dir, net)
        h.event("app_open", emptyList())
        h.analyticsOn = false
        h.event("lesson_done", emptyList())
        assertFalse(File(dir, "analytics-queue.txt").exists())
        net.online = true
        assertEquals(0, h.analytics.flush())
        assertTrue(net.sent.isEmpty())
    }

    @Test fun switchingStatsOffSaysSoOnceAndKeepsNothing() {
        val dir = Files.createTempDirectory("wp").toFile()
        val net = Net().apply { online = true }
        val h = statsHost(dir, net)
        repeat(3) { h.event("app_open", emptyList()) }
        // What the app does when the switch goes off: the event, then the setting.
        h.event("analytics_off", emptyList())
        h.analyticsOn = false
        assertEquals(1, net.sent.size)
        assertTrue(net.sent[0].second, net.sent[0].second.contains("\"name\":\"analytics_off\""))
        assertEquals(1, Regex("\"name\":").findAll(net.sent[0].second).count())
        assertFalse(File(dir, "analytics-queue.txt").exists())
        assertEquals(0, h.analytics.flush())
    }

    @Test fun aSendStoppedPartWayNeverLosesTheBacklog() {
        val dir = Files.createTempDirectory("wp").toFile()
        val net = Net()
        repeat(60) { statsHost(dir, net).event("app_open", listOf("n" to it)) }
        // The network drops after the first batch: the 35 not sent stay, whole, with no side file left behind.
        var calls = 0
        val flaky = DesktopHost(dir, "1.2.9", Silent, gaStream = "1:9:android:abc", gaSecret = "s3",
            send = { _, _ -> ++calls == 1 }, startAnalytics = false)
        assertEquals(25, flaky.analytics.flush())
        assertEquals(35, File(dir, "analytics-queue.txt").readLines().count { it.isNotBlank() })
        assertTrue(File(dir, "analytics-queue.txt").readLines().first().contains("\"n\":25"))
        assertFalse(File(dir, "analytics-queue.txt.tmp").exists())
        net.online = true
        assertEquals(35, statsHost(dir, net).analytics.flush())
        assertFalse(File(dir, "analytics-queue.txt").exists())
    }

    @Test fun updateCheckReadsGitHubsAnswerAndComparesVersions() {
        val r = Updates.parse("""{"url":"x","html_url":"https://github.com/o/r/releases/tag/v1.2.6","tag_name":"v1.2.6","name":"Word Power 1.2.6"}""")!!
        assertEquals("1.2.6", r.version)
        assertEquals("https://github.com/o/r/releases/tag/v1.2.6", r.page)
        assertTrue(Updates.isNewer("1.2.10", "1.2.9"))
        assertTrue(Updates.isNewer("1.3", "1.2.9"))
        assertFalse(Updates.isNewer("1.2.5", "1.2.5"))
        assertFalse(Updates.isNewer("1.2.4", "1.2.5"))
        assertNull(Updates.newer("o/r", "dev"))
        assertNull(Updates.parse("""{"message":"Not Found"}"""))
    }
}
