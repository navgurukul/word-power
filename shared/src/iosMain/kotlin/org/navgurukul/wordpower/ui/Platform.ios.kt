package org.navgurukul.wordpower.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIApplication
import platform.UIKit.endEditing
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

internal actual val keepsAboveNavigationBar = false

/** iPhones have no system Back: every screen has its own back, End or Close button. */
@Composable
actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) {}

@Composable
actual fun rememberNotificationAsk(): ((Boolean) -> Unit) -> Unit = remember {
    { onAnswer ->
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
        ) { granted, _ -> dispatch_async(dispatch_get_main_queue()) { onAnswer(granted) } }
    }
}

/** No speech recogniser here yet, so "say it" questions are never asked on iPhone (Host.canRecognizeSpeech). */
@Composable
actual fun rememberSpeechInput(onHeard: (List<String>) -> Unit, onFail: () -> Unit): (String) -> Unit = remember(onFail) { { onFail() } }

@Composable
actual fun rememberHideKeyboard(): () -> Unit = remember {
    { UIApplication.sharedApplication.keyWindow?.endEditing(true); Unit }
}
