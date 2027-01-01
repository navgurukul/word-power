package org.navgurukul.wordpower

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Grade
import org.navgurukul.wordpower.domain.Kind
import org.robolectric.annotation.Config

/** What Home offers the day after a perfect first lesson (issue 27), on the real screens under Robolectric. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DayTwoTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val vm get() = rule.activity.vm
    private var now = 1_800_000_000_000L

    @Before fun aPerfectFirstLesson() {
        rule.runOnUiThread {
            vm.clock = { now }
            vm.state.apply { language = Language.HINDI; tourSeen = true; placed = true; level = 1; reminderAsked = true }
            vm.startSession()
            var steps = 0
            while (vm.screen == Screen.Study && steps++ < 200) {
                val q = vm.question!!
                if (q.item.kind == Kind.INTRO) vm.introDone() else { vm.engine!!.grade(q.item.word, Grade.GOOD); vm.next() }
            }
            assertEquals(7, vm.state.cards.size)
            vm.goHome()
        }
        rule.waitForIdle()
        title("All done for today")
    }

    private fun title(text: String) { rule.onNodeWithTag("today_title", useUnmergedTree = true).assertTextEquals(text) }

    @Test fun homeOffersNewWordsWhenItIsOpenedTheNextMorning() {
        now += DAY_MS * 3 / 4
        rule.runOnUiThread { vm.goHome() }
        title("7 new words")
        rule.onNodeWithTag("start_practice", useUnmergedTree = true).assertExists()
    }

    @Test fun homeNoticesTheNewDayWhenTheAppIsBroughtBack() {
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        now += DAY_MS * 3 / 4
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        title("7 new words")
    }

    @Test fun homeNoticesMidnightWhileItIsOpen() {
        now += DAY_MS * 3 / 4
        rule.mainClock.advanceTimeBy(61_000)
        title("7 new words")
    }
}
