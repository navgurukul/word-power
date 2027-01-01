package org.navgurukul.wordpower

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.Card
import org.navgurukul.wordpower.domain.DAY_MS
import org.navgurukul.wordpower.domain.Kind
import org.navgurukul.wordpower.domain.QType
import java.io.File

/** Not a check: walks the app and saves Play Store screenshots. Run on its own with -e class. */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val notify: GrantPermissionRule = GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
    private val vm get() = rule.activity.vm

    private fun shot(name: String) {
        rule.waitForIdle()
        @Suppress("DEPRECATION") rule.activity.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS))
        Thread.sleep(1200); rule.waitForIdle()
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val dir = File(rule.activity.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun tap(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick(); rule.waitForIdle() }
    private fun tapNoScroll(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performClick(); rule.waitForIdle() }
    /** Picks the learner's first level. That opens their first session at once; End leaves it for Home. */
    private fun firstLevel(n: Int) { tap("level_$n"); assertTrue(vm.screen is Screen.Study); tapNoScroll("end") }

    /** The topic screens, for review: home with the level switcher and topics, a topic, and My words by topic. */
    /** Draws the app's own window, without the system UI service (which another tool on the device may hold). */
    private fun appShot(name: String) {
        rule.waitForIdle(); Thread.sleep(600); rule.waitForIdle()
        val img = rule.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        val dir = File(rule.activity.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun takeTopicScreenshots() {
        rule.runOnUiThread { vm.wipeAll() }
        tap("lang_en"); tapNoScroll("lang_continue")
        tapNoScroll("choose_level"); firstLevel(2)
        rule.runOnUiThread {
            val now = vm.now()
            // A few days in: some words learned in several topics of level 2
            WordBank.inLevel(2).groupBy { it.group }.values.flatMap { it.take(4) }.take(36).forEachIndexed { i, w ->
                val s = listOf(0.6, 2.0, 6.0, 15.0, 40.0)[i % 5]
                vm.state.cards[w.word] = Card(s, 5.0, now + ((i % 7) + 1) * DAY_MS / 2, 3, 0, now - (s * DAY_MS).toLong())
            }
            vm.state.reminderAsked = true; vm.state.tourSeen = true
            vm.setNewPerDay(7)
        }
        appShot("topics_01_home")
        rule.onNodeWithTag("topic_work", useUnmergedTree = true).performScrollTo(); rule.waitForIdle()
        appShot("topics_02_home_topics")
        tap("topic_feelings")
        appShot("topics_03_topic_feelings")
        rule.runOnUiThread { vm.goHome() }; rule.waitForIdle()
        rule.runOnUiThread { vm.openFeedback() }; rule.waitForIdle()
        appShot("topics_08_feedback")
        rule.runOnUiThread { vm.goHome() }; rule.waitForIdle()
        rule.onNodeWithTag("tab_words", useUnmergedTree = true).performClick(); rule.waitForIdle()
        appShot("topics_04_my_words")
        rule.runOnUiThread { vm.openLevels(fromSettings = false) }; rule.waitForIdle()
        appShot("topics_05_level_switch")
        tap("level_3")
        appShot("topics_06_home_level3")
    }

    @Test fun takeStoreScreenshots() {
        rule.runOnUiThread { vm.wipeAll() }
        shot("01_language")
        tap("lang_hi"); tapNoScroll("lang_continue")
        // the level test, a few questions in: the learner knew the first words
        tapNoScroll("level_check")
        var k = 0
        while (vm.screen == Screen.LevelCheck && vm.placement!!.asked < 2 && k++ < 10) tap("opt_${vm.placement!!.current!!.word}")
        shot("15_level_test")
        rule.runOnUiThread { vm.quitLevelCheck() }; rule.waitForIdle()
        tapNoScroll("choose_level"); firstLevel(1)

        // a learner a couple of weeks in: 48 words (this session crosses the 50-word badge) at various strengths, some due today
        rule.runOnUiThread {
            val now = vm.now()
            WordBank.all.take(48).forEachIndexed { i, w ->
                val s = listOf(0.6, 2.0, 6.0, 15.0, 40.0)[i % 5]
                val due = if (i % 6 == 0) now - 1000 else now + ((i % 7) + 1) * DAY_MS / 2
                vm.state.cards[w.word] = Card(s, 5.0, due, 3, 0, now - (s * DAY_MS).toLong())
            }
            vm.state.streak = 12; vm.state.bestStreak = 15; vm.state.streakLast = org.navgurukul.wordpower.domain.Days.key(now - DAY_MS)
            vm.state.reminderAsked = true
            for (d in 1..30) if (d % 5 != 2) vm.state.history[org.navgurukul.wordpower.domain.Days.key(now - d * DAY_MS)] = 6 + (d * 7) % 30
            vm.setNewPerDay(5)
        }
        shot("04_home")

        tap("start_practice")
        // move to a new-word introduction and a Hindi "choose the meaning" question
        var gotIntro = false; var gotRecog = false; var gotFeedback = false; var gotTiles = false; var n = 0
        while (vm.screen == Screen.Study && n++ < 120 && !(gotIntro && gotRecog && gotFeedback && gotTiles && File(rule.activity.getExternalFilesDir(null), "shots/08_fill_gap.png").exists())) {
            val q = vm.question!!
            val w = q.item.word
            when {
                q.type == null -> { if (!gotIntro) { shot("06_intro"); gotIntro = true }; tap("got_it") }
                q.type == QType.RECOG && !gotRecog -> {
                    shot("05_choose_meaning_hindi"); gotRecog = true
                    tap("opt_$w"); shot("07_correct_feedback"); gotFeedback = true; tapNoScroll("next")
                }
                q.type in setOf(QType.RECOG, QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.LISTEN_MCQ, QType.PICTURE_MCQ) -> { tap("opt_$w"); tapNoScroll("next") }
                q.type == QType.TRUE_FALSE -> { tap(if (q.shown!!.word == w) "tf_yes" else "tf_no"); tapNoScroll("next") }
                q.type == QType.SPELL_TILES -> {
                    val free = q.tiles.indices.toMutableList()
                    w.forEachIndexed { i, ch ->
                        if (!gotTiles && i == (w.length + 1) / 2) { shot("16_letter_tiles"); gotTiles = true }
                        free.firstOrNull { q.tiles[it] == ch }?.let { free.remove(it); tap("tile_$it") }
                    }
                    tap("check"); tapNoScroll("next")
                }
                q.type == QType.SPEAK -> { tap("cant_speak"); rule.onNodeWithTag("answer_input").performTextInput(w); tap("check"); tapNoScroll("next") }
                q.type == QType.CLOZE_TYPE -> {
                    if (!File(rule.activity.getExternalFilesDir(null), "shots/08_fill_gap.png").exists()) shot("08_fill_gap")
                    rule.onNodeWithTag("answer_input").performTextInput(q.example!!.form); tap("check"); tapNoScroll("next")
                }
                q.type == QType.USE_IT -> { rule.onNodeWithTag("answer_input").performTextInput("I want to ${w} every day"); tap("check"); tapNoScroll("next") }
                else -> { rule.onNodeWithTag("answer_input").performTextInput(w); tap("check"); tapNoScroll("next") }
            }
        }
        rule.runOnUiThread { if (vm.screen == Screen.Study) vm.endSession() }
        shot("09_summary")
        tap("summary_home")
        rule.onNodeWithTag("tile_ella").performScrollTo(); rule.waitForIdle()
        shot("10_speak_with_ella")
        rule.onNodeWithTag("tab_words", useUnmergedTree = true).performClick(); rule.waitForIdle()
        shot("11_my_words")
        rule.onNodeWithTag("tab_progress", useUnmergedTree = true).performClick(); rule.waitForIdle()
        shot("12_progress")
        rule.onNodeWithTag("invite_card", useUnmergedTree = true).performScrollTo(); rule.waitForIdle()
        shot("13_badges_invite")
        tap("badge_7_7")
        shot("14_badge_dialog")
        // the picture cards that go out with a share
        val dir = File(rule.activity.getExternalFilesDir(null), "shots")
        val G = org.navgurukul.wordpower.domain.Growth
        val cards = mapOf(
            "card_badge" to G.badge(org.navgurukul.wordpower.domain.Milestones.of(vm.state).first { it.goal == 50 }, vm.state.cards.size),
            "card_streak" to G.streak(12, vm.state.cards.size),
            "card_session" to G.session(5, 7, 92, 12),
            "card_word" to G.word("borrow", "उधार लेना", "Can I borrow your pen for a minute?"),
        )
        cards.forEach { (name, sh) -> File(dir, "$name.png").outputStream().use { Sharer.render(rule.activity, sh).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
