package org.navgurukul.wordpower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.navgurukul.wordpower.AppViewModel

/**
 * Feedback goes through the learner's own email app: they see the whole message and tap Send themselves,
 * nothing is uploaded by the app and no API key ships in it. (Same pattern as Kagaz and Grammar Power.)
 * The inbox is shared with Grammar Power and Raga Clock; kagaz/feedback-relay posts each email to Slack,
 * telling the apps apart by the subject "Word Power feedback: <kind>", so keep that prefix.
 */
object AppFeedback {
    const val ADDRESS = "navgurukul-apps-feedback@agentmail.to"
    val kinds = listOf("Problem", "Idea", "Wrong word", "Praise", "Other")

    fun subject(kind: String) = "Word Power feedback: $kind"

    fun body(message: String, includeDevice: Boolean, deviceLine: String): String = buildString {
        append(message.trim())
        if (includeDevice) append("\n\n—\n").append(deviceLine)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackScreen(vm: AppViewModel) {
    var kind by rememberSaveable { mutableStateOf(AppFeedback.kinds.first()) }
    var message by rememberSaveable { mutableStateOf("") }
    var includeDevice by rememberSaveable { mutableStateOf(true) }
    var noMailApp by rememberSaveable { mutableStateOf(false) }
    SystemBack { vm.openSettings() }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().testTag("feedback_screen")) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).pane(Wide.reading).padding(horizontal = gutter).padding(top = if (wide) 28.dp else 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            BackHeader("Send feedback", "feedback_back") { vm.openSettings() }
            Note("Found a problem, a wrong meaning, or have an idea? Tell the NavGurukul team that builds Word Power. We read every message.", color = Ella.ink, size = 16f)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppFeedback.kinds.forEach { k ->
                    val on = k == kind
                    Box(
                        Modifier.height(40.dp).press(role = Role.RadioButton) { kind = k }.clip(CircleShape)
                            .background(if (on) Ella.purple else Ella.white)
                            .then(if (on) Modifier else Modifier.border(1.5.dp, Ella.edge, CircleShape)).padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Txt(k, sans(14.sp, FontWeight.Bold), color = if (on) Ella.white else Ella.ink) }
                }
            }
            MessageField(
                message, { message = it },
                when (kind) {
                    "Problem" -> "What happened, and what did you expect?"
                    "Idea" -> "What would make Word Power more useful for you?"
                    "Wrong word" -> "Which word? What is wrong with its meaning or sentence?"
                    "Praise" -> "What do you like about Word Power?"
                    else -> "Write in English, Hindi or any language"
                },
            )
            Row(Modifier.fillMaxWidth().press(role = Role.Switch) { includeDevice = !includeDevice }.testTag("feedback_device"), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt("Add app and ${vm.device} details", sans(15.sp, FontWeight.Bold))
                    Txt(vm.deviceLine, sans(12.5.sp), color = Ella.muted)
                }
                Spacer(Modifier.width(12.dp))
                Toggle(includeDevice)
            }
            Note("This opens your email app with the message ready. Nothing is sent until you tap Send there. We see your email address so we can reply to you.", size = 13f)
            if (noMailApp) Note("No email app found. Write to ${AppFeedback.ADDRESS}.", color = Ella.missText, size = 14f)
        }
        Box(Modifier.padding(horizontal = Dims.gutter, vertical = 12.dp)) {
            PrimaryButton("Write email", Modifier.testTag("feedback_send"), enabled = message.isNotBlank()) {
                noMailApp = !vm.sendFeedback(kind, AppFeedback.subject(kind), AppFeedback.body(message, includeDevice, vm.deviceLine), includeDevice)
            }
        }
    }
}

@Composable
private fun MessageField(text: String, onChange: (String) -> Unit, hint: String) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    BasicTextField(
        text, onChange,
        Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.testTag("feedback_message"),
        textStyle = sans(16.sp, lineHeight = 22.sp), cursorBrush = SolidColor(Ella.purple),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 160.dp).clip(shape).background(Ella.white)
                    .border(if (focused) 2.dp else 1.5.dp, if (focused) Ella.purple else Ella.edge, shape).padding(16.dp),
            ) {
                if (text.isEmpty()) Txt(hint, sans(16.sp), color = Ella.inkA(0.4f))
                inner()
            }
        },
    )
}
