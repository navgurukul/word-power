package org.navgurukul.wordpower.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import org.navgurukul.wordpower.Speech

internal actual val keepsAboveNavigationBar = true

@Composable
actual fun SystemBack(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

@Composable
actual fun rememberNotificationAsk(): ((Boolean) -> Unit) -> Unit {
    val ctx = LocalContext.current
    var answer by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        answer?.invoke(granted); answer = null
    }
    return { onAnswer ->
        if (Build.VERSION.SDK_INT >= 33) { answer = onAnswer; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        else onAnswer(NotificationManagerCompat.from(ctx).areNotificationsEnabled())
    }
}

@Composable
actual fun rememberSpeechInput(onHeard: (List<String>) -> Unit, onFail: () -> Unit): (String) -> Unit {
    val heard by rememberUpdatedState(onHeard)
    val fail by rememberUpdatedState(onFail)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val got = Speech.results(r.data)
        if (got.isNotEmpty()) heard(got)
    }
    return { prompt -> runCatching { launcher.launch(Speech.intent(prompt)) }.onFailure { fail() } }
}

@Composable
actual fun rememberHideKeyboard(): () -> Unit = remember { {} }
