package org.navgurukul.wordpower

import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Opens the app's first screen under Robolectric: no emulator, runs with the other unit tests.
 * Catches the "crashes on launch" and "first screen throws" kind of bug on every push.
 * It does not replace a check on a real phone: Firebase Test Lab does that before each production release.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LaunchSmokeTest {
    @Test fun firstScreenOpensAndDraws() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }
}
