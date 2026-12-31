package org.navgurukul.wordpower

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class WidgetMidnightTest {
    private val ist = TimeZone.getTimeZone("Asia/Kolkata")
    private val hour = 3_600_000L

    @Test fun nextMidnightIsTheStartOfTomorrowInIndia() {
        val midnight12Dec = 1_797_013_800_000L // 2026-12-12 00:00 IST
        assertEquals(midnight12Dec + 24 * hour, WordWidget.nextMidnight(midnight12Dec + 23 * hour + 59 * 60_000, ist))
        assertEquals(midnight12Dec + 24 * hour, WordWidget.nextMidnight(midnight12Dec, ist)) // exactly midnight: the next one
        assertEquals(midnight12Dec + 24 * hour, WordWidget.nextMidnight(midnight12Dec + 1, ist))
    }
}
