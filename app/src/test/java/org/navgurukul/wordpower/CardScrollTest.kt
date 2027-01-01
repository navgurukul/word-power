package org.navgurukul.wordpower

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.domain.QType
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A lesson on small phones (issue 28): every card opens at its top, and after an answer both the outcome and
 * Continue are on the screen without scrolling. The real screens, under Robolectric.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CardScrollTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun phone320x533() = lesson(320, 533, 1f)
    @Test fun phone320x533BigText() = lesson(320, 533, 1.3f)
    @Test fun phone360x640() = lesson(360, 640, 1f)
    @Test fun phone360x640BigText() = lesson(360, 640, 1.3f)
    @Test fun phone360x800() = lesson(360, 800, 1f)
    @Test fun phone360x800BigText() = lesson(360, 800, 1.3f)

    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun scrolled() = rule.onNode(hasScrollAction() and hasAnyDescendant(hasTestTag("qcard")), useUnmergedTree = true)
        .fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun lesson(w: Int, h: Int, text: Float) {
        RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-hdpi")
        RuntimeEnvironment.setFontScale(text)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var vm: AppViewModel
            scenario.onActivity {
                vm = it.vm
                vm.state.apply { language = Language.HINDI; tourSeen = true; placed = true; level = 1 }
                vm.startSession()
            }
            var answers = 0; var cards = 0
            while (vm.screen == Screen.Study && cards++ < 60) {
                rule.waitForIdle()
                val q = vm.question!!
                assertEquals("card $cards (${q.type}) opens at its top", 0f, scrolled(), 0f)
                if (q.type == null) { node("got_it").performScrollTo().performClick(); continue }
                if (q.options.isNotEmpty()) {
                    // The last option that fits the case, so the card has been scrolled down before it is answered.
                    val pick = if (answers % 3 == 2) q.options.last { it.word != q.item.word }.word else q.item.word
                    node("opt_$pick").performScrollTo().performClick()
                } else rule.runOnUiThread { if (q.type == QType.TRUE_FALSE) vm.answerTrueFalse(true) else vm.dontKnow() }
                rule.waitForIdle()
                answers++
                node(if (vm.feedback!!.ok) "fb_ok" else "fb_wrong").assertIsDisplayed()
                node("next").assertIsDisplayed().performClick()
            }
            assertTrue("the lesson ran to its end", vm.screen is Screen.Done)
            assertTrue("$answers answers", answers >= 14)
        }
    }
}
