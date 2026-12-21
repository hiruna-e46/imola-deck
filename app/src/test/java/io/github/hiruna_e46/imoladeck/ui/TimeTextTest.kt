package io.github.hiruna_e46.imoladeck.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The times under Now playing's progress line. */
class TimeTextTest {
    @Test fun underAnHourIsMinutesAndSeconds() {
        assertEquals("0:00", timeText(0L))
        assertEquals("0:09", timeText(9_999L))
        assertEquals("1:42", timeText(102_000L))
        assertEquals("59:59", timeText(3_599_000L))
    }

    @Test fun fromAnHourUpTheMinutesHaveTwoFigures() {
        assertEquals("1:00:00", timeText(3_600_000L))
        assertEquals("1:02:03", timeText(3_723_000L))
    }

    @Test fun aNegativeTimeShowsAsZero() {
        assertEquals("0:00", timeText(-5_000L))
    }
}
