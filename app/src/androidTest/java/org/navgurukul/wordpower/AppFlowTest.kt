package org.navgurukul.wordpower

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.rule.GrantPermissionRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.navgurukul.wordpower.data.Example
import org.navgurukul.wordpower.data.Language
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.Kind
import org.navgurukul.wordpower.domain.QType

/** Drives the real app on a device or emulator, the way a learner would. */
@RunWith(AndroidJUnit4::class)
class AppFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @get:Rule val notify: GrantPermissionRule = GrantPermissionRule.grant(android.Manifest.permission.POST_NOTIFICATIONS)
    private val vm get() = rule.activity.vm

    @Before fun fresh() {
        rule.runOnUiThread { vm.wipeAll() }
        rule.waitForIdle()
    }

    private fun tap(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().performClick(); rule.waitForIdle() }
    private fun tapNoScroll(tag: String) { rule.onNodeWithTag(tag, useUnmergedTree = true).performClick(); rule.waitForIdle() }
    /** Picks the learner's first level. That opens their first session at once; End leaves it for Home. */
    private fun firstLevel(n: Int) { tap("level_$n"); assertTrue(vm.screen is Screen.Study); tapNoScroll("end") }
    private fun exists(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** A new learner's first screen is the list of languages itself (it says hello too): nothing to tap past. */
    private fun hello() = rule.onNodeWithTag("hello").assertIsDisplayed()
    private fun chooseHindi() { hello(); tap("lang_hi"); tapNoScroll("lang_continue") }

    /** Answers whatever question is on screen, correctly unless [wrong]. */
    private fun answerCurrent(wrong: Boolean = false) {
        val q = vm.question!!
        val w = WordBank[q.item.word]
        when (q.type) {
            null -> { tap("got_it"); return }
            QType.RECOG, QType.PRODUCE_MCQ, QType.CLOZE_MCQ, QType.LISTEN_MCQ, QType.PICTURE_MCQ -> {
                val pick = if (wrong) q.options.first { it.word != w.word }.word else w.word
                tap("opt_$pick")
            }
            QType.TRUE_FALSE -> {
                val truth = q.shown!!.word == w.word
                tap(if (truth != wrong) "tf_yes" else "tf_no")
            }
            QType.SPELL_TILES -> {
                val target = if (wrong) w.word.reversed().let { if (it == w.word) it + "x" else it } else w.word
                val free = q.tiles.indices.toMutableList()
                for (ch in target) {
                    val i = free.firstOrNull { q.tiles[it] == ch } ?: break
                    free.remove(i); tap("tile_$i")
                }
                tap("check")
            }
            QType.SPEAK -> { // no microphone in tests: the learner switches to typing
                tap("cant_speak")
                rule.onNodeWithTag("answer_input").performTextInput(if (wrong) "zzzz" else w.word)
                tap("check")
            }
            QType.USE_IT -> {
                rule.onNodeWithTag("answer_input").performTextInput(if (wrong) "no idea" else "Every day I try to ${w.word} something new")
                if (wrong) { tap("idk") } else tap("check")
            }
            else -> {
                val answer = if (q.type == QType.CLOZE_TYPE) q.example!!.form else w.word
                rule.onNodeWithTag("answer_input").performTextInput(if (wrong) "zzzz" else answer)
                tap("check")
            }
        }
        rule.onNodeWithTag(if (wrong) "fb_wrong" else "fb_ok", useUnmergedTree = true).assertExists()
        tapNoScroll("next")
    }

    private fun playSessionToEnd(maxSteps: Int = 200) {
        var n = 0
        while (vm.screen == Screen.Study && n++ < maxSteps) answerCurrent()
        assertTrue("session did not finish", vm.screen is Screen.Done)
    }

    @Test fun aNewLearnerIsGreetedAndAskedTheirLanguageOnOneScreen() {
        rule.onNodeWithText("English words that stay with you").assertIsDisplayed()
        rule.onNodeWithText("Which language do you think in?").assertIsDisplayed()
        rule.onNodeWithText("Start", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun languageScreenOffersHindiAndMarksOthersComingSoon() {
        hello()
        rule.onNodeWithText("Which language do you think in?").assertIsDisplayed()
        rule.onNodeWithText("हिंदी").assertIsDisplayed()
        rule.onNodeWithText("मराठी").assertExists(); rule.onNodeWithText("ગુજરાતી").assertExists()
        rule.onAllNodesWithText("Coming soon").assertCountEquals(Language.entries.count { !it.available })
        tap("lang_ta") // disabled: nothing happens
        tap("lang_hi"); tapNoScroll("lang_continue")
        assertEquals(Language.HINDI, vm.language)
        rule.onNodeWithText("Let's find your level").assertIsDisplayed()
    }

    @Test fun englishIsPickedByDefaultAndHinglishIsOffered() {
        hello()
        rule.onNodeWithText("Hinglish").assertExists()
        tapNoScroll("lang_continue")
        assertEquals(Language.ENGLISH, vm.language)
    }

    @Test fun hinglishLearnersSeeHindiInEnglishLetters() {
        hello(); tap("lang_hinglish"); tapNoScroll("lang_continue")
        assertEquals(Language.HINGLISH, vm.language)
        tapNoScroll("choose_level"); firstLevel(1); tap("start_practice")
        val w = WordBank[vm.question!!.item.word]
        rule.onNodeWithText("Hinglish: " + w.meanings.getValue(Language.HINGLISH), useUnmergedTree = true).assertExists()
    }

    @Test fun firstRunGoesFromTheLanguageStraightToTheLevelStep() {
        hello(); tap("lang_hi"); tapNoScroll("lang_continue")
        assertTrue(vm.state.tourSeen)
        rule.onNodeWithText("Let's find your level").assertIsDisplayed()
        // it does not come back after a restart
        rule.activityRule.scenario.recreate(); rule.waitForIdle()
        assertEquals(Screen.Welcome, vm.screen)
    }

    @Test fun infoButtonReopensTheTourAndClosesBackToHome() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tapNoScroll("open_tour")
        rule.onNodeWithTag("tour_page_0").assertIsDisplayed()
        rule.onNodeWithContentDescription("Help, need and make stand out from a pile of word cards").assertIsDisplayed()
        rule.onNodeWithTag("tour").performTouchInput { swipeLeft() }; rule.waitForIdle()
        rule.onNodeWithContentDescription("The word grow with audio, its meaning, and the example Plants grow").assertIsDisplayed()
        tapNoScroll("tour_skip")
        rule.onNodeWithTag("today_title").assertIsDisplayed()
    }

    @Test fun levelTestClimbsWhileTheLearnerKnowsTheWordsAndShowsHindiMeanings() {
        chooseHindi()
        tapNoScroll("level_check")
        var n = 0
        while (vm.screen == Screen.LevelCheck && n++ < 30) {
            val w = vm.placement!!.current!!
            vm.placementOptions.forEach { o -> rule.onNodeWithText(o.meanings.getValue(Language.HINDI), useUnmergedTree = true).assertExists() }
            // A learner who knows levels 1 and 2.
            if (w.level <= 2) tap("opt_${w.word}") else tap("opt_idk")
        }
        // The first time, the result is a line on the first card of the first session, which opens at once.
        assertTrue(vm.screen is Screen.Study)
        rule.onNodeWithTag("level_note", useUnmergedTree = true).assertTextContains("Level 3 · Everyday", substring = true)
        assertEquals(3, vm.state.level)
        assertEquals(3, WordBank[vm.question!!.item.word].level)
    }

    @Test fun theLevelSwitcherChangesWhatTheWholeAppShows() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(2)
        assertEquals(2, vm.state.level)
        // Home shows level 2's topics only
        rule.onNodeWithText("Level 2 · Basic", useUnmergedTree = true).assertExists()
        WordBank.groupsIn(2).forEach { (g, _) -> assertTrue(g.slug, exists("topic_${g.slug}")) }
        tap("level_switcher"); tap("level_3")
        assertEquals(3, vm.state.level); assertEquals(Screen.Main, vm.screen)
        rule.onNodeWithText("Level 3 · Everyday", useUnmergedTree = true).assertExists()
        WordBank.groupsIn(3).forEach { (g, _) -> assertTrue(g.slug, exists("topic_${g.slug}")) }
        // Settings opens the same level list and comes back to Settings
        tapNoScroll("open_settings")
        tap("settings_level"); tap("level_5")
        assertEquals(5, vm.state.level); assertEquals(Screen.Settings, vm.screen)
    }

    @Test fun settingsOpenSendFeedbackAndBackAgain() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tapNoScroll("open_settings"); tap("settings_feedback")
        assertEquals(Screen.Feedback, vm.screen)
        rule.onNodeWithTag("feedback_send").assertIsNotEnabled() // nothing to send yet
        rule.onNodeWithText("Wrong word").performClick()
        rule.onNodeWithTag("feedback_message").performTextInput("The meaning of 'brave' looks wrong")
        rule.onNodeWithTag("feedback_send").assertIsEnabled()
        tapNoScroll("feedback_back")
        assertEquals(Screen.Settings, vm.screen)
    }

    @Test fun aTopicTeachesItsOwnWords() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tap("topic_food")
        assertEquals(Screen.Topic("food"), vm.screen)
        rule.onNodeWithTag("topic_title", useUnmergedTree = true).assertTextEquals("Food & cooking")
        tap("topic_practise")
        assertTrue(vm.screen is Screen.Study)
        val w = WordBank[vm.question!!.item.word]
        assertEquals("food", w.group); assertEquals(1, w.level)
    }

    @Test fun marathiAndGujaratiLearnersSeeTheirOwnMeanings() {
        for ((tag, lang) in listOf("lang_mr" to Language.MARATHI, "lang_gu" to Language.GUJARATI)) {
            rule.runOnUiThread { vm.wipeAll() }; rule.waitForIdle()
            hello(); tap(tag); tapNoScroll("lang_continue")
            tapNoScroll("choose_level"); firstLevel(1); tap("start_practice")
            val w = WordBank[vm.question!!.item.word]
            rule.onNodeWithText(lang.nativeName + ": " + w.meanings.getValue(lang), useUnmergedTree = true).assertExists()
        }
    }

    @Test fun firstSessionTeachesWordsWithHindiRecognitionAndAudioButtons() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tap("start_practice")
        var sawRecog = false; var sawIntro = false
        var n = 0
        while (vm.screen == Screen.Study && n++ < 100) {
            val q = vm.question!!
            if (q.type == null) {
                sawIntro = true
                // intro shows Hindi meaning and a play button on both sentences
                rule.onNodeWithTag("native_meaning", useUnmergedTree = true).assertExists()
                tap("intro_sentence_0"); tap("intro_sentence_1")
            }
            if (q.type == QType.RECOG) {
                sawRecog = true
                rule.onNodeWithText("Meanings in Hindi").assertExists()
                q.options.forEach { o -> rule.onNodeWithText(o.meanings.getValue(Language.HINDI), useUnmergedTree = true).assertExists() }
            }
            answerCurrent()
        }
        assertTrue(sawIntro); assertTrue(sawRecog)
        rule.onNodeWithTag("summary_title").assertIsDisplayed()
        assertEquals(7, vm.state.cards.size)
        tap("summary_home")
        rule.onNodeWithTag("today_title").assertTextContains("All done for today")
    }

    @Test fun wrongAnswerShowsFeedbackAndWordReturns() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        vm.setNewPerDay(3)
        tap("start_practice")
        while (vm.question!!.type == null) answerCurrent()
        val missed = vm.question!!.item.word
        answerCurrent(wrong = true)
        assertTrue("missed word should be queued again", vm.engine!!.queue.any { it.word == missed } || vm.question!!.item.word == missed)
        playSessionToEnd()
        assertNotNull(vm.state.cards[missed])
    }

    @Test fun iAlreadyKnowThisSkipsTheLesson() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice")
        val w = WordBank[vm.question!!.item.word]
        assertEquals(Kind.INTRO, vm.question!!.item.kind)
        tap("know_it")
        rule.onNodeWithTag("gap_sentence", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("answer_input").performTextInput(Example.parse(w.examples[1]).form)
        tap("check")
        rule.onNodeWithTag("know_result", useUnmergedTree = true).assertTextContains("You know it", substring = true)
        tap("know_sentence") // the sentence has audio here too
        tapNoScroll("next")
        assertTrue(vm.state.cards[w.word]!!.known)
        assertTrue(vm.engine!!.queue.none { it.word == w.word })
    }

    @Test fun typedQuestionsAcceptAnswersAndHints() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        // Make a few harder words due and strong enough for typed questions. At this strength a level-4 word gets
        // fill-the-gap or missing-letters typing, and two questions in a row never have the same type.
        rule.runOnUiThread {
            WordBank.inLevel(4).take(4).forEach { w ->
                vm.state.cards[w.word] = org.navgurukul.wordpower.domain.Card(2.0, 5.0, vm.now() - 1, 2, 0, vm.now() - 2 * 86_400_000L)
            }
            vm.setNewPerDay(3)
        }
        tap("start_practice")
        var typed = false; var n = 0
        while (vm.screen == Screen.Study && n++ < 50) {
            val q = vm.question!!
            if (q.type == QType.CLOZE_TYPE) {
                typed = true
                tap("gap_audio")
                tap("hint"); rule.onNodeWithTag("hint_text", useUnmergedTree = true).assertExists()
            }
            answerCurrent()
        }
        assertTrue("expected a fill-the-gap typing question", typed)
    }

    @Test fun tabsAndWordDetailsWork() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        tapNoScroll("tab_words")
        val learned = vm.state.cards.keys.first()
        rule.onNodeWithTag("words_list").performScrollToNode(hasTestTag("word_$learned"))
        tapNoScroll("word_$learned")
        rule.onNodeWithTag("word_dialog").assertIsDisplayed()
        rule.onNodeWithTag("dialog_sentence_0", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("dialog_sentence_1", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("dialog_ella", useUnmergedTree = true).assertExists()
        tapNoScroll("dialog_close")
        tapNoScroll("tab_progress")
        rule.onNode(hasAnyAncestor(hasTestTag("p_learned")) and hasText("7"), useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("calendar_summary", useUnmergedTree = true).assertTextContains("1 day of practice", substring = true)
        rule.onNodeWithContentDescription("First word: earned").assertExists()
        tapNoScroll("tab_home")
        rule.onNodeWithTag("today_title").assertIsDisplayed()
    }

    @Test fun progressSurvivesActivityRecreation() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        val before = vm.state.cards.keys.toSet()
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        assertEquals(before, vm.state.cards.keys.toSet())
        // and the saved copy on disk matches too
        val saved = org.navgurukul.wordpower.domain.Codec.decode(
            rule.activity.getSharedPreferences("wordpower", 0).getString("state", null))
        assertEquals(before, saved.cards.keys.toSet())
        assertEquals(Language.HINDI, saved.language)
    }

    @Test fun settingsChangeNewWordsLanguageAndSound() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tapNoScroll("open_settings")
        tap("npd_0")
        assertEquals(3, vm.state.newPerDay)
        tap("toggle_autoplay"); assertFalse(vm.state.autoPlay)
        tap("toggle_slow"); assertTrue(vm.state.slowSpeech)
        tap("change_lang")
        rule.onNodeWithText("Which language do you think in?").assertIsDisplayed()
        tapNoScroll("lang_continue")
        assertEquals(Screen.Settings, vm.screen) // back where they came from
        tapNoScroll("settings_back")
        rule.onNodeWithTag("today_title").assertTextContains("3 new words")
        // settings are saved
        val saved = org.navgurukul.wordpower.domain.Codec.decode(rule.activity.getSharedPreferences("wordpower", 0).getString("state", null))
        assertFalse(saved.autoPlay); assertTrue(saved.slowSpeech); assertEquals(3, saved.newPerDay)
    }

    @Test fun startOverFromSettingsClearsProgress() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        tapNoScroll("open_settings")
        tap("start_over"); tapNoScroll("confirm_start_over")
        assertTrue(vm.state.cards.isEmpty())
        assertEquals(Screen.Welcome, vm.screen)
    }

    @Test fun myWordsShowsOnlyLearnedWordsWithFiltersAndSearch() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        tapNoScroll("tab_words")
        rule.onNodeWithTag("words_start", useUnmergedTree = true).assertExists() // empty state, no locked tiles
        assertTrue(rule.onAllNodes(hasTestTagPrefix("word_")).fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread {
            val now = vm.now()
            WordBank.all.take(12).forEachIndexed { i, w ->
                vm.state.cards[w.word] = org.navgurukul.wordpower.domain.Card(if (i < 3) 40.0 else 2.0, if (i == 5) 8.0 else 5.0, if (i % 4 == 0) now - 1 else now + 86_400_000L, 2, if (i == 6) 1 else 0, now)
            }
            vm.setNewPerDay(vm.state.newPerDay) // save and redraw
        }
        rule.waitForIdle()
        rule.onNodeWithTag("words_count", useUnmergedTree = true).assertTextContains("12 learned", substring = true)
        val unlearned = WordBank.all[20].word
        assertTrue(rule.onAllNodesWithTag("word_$unlearned").fetchSemanticsNodes().isEmpty())
        rule.onNodeWithTag("words_list").performScrollToNode(hasTestTag("still_to_discover"))
        rule.onNodeWithText("${WordBank.inLevel(1).size - 12} words still to discover", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("words_list").performScrollToIndex(0)
        tap("filter_tricky")
        assertEquals(2, rule.onAllNodes(hasTestTagPrefix("word_")).fetchSemanticsNodes().size)
        tap("filter_mastered")
        assertEquals(3, rule.onAllNodes(hasTestTagPrefix("word_")).fetchSemanticsNodes().size)
        tap("filter_due")
        rule.onNodeWithTag("practise_filter", useUnmergedTree = true).assertExists()
        tap("filter_all")
        val target = WordBank.all[7]
        rule.onNodeWithTag("word_search").performTextInput(target.meanings.getValue(Language.HINDI))
        rule.waitForIdle()
        rule.onNodeWithTag("word_${target.word}", useUnmergedTree = true).assertExists()
        tap("filter_due")
        rule.onNodeWithTag("word_search").performTextClearance()
        tapNoScroll("practise_filter")
        assertEquals(Screen.Study, vm.screen)
        assertTrue(vm.engine!!.queue.all { it.kind == Kind.REV })
    }

    @Test fun trickyWordsTileStartsAFocusedReview() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        rule.onNodeWithTag("tile_tricky").performScrollTo().assertIsNotEnabled()
        rule.runOnUiThread {
            val now = vm.now()
            vm.state.cards[WordBank.all[0].word] = org.navgurukul.wordpower.domain.Card(2.0, 7.0, now + 86_400_000L, 3, 2, now)
            vm.setNewPerDay(vm.state.newPerDay)
        }
        tap("tile_tricky")
        assertEquals(Screen.Study, vm.screen)
        assertEquals(WordBank.all[0].word, vm.question!!.item.word)
        playSessionToEnd()
        assertTrue(vm.state.newDone == 0)
    }

    @Test fun homeShowsWeekWordOfTheDayAndRemindersAreOnByDefault() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        rule.onNodeWithTag("streak", useUnmergedTree = true).assertTextEquals("1")
        rule.onNodeWithTag("word_of_day").performScrollTo().assertIsDisplayed()
        tap("wotd_audio")
        rule.waitForIdle()
        assertTrue(vm.state.reminderOn); assertTrue(vm.state.reminderAsked); assertEquals(19, vm.state.reminderHour)
        rule.onNodeWithTag("tile_ella").performScrollTo().assertIsDisplayed()
    }

    @Test fun summaryOffersToPractiseMissedWords() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); vm.setNewPerDay(3); tap("start_practice")
        while (vm.question!!.type == null) answerCurrent()
        val missed = vm.question!!.item.word
        answerCurrent(wrong = true)
        playSessionToEnd()
        rule.onNodeWithTag("summary_ella", useUnmergedTree = true).assertExists()
        tap("practise_missed")
        assertEquals(Screen.Study, vm.screen)
        assertEquals(missed, vm.question!!.item.word)
    }

    @Test fun endingASessionEarlyKeepsProgress() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice")
        var n = 0
        while (vm.engine!!.answered < 3 && n++ < 30) answerCurrent()
        tapNoScroll("end")
        rule.onNodeWithTag("summary_title").assertIsDisplayed()
    }

    @Test fun firstSessionEarnsAShareableBadgeAndCountsTheSession() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); vm.setNewPerDay(3); tap("start_practice"); playSessionToEnd()
        rule.onNodeWithTag("new_badges", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("First word", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("share_badge", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("share_session", useUnmergedTree = true).assertExists()
        assertEquals(1, vm.state.sessionsDone)
        tap("summary_home"); tapNoScroll("tab_progress")
        tap("badge_1_F")
        rule.onNodeWithTag("dialog_share_badge", useUnmergedTree = true).assertExists()
        tapNoScroll("badge_close")
        rule.onNodeWithTag("invite_friends", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun rateCardShowsOnHomeAfterAFewOpensAndPractices() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); vm.setNewPerDay(3)
        rule.onNodeWithTag("rate_card", useUnmergedTree = true).assertDoesNotExist()
        rule.runOnUiThread { vm.state.opens = 3; vm.state.sessionsDone = 1 }
        tap("start_practice"); playSessionToEnd()      // the second practice
        tap("summary_home")
        rule.onNodeWithTag("rate_card", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        tap("rate_later")
        rule.onNodeWithTag("rate_card", useUnmergedTree = true).assertDoesNotExist()
        assertEquals(1, vm.state.rateNotNow); assertEquals(8, vm.state.rateNextAt)
    }

    @Test fun shareCardRendersToASharableFile() {
        val ctx = rule.activity
        val uri = Sharer.saveCard(ctx, org.navgurukul.wordpower.domain.Growth.streak(7, 42))
        assertEquals("content", uri.scheme)
        ctx.contentResolver.openInputStream(uri)!!.use { val b = android.graphics.BitmapFactory.decodeStream(it); assertEquals(Sharer.W, b.width); assertEquals(Sharer.H, b.height) }
    }

    @Test fun settingsOfferInviteAndRate() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); tapNoScroll("end")
        rule.runOnUiThread { vm.openSettings() }; rule.waitForIdle()
        rule.onNodeWithTag("settings_invite", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_rate", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    @Test fun aSavedWordShowsUnderSavedAndCanBePractised() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        val learned = vm.state.cards.keys.first()
        val notYet = WordBank.inLevel(3).first().word
        tapNoScroll("tab_words")
        rule.onNodeWithTag("words_list").performScrollToNode(hasTestTag("word_$learned"))
        tapNoScroll("word_$learned")
        tap("dialog_save")
        assertTrue(vm.isSaved(learned))
        rule.onNodeWithText("Saved · tap to remove", useUnmergedTree = true).assertExists()
        tap("dialog_close")
        rule.runOnUiThread { vm.toggleSaved(notYet) } // a word from another level, not learned yet
        rule.waitForIdle()
        rule.onNodeWithTag("words_list").performScrollToIndex(0)
        tap("filter_saved")
        assertEquals(2, rule.onAllNodes(hasTestTagPrefix("word_")).fetchSemanticsNodes().size)
        rule.onNodeWithTag("practise_filter").assertTextEquals("Practise this word")
        // Saved words outlive the activity.
        rule.activityRule.scenario.recreate(); rule.waitForIdle()
        assertEquals(listOf(learned, notYet), vm.state.saved.toList())
        tapNoScroll("tab_words"); tap("filter_saved")
        tapNoScroll("practise_filter")
        assertEquals(Screen.Study, vm.screen)
        assertEquals(listOf(learned), (vm.engine!!.queue.map { it.word } + vm.question!!.item.word).distinct())
    }

    @Test fun speedRoundScoresAgainstTheClockAndKeepsTheBest() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1)
        rule.onNodeWithTag("tile_speed").performScrollTo().assertIsNotEnabled()
        var fake = vm.now()
        rule.runOnUiThread {
            vm.clock = { fake }
            WordBank.inLevel(1).take(10).forEach { vm.state.cards[it.word] = org.navgurukul.wordpower.domain.Scheduler.graduate(0, false, fake) }
            vm.setNewPerDay(vm.state.newPerDay)
        }
        rule.waitForIdle()
        tap("tile_speed")
        assertEquals(Screen.Speed, vm.screen)
        val first = vm.speed!!.current
        tapNoScroll("speed_opt_$first")
        rule.waitUntil(5_000) { vm.speed?.chosen == null }
        val second = vm.speed!!.current
        val wrong = vm.speed!!.options.first { it.word != second }.word
        tapNoScroll("speed_opt_$wrong")
        rule.onNode(hasAnyAncestor(hasTestTag("state_chip")) and hasText("score 1", substring = true), useUnmergedTree = true).assertExists()
        rule.waitUntil(5_000) { vm.speed?.chosen == null }
        fake += 61_000 // time is up
        rule.waitUntil(5_000) { vm.screen is Screen.SpeedDone }
        rule.onNodeWithTag("speed_score", useUnmergedTree = true).assertTextEquals("1")
        rule.onNodeWithTag("speed_best", useUnmergedTree = true).assertTextEquals("New best score!")
        rule.onNodeWithTag("speed_missed_$second", useUnmergedTree = true).assertExists()
        assertEquals(1, vm.state.speedBest)
        assertEquals(1, vm.state.streak)
        tap("speed_home")
        rule.onNodeWithTag("tile_speed").performScrollTo()
        rule.onNode(hasAnyAncestor(hasTestTag("tile_speed")) and hasText("your best is 1", substring = true), useUnmergedTree = true).assertExists()
    }

    @Test fun theWidgetShowsTodaysWordAndOpensIt() {
        chooseHindi(); tapNoScroll("choose_level"); firstLevel(1); tap("start_practice"); playSessionToEnd(); tap("summary_home")
        val ctx = rule.activity
        val today = vm.state.wordOfTheDay(vm.today())!!
        rule.runOnUiThread { vm.refreshWidget() }
        val root = android.widget.FrameLayout(ctx)
        val shown = WordWidget.views(ctx).apply(ctx, root)
        val word = shown.findViewById<android.widget.TextView>(R.id.widget_word).text.toString()
        val meaning = shown.findViewById<android.widget.TextView>(R.id.widget_meaning).text.toString()
        assertEquals(today, word)
        assertTrue(meaning.contains(WordBank[today].meanings.getValue(Language.HINDI)))
        // A tap on the widget opens the word's sheet in the app.
        rule.runOnUiThread { vm.openWordFromOutside(today, "widget") }
        rule.waitForIdle()
        rule.onNodeWithTag("word_dialog").assertIsDisplayed()
        rule.onNodeWithTag("word_title", useUnmergedTree = true).assertTextEquals(today)
    }

    private fun hasTestTagPrefix(prefix: String) = SemanticsMatcher("tag starts with $prefix") {
        val t: String? = it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }
        t != null && t.startsWith(prefix) && t != "word_search" && t != "word_dialog" && t != "word_of_day" && t != "word_title"
    }
}
