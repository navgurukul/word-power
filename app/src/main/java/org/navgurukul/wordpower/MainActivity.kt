package org.navgurukul.wordpower

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.navgurukul.wordpower.ui.App
import org.navgurukul.wordpower.ui.WordPowerTheme

class MainActivity : ComponentActivity() {
    val vm: AppViewModel by viewModels { viewModelFactory { initializer { AppViewModel(AndroidHost(application)) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ella has one light look: dark icons on the bars, whatever the phone's theme.
        enableEdgeToEdge(SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT), SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT))
        Analytics.init(applicationContext)
        // Phones that clear alarms when an app is swiped away or force-stopped: set the reminder again on every open.
        Reminders.rearm(applicationContext)
        if (savedInstanceState == null) { countReminderOpen(intent); openWidgetWord(intent); openAppLink(intent) }
        lifecycleScope.launch {
            snapshotFlow { screenName(vm.screen, vm.tab) }.distinctUntilChanged().collect { Analytics.screen(it) }
        }
        setContent { WordPowerTheme { App(vm) } }
    }

    override fun onResume() {
        super.onResume()
        // A new day may have started since the screens were drawn and the widget last got its words.
        vm.noticeNewDay()
        vm.refreshWidget()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        countReminderOpen(intent)
        openWidgetWord(intent)
        openAppLink(intent)
    }

    /** A link from Grammar Power: wordpower://topic/<group> or wordpower://word/<word>. */
    private fun openAppLink(i: Intent?) {
        val uri = i?.data?.takeIf { it.scheme == "wordpower" } ?: return
        i.data = null
        vm.openLink(uri.toString())
    }

    /** A tap on the home-screen widget opens its word. */
    private fun openWidgetWord(i: Intent?) {
        val word = i?.getStringExtra(WordWidget.OPEN_WORD) ?: return
        i.removeExtra(WordWidget.OPEN_WORD)
        vm.openWordFromOutside(word, "widget")
    }

    private fun countReminderOpen(i: Intent?) {
        val source = i?.getStringExtra(Reminders.OPENED_FROM) ?: return
        i.removeExtra(Reminders.OPENED_FROM)
        Analytics.event("reminder_open", "source" to source)
    }

    private fun screenName(s: Screen, tab: Tab): String = when (s) {
        Screen.Main -> "main_" + tab.name.lowercase()
        is Screen.Tour -> "tour"
        is Screen.LevelCheckDone -> "level_check_done"
        is Screen.Done -> "session_done"
        else -> s::class.simpleName?.replace(Regex("([a-z])([A-Z])"), "$1_$2")?.lowercase() ?: "unknown"
    }
}
