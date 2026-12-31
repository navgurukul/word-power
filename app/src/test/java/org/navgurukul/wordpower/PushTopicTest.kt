package org.navgurukul.wordpower

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

/** Each phone joins the UTC half-hour at or just after its local reminder time, so the push never comes early. */
class PushTopicTest {
    private val now = 1_800_000_000_000L
    private fun tz(id: String) = TimeZone.getTimeZone(id)

    @Test fun india() {
        assertEquals("remind-1330", Push.topic(19, now, tz("Asia/Kolkata")))
        assertEquals("remind-0130", Push.topic(7, now, tz("Asia/Kolkata")))
        assertEquals("remind-1530", Push.topic(21, now, tz("Asia/Kolkata")))
    }

    @Test fun quarterHourZonesRoundUp() {
        assertEquals("remind-1330", Push.topic(19, now, tz("Asia/Kathmandu"))) // 13:15 UTC
    }

    @Test fun wholeHourZonesAndWrapAtMidnight() {
        assertEquals("remind-1900", Push.topic(19, now, tz("UTC")))
        assertEquals("remind-0000", Push.topic(0, now, tz("GMT+00:20"))) // 23:40 UTC rounds up past midnight
        assertEquals("remind-0000", Push.topic(19, now, tz("GMT-05:00")))
    }
}
