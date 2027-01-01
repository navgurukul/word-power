package org.navgurukul.wordpower.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The full licence texts that go with licences/voice.txt: the file's name and what the button says. */
internal val VOICE_LICENCES = listOf("gpl-3.0" to "GPL, version 3", "apache-2.0" to "Apache License 2.0", "mit" to "MIT License")

/**
 * Who made the NavGurukul voice and its engine, under which licences, and where the source code is (the GPL asks for
 * this). [read] gives a text from the app's assets/licences, so all of it can be read offline. Change voice.txt in the
 * same push whenever the engine's version or the voice changes. The same file is in Grammar Power and Word Power.
 */
@Composable
internal fun ColumnScope.VoiceLicences(read: (String) -> String, openUrl: (String) -> Unit) {
    val about = remember { read("voice") }
    about.trim().split("\n\n").forEach { part ->
        val lines = part.lines()
        Txt(lines.first(), display(20.sp), Modifier.padding(top = 12.dp))
        lines.drop(1).forEach { line ->
            if (line.startsWith("https://")) TextLink(line.removePrefix("https://")) { openUrl(line) }
            else Note(line, color = Ella.ink, size = 14f)
        }
    }
    Txt("The full licences", display(20.sp), Modifier.padding(top = 12.dp))
    var open by remember { mutableStateOf<String?>(null) }
    VOICE_LICENCES.forEach { (name, title) ->
        SecondaryButton(if (open == name) "Hide $title" else "Read $title", Modifier.testTag("licence_$name")) { open = if (open == name) null else name }
        // In pieces: the GPL as one text is slow to lay out on a small phone.
        if (open == name) remember(name) { read(name).trim().split(Regex("\\n\\s*\\n")) }.forEach {
            Txt(it.trim('\n'), sans(12.sp, lineHeight = 16.sp), color = Ella.muted)
        }
    }
}
