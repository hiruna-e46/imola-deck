package io.github.hiruna_e46.imoladeck.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android's onTrimMemory levels, as numbers, so the test does not lean on the Android stubs. */
private const val RUNNING_MODERATE = 5
private const val RUNNING_LOW = 10
private const val RUNNING_CRITICAL = 15
private const val UI_HIDDEN = 20
private const val BACKGROUND = 40
private const val MODERATE = 60
private const val COMPLETE = 80

class HealthLogTest {
    @Test fun goingBehindAnotherAppIsNotAMemoryWarning() {
        // Arrives every time an app is opened from the launcher.
        assertNull(trimNote(UI_HIDDEN))
    }

    @Test fun shortOfMemoryWhileRunning() {
        for (level in listOf(RUNNING_MODERATE, RUNNING_LOW, RUNNING_CRITICAL)) {
            assertEquals("Android is short of memory while Imola Deck runs (level $level)", trimNote(level))
        }
    }

    @Test fun askedToFreeMemoryInTheBackground() {
        for (level in listOf(BACKGROUND, MODERATE, COMPLETE)) {
            assertEquals("Android asked Imola Deck to free memory in the background (level $level)", trimNote(level))
        }
    }

    @Test fun anUnknownLowLevelSaysNothing() {
        assertNull(trimNote(0))
        assertNotNull(trimNote(RUNNING_MODERATE))
    }

    @Test fun launchHistoryAndPersonalTextStayOutOfTheLog() {
        assertFalse(loggable("app_launches"))
        assertFalse(loggable("car_line1"))
        assertFalse(loggable("last_screen_off"))
        assertFalse(loggable("seen_speed"))
        assertTrue(loggable("night_mode"))
        assertTrue(loggable("accent"))
    }
}
