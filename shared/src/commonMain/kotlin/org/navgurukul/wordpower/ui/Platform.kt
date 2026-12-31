package org.navgurukul.wordpower.ui

import androidx.compose.runtime.Composable

/**
 * Whether the app keeps clear of the phone's navigation bar at the foot of the screen, as Ella does on Android:
 * nothing shows under its buttons, and the tab bar floats 14 above them. An iPhone draws to its edge instead, and
 * the tab bar sinks into the home indicator's inset.
 */
internal expect val keepsAboveNavigationBar: Boolean

/** The phone's own Back (Android's back button or gesture). iPhones have none, so there it does nothing. */
@Composable
expect fun SystemBack(enabled: Boolean = true, onBack: () -> Unit)

/** Asks the phone, once, for permission to show notifications; the answer comes to the callback. */
@Composable
expect fun rememberNotificationAsk(): ((Boolean) -> Unit) -> Unit

/** Opens the phone's speech recogniser with a prompt; its guesses go to [onHeard], or [onFail] if it can't listen. */
@Composable
expect fun rememberSpeechInput(onHeard: (List<String>) -> Unit, onFail: () -> Unit): (String) -> Unit

/** Puts the on-screen keyboard away. */
@Composable
expect fun rememberHideKeyboard(): () -> Unit
