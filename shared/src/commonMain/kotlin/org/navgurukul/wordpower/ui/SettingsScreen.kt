package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel
import org.navgurukul.wordpower.NAVGURUKUL_VOICE_CODE
import org.navgurukul.wordpower.data.WordBank
import org.navgurukul.wordpower.domain.Growth

private val NEW_PER_DAY = listOf(3, 5, 7, 10, 15)
private val HOURS = listOf(7, 9, 13, 17, 19, 21)
private fun hourText(h: Int) = when { h == 0 -> "12 AM"; h < 12 -> "$h AM"; h == 12 -> "12 PM"; else -> "${h - 12} PM" }
/** The voices Settings offers, by the name a learner knows them by: ours, then the phone's in three accents. */
private val ACCENT_NAMES = mapOf(
    NAVGURUKUL_VOICE_CODE to "NavGurukul voice", "en-IN" to "Indian", "en-US" to "American", "en-GB" to "British",
)
private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** A hairline between rows in a card. */
@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().height(1.5.dp).background(Ella.hairline))

/** A row that opens something: its name and value on the left, a chevron on the right. */
@Composable
private fun LinkRow(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().press(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Txt(title, sans(16.sp, FontWeight.Bold))
            Txt(value, sans(13.5.sp, lineHeight = 18.sp), color = Ella.muted)
        }
        Spacer(Modifier.width(12.dp))
        EllaIcon(EllaIcons.chevron, 16.dp, Ella.inkA(0.35f))
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    vm.tick // recompose when learner data changes
    val st = vm.state
    var refused by remember { mutableStateOf(false) }
    val reminder = rememberReminderSwitch(vm) { refused = true }
    var confirmReset by remember { mutableStateOf(false) }
    var licences by remember { mutableStateOf(false) }
    var tested by remember { mutableStateOf<Boolean?>(null) }
    SystemBack(enabled = !confirmReset) { vm.goHome() }

    @Composable
    fun Level() {
        SectionTitle("Your English level")
        Card(Modifier.fillMaxWidth()) {
            val lv = WordBank.level(st.activeLevel)
            val (learned, total) = st.levelProgress(lv.n)
            Row(Modifier.fillMaxWidth().press { vm.openLevels(fromSettings = true) }.testTag("settings_level"), verticalAlignment = Alignment.CenterVertically) {
                LevelDisc(lv.n)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(lv.title, sans(16.sp, FontWeight.Bold))
                    Txt("${lv.description} $learned of $total learned.", sans(13.5.sp, lineHeight = 18.sp), color = Ella.muted)
                }
                Spacer(Modifier.width(12.dp))
                EllaIcon(EllaIcons.chevron, 16.dp, Ella.inkA(0.35f))
            }
            Note(if (vm.downloadsLevels) "The app shows one level at a time. Changing level downloads its words; words you've learned stay in your reviews." else "The app shows one level at a time. Words you've learned stay in your reviews when you change level.", size = 13f)
            if (vm.content.configured) {
                Divider()
                Row(Modifier.fillMaxWidth().testTag("update_words"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt("Word lists", sans(16.sp, FontWeight.Bold))
                        val (at, _) = vm.content.lastSync()
                        val d = localDate(at)
                        Txt(if (at == 0L) "Using the words built into the app." else "Last updated ${d.day} ${MONTHS[d.month.ordinal]} ${d.year}.", sans(13.5.sp), color = Ella.muted)
                    }
                    GhostButton("Update now", Modifier.testTag("refresh_words")) { if (!vm.contentStatus.busy) vm.refreshWords() }
                }
            }
            ContentNote(vm)
        }
    }
    @Composable
    fun Learning() {
        SectionTitle("Learning")
        Card(Modifier.fillMaxWidth()) {
            Txt("New words per day", sans(16.sp, FontWeight.Bold))
            Txt("Reviews of words you've learned are always included.", sans(13.5.sp), color = Ella.muted)
            ChoiceChips(NEW_PER_DAY.map { "$it" to (st.newPerDay == it) }, "npd") { vm.setNewPerDay(NEW_PER_DAY[it]) }
            Divider()
            LinkRow("Meanings language", vm.language?.let { "${it.nativeName} · ${it.englishName}" } ?: "Not chosen", Modifier.testTag("change_lang")) { vm.openLanguagePicker(fromSettings = true) }
        }
    }
    @Composable
    fun Sound() {
        SectionTitle("Sound")
        Card(Modifier.fillMaxWidth()) {
            ToggleRow("Read aloud automatically", "Play each new word and its sentences, and the answer after you reply.", st.autoPlay, Modifier.testTag("toggle_autoplay")) { vm.setAutoPlay(it) }
            Divider()
            ToggleRow("Slower voice", "Speak words and sentences more slowly.", st.slowSpeech, Modifier.testTag("toggle_slow")) { vm.setSlowSpeech(it); vm.say("This is how I will sound.") }
            val accents = vm.accents.filter { it in ACCENT_NAMES }
            if (accents.isNotEmpty()) {
                Divider()
                val ours = NAVGURUKUL_VOICE_CODE in accents
                Txt(if (ours) "Voice" else "Voice accent", sans(16.sp, FontWeight.Bold))
                Txt(
                    if (ours) "Our own Indian voice, or your phone's voice in an Indian, American or British accent."
                    else "The English accent words and sentences are read in.",
                    sans(13.5.sp), color = Ella.muted,
                )
                // "" (never picked) is the usual voice: the first one offered.
                val picked = vm.accent.ifEmpty { accents.first() }
                ChoiceChips(accents.map { ACCENT_NAMES.getValue(it) to (it == picked) }, "accent") {
                    vm.setAccent(accents[it]); vm.say("This is how I will sound.")
                }
                if (picked == NAVGURUKUL_VOICE_CODE) {
                    // Arrives from the store just after install; the phone's voice reads aloud until then.
                    if (vm.accentArriving(picked)) Txt(
                        "The NavGurukul voice is still downloading. Until it's ready, your phone's voice reads aloud.",
                        sans(13.5.sp, lineHeight = 18.sp), Modifier.testTag("voice_arriving"), color = Ella.muted,
                    )
                } else if (!vm.accentInstalled(picked)) {
                    Txt(
                        "This phone doesn't have the ${ACCENT_NAMES.getValue(picked)} English voice yet, so you may hear another accent. You can add it in your phone's voice settings.",
                        sans(13.5.sp, FontWeight.SemiBold, lineHeight = 18.sp), Modifier.testTag("accent_missing"), color = Ella.missText,
                    )
                    SecondaryButton("Open voice settings", Modifier.testTag("accent_settings")) { vm.openVoiceSettings() }
                }
            }
        }
    }
    @Composable
    fun Reminder() {
        if (vm.hasReminders) SectionTitle("Reminder")
        if (vm.hasReminders) Card(Modifier.fillMaxWidth()) {
            ToggleRow("Daily reminder", "A nudge only on days you haven't practised yet.", st.reminderOn, Modifier.testTag("toggle_reminder")) { refused = false; reminder(it, st.reminderHour) }
            if (refused && !st.reminderOn) Txt("Turn on notifications for Word Power in your phone's settings to get reminders.", sans(13.5.sp, FontWeight.SemiBold, lineHeight = 18.sp), color = Ella.missText)
            if (st.reminderOn) {
                ChoiceChips(HOURS.map { hourText(it) to (st.reminderHour == it) }, "hour") { reminder(true, HOURS[it]) }
                if (!vm.canNotify()) {
                    Txt("Notifications are turned off for Word Power, so reminders can't show.", sans(13.5.sp, FontWeight.SemiBold, lineHeight = 18.sp), color = Ella.missText)
                    SecondaryButton("Turn on notifications", Modifier.testTag("reminder_fix")) { vm.openNotificationSettings() }
                } else {
                    SecondaryButton("Send a test reminder", Modifier.testTag("reminder_test")) { tested = vm.sendTestReminder() }
                    tested?.let { Note(if (it) "Sent. Look in your notifications." else "The phone didn't show it. Check notifications for Word Power.", size = 13f) }
                }
            }
        }
    }
    @Composable
    fun Privacy() {
        if (vm.hasAnalytics) SectionTitle("Privacy")
        if (vm.hasAnalytics) Card(Modifier.fillMaxWidth()) {
            ToggleRow("Share anonymous usage stats", "Helps NavGurukul see which features help learners. Never includes what you type.", vm.analyticsOn, Modifier.testTag("toggle_analytics")) { vm.setAnalytics(it) }
        }
    }
    @Composable
    fun Friends() {
        SectionTitle("Spread the word")
        Card(Modifier.fillMaxWidth()) {
            SecondaryButton("Invite friends to Word Power", Modifier.testTag("settings_invite"), icon = EllaIcons.share) { vm.share(Growth.invite(st.cards.size)) }
            vm.storeName?.let { store ->
                SecondaryButton("Rate Word Power on $store", Modifier.testTag("settings_rate"), icon = EllaIcons.star) { vm.rateOnStore() }
                Note("A good rating helps other learners find the app.", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 13f)
            }
        }
    }
    @Composable
    fun About() {
        SectionTitle("About")
        Card(Modifier.fillMaxWidth()) {
            SecondaryButton("Send feedback", Modifier.testTag("settings_feedback"), icon = EllaIcons.bubble) { vm.openFeedback() }
            SecondaryButton("How Word Power works", Modifier.testTag("settings_tour"), icon = EllaIcons.info) { vm.openTour() }
            if (vm.device == "phone") SecondaryButton("Use Word Power on a computer", Modifier.testTag("settings_computer")) { vm.openComputerVersion("settings") }
            if (vm.device == "phone") Note("Free for Windows and Linux, or in a web browser. Good for a class screen too.", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 13f)
            if (vm.ellaOn) SecondaryButton("Speak with Ella", Modifier.testTag("settings_ella"), icon = EllaIcons.bubble) { vm.openElla(st.recentWords()) }
            PrivacyLink(vm, Modifier.align(Alignment.CenterHorizontally))
            if (remember { vm.licence("voice") }.isNotEmpty()) TextLink("Voice licences", Modifier.align(Alignment.CenterHorizontally).testTag("voice_licences")) { licences = true }
            Note("Word Power ${vm.versionName} · made by NavGurukul, a non-profit.\nNo account, no ads. Your progress stays on this ${vm.device}.", Modifier.fillMaxWidth(), align = TextAlign.Center, size = 13f)
        }
    }

    @Composable
    fun Reset(modifier: Modifier) =
        TextLink("Start over", modifier.padding(top = 14.dp).testTag("start_over"), color = Ella.missText) { confirmReset = true }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().pane(if (laptop) Wide.page else Wide.reading).padding(horizontal = gutter).padding(top = if (wide) 28.dp else 12.dp, bottom = 24.dp).testTag("settings")) {
            BackHeader("Settings", "settings_back") { vm.goHome() }
            if (laptop) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(Modifier.weight(1f)) { Level(); Learning(); Sound() }
                Column(Modifier.weight(1f)) { Reminder(); Privacy(); Friends(); About(); Reset(Modifier.align(Alignment.CenterHorizontally)) }
            } else { Level(); Learning(); Sound(); Reminder(); Privacy(); Friends(); About(); Reset(Modifier.align(Alignment.CenterHorizontally)) }
        }
        if (licences) Sheet({ licences = false }) { VoiceLicences(vm::licence, vm::openUrl) }
        if (confirmReset) Sheet({ confirmReset = false }) {
            Txt("Start over?", display(26.sp))
            Note("This removes all your progress. It can't be undone.")
            PrimaryButton("Yes, start over", Modifier.testTag("confirm_start_over"), color = Ella.missText) { confirmReset = false; vm.startOver() }
            SecondaryButton("Keep my progress") { confirmReset = false }
        }
    }
}
