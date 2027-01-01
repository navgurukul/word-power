package org.navgurukul.wordpower.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.EncodedImageFormat
import org.junit.Assert.*
import org.junit.Test
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.DesktopHost
import org.navgurukul.wordpower.Tab
import org.navgurukul.wordpower.Voice
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.QType
import org.navgurukul.wordpower.ui.*
import java.io.File
import java.nio.file.Files

/**
 * Draws the main screens at a phone's, a tablet's and two laptops' sizes, into build/wide-shots to look at, and checks
 * that a wide window gets the side bar and a phone keeps its tab bar.
 */
@OptIn(ExperimentalComposeUiApi::class)
class WideTest {
    private object Silent : Voice {
        override val ready = true; override var slow = false
        override fun say(text: String) {}; override fun sayAll(lines: List<String>) {}; override fun stop() {}; override fun shutdown() {}
    }
    private val out = File("build/wide-shots").apply { mkdirs() }
    private val sizes = listOf(390 to 844, 600 to 960, 768 to 1024, 1024 to 768, 1280 to 720, 1440 to 900)

    private fun app() = AppViewModel(DesktopHost(Files.createTempDirectory("wp").toFile(), "1.2.5", Silent))

    /** A learner on level 2 who has finished a practice. */
    private fun learner() = app().apply {
        chooseLanguage(Language.HINDI)
        chooseLevel(2, fromSettings = false)
        if (engine == null) startSession()
        practise(this)
        goHome()
    }

    private fun practise(vm: AppViewModel, stopAt: (AppViewModel) -> Boolean = { false }) {
        repeat(400) {
            val q = vm.question ?: return
            if (vm.engine == null || stopAt(vm)) return
            if (q.type == null) vm.introDone() else { answer(vm); vm.next() }
        }
    }

    private fun answer(vm: AppViewModel) {
        val q = vm.question!!
        when (q.type) {
            QType.RECOG, QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.LISTEN_MCQ, QType.PICTURE_MCQ -> vm.choose(q.item.word)
            QType.TRUE_FALSE -> vm.answerTrueFalse(q.shown!!.word == q.item.word)
            QType.SPELL_TILES -> vm.submitSpelling(q.item.word)
            else -> vm.dontKnow()
        }
    }

    private fun tags(n: SemanticsNode): List<Pair<String, SemanticsNode>> =
        listOfNotNull(n.config.getOrNull(SemanticsProperties.TestTag)?.let { it to n }) + n.children.flatMap(::tags)

    /** Draws the app at each size and hands over what is on screen. */
    private fun draw(name: String, vm: AppViewModel, before: () -> Unit = {}, check: (Int, Map<String, SemanticsNode>) -> Unit = { _, _ -> }) {
        for ((w, h) in sizes) {
            before()
            val scene = ImageComposeScene(w, h, Density(1f)) { WordPowerTheme { App(vm) } }
            try {
                var image = scene.render(0)
                for (f in 1..45) image = scene.render(f * 33_000_000L)
                File(out, "$name-$w.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                check(w, scene.semanticsOwners.flatMap { tags(it.unmergedRootSemanticsNode) }.toMap())
            } finally { scene.close() }
        }
    }

    @Test fun theRoomFollowsTheWindow() {
        assertEquals(Room.PHONE, roomFor(390.dp, 844.dp))
        assertEquals("a phone on its side", Room.PHONE, roomFor(844.dp, 390.dp))
        assertEquals(Room.TABLET, roomFor(768.dp, 1024.dp))
        assertEquals(Room.LAPTOP, roomFor(1280.dp, 600.dp))
        assertEquals(1, columnsIn(200.dp, 300.dp, 10.dp))
        assertEquals(3, columnsIn(920.dp, 300.dp, 10.dp))
    }

    @Test fun tabsUseTheWidth() {
        val vm = learner()
        for (tab in Tab.entries) {
            vm.goHome(tab)
            draw("tab-${tab.name.lowercase()}", vm) { w, on ->
                val home = on.getValue("tab_home").boundsInRoot
                if (w < 600) assertTrue("tab bar at the foot", home.top > 700) else assertTrue("side bar on the left at $w", home.right < 240 && home.top < 200)
            }
        }
    }

    @Test fun otherPages() {
        val vm = learner()
        vm.openTopic(WordBank.groupsIn(2).first().first.slug); draw("topic", vm) { w, on -> assertEquals(w >= 600, "tab_home" in on) }
        vm.openSettings(); draw("settings", vm)
        vm.openLevels(fromSettings = true); draw("levels", vm)
        vm.openFeedback(); draw("feedback", vm)
        vm.openTour(); draw("tour", vm)
        vm.goHome(); draw("word", vm, before = { vm.wordToOpen = vm.state.recentWords().first() }) { w, on ->
            val sheet = on.getValue("word_dialog").boundsInRoot
            if (w >= 600) assertTrue("a card in the middle, not a full-width sheet", sheet.width < 620)
        }
    }

    @Test fun firstSteps() {
        val vm = app()
        draw("language", vm) { _, on -> assertFalse("no side bar before the app is set up", "tab_home" in on) }
        vm.chooseLanguage(Language.HINDI); draw("welcome", vm)
        vm.startLevelCheck(); draw("level-check", vm)
    }

    @Test fun practiceAndItsKeys() {
        val vm = app().apply { chooseLanguage(Language.HINDI); chooseLevel(2, fromSettings = false); if (engine == null) startSession() }
        draw("intro", vm) { _, on -> assertFalse("nothing beside a practice", "tab_home" in on) }
        practise(vm) { it.question?.type == QType.RECOG }
        assertEquals(QType.RECOG, vm.question?.type)
        draw("question", vm) { w, on ->
            val opts = on.filterKeys { it.startsWith("opt_") }.values.map { it.boundsInRoot.left }.distinct()
            assertEquals("choices in columns at $w", if (w < 600) 1 else 2, opts.size)
        }
        // The keys: a number answers, Enter goes on; each only once.
        val scene = ImageComposeScene(1280, 720, Density(1f)) { WordPowerTheme { App(vm) } }
        scene.render(0); scene.render(100_000_000)
        val q = vm.question
        assertFalse("Enter does nothing before the answer", LearnerKeys.press("Enter"))
        assertTrue(LearnerKeys.press("${q!!.options.indexOfFirst { it.word == q.item.word } + 1}"))
        assertTrue(vm.feedback!!.ok)
        scene.render(200_000_000); scene.render(300_000_000)
        assertFalse("a second number changes nothing", LearnerKeys.press("1"))
        scene.close()
        draw("answered", vm)
        practise(vm)
        draw("summary", vm)
    }
}
