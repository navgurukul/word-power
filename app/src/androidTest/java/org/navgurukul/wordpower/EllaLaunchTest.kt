package org.navgurukul.wordpower

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.navgurukul.wordpower.domain.EllaLink

/** Opens Ella the way the "Talk about these words" button does: straight into practice when Ella can, else Ella or the store. */
@RunWith(AndroidJUnit4::class)
class EllaLaunchTest {
    @Test fun opensEllaPracticeWhenInstalledOtherwiseTheStore() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = runCatching { ctx.packageManager.getPackageInfo(EllaLink.PACKAGE, 0) }.isSuccess
        var got: EllaApp.Opened? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { got = EllaApp.open(ctx, listOf("boil", "brave", "borrow"), "hi") }
        assertEquals(if (installed) EllaApp.Opened.PRACTICE else EllaApp.Opened.STORE, got)
    }
}
