package org.navgurukul.wordpower.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

internal actual val keepsAboveNavigationBar = false

/**
 * A computer has no Back button, so Esc does its job: the most recently shown screen or sheet that handles Back gets
 * it. The window passes Esc to [DesktopBack.press].
 */
object DesktopBack {
    private val stack = mutableListOf<() -> Boolean>()
    internal fun push(h: () -> Boolean) { stack += h }
    internal fun remove(h: () -> Boolean) { stack -= h }
    /** Returns whether something went back. */
    fun press(): Boolean = stack.asReversed().any { it() }
}

@Composable
actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) {
    val current = rememberUpdatedState(onBack)
    val on = rememberUpdatedState(enabled)
    val handler = remember { { if (on.value) { current.value(); true } else false } }
    DisposableEffect(handler) { DesktopBack.push(handler); onDispose { DesktopBack.remove(handler) } }
}

/** No notifications on a computer (Host.hasReminders is false, so this is never asked). */
@Composable
actual fun rememberNotificationAsk(): ((Boolean) -> Unit) -> Unit = remember { { onAnswer -> onAnswer(false) } }

/** No speech recogniser on desktop, so "say it" questions are never asked (Host.canRecognizeSpeech). */
@Composable
actual fun rememberSpeechInput(onHeard: (List<String>) -> Unit, onFail: () -> Unit): (String) -> Unit = remember(onFail) { { onFail() } }

@Composable
actual fun rememberHideKeyboard(): () -> Unit = remember { {} }
