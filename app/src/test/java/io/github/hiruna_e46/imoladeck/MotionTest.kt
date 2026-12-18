package io.github.hiruna_e46.imoladeck

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    /** Feeds one reading a second, starting at [from] ms, and returns the time after the last one. */
    private fun Motion.feed(from: Long, vararg kmh: Int): Long {
        var t = from
        for (v in kmh) {
            onSpeed(v, t)
            onTick(t)
            t += 1000
        }
        return t
    }

    @Test fun oneFastReadingIsNotEnough() {
        val m = Motion()
        m.feed(0, 0, 0, 40, 0)
        assertFalse(m.moving)
    }

    @Test fun twoFastReadingsLock() {
        val m = Motion()
        m.feed(0, 0, 6, 7)
        assertTrue(m.moving)
    }

    @Test fun crawlingNeitherLocksNorUnlocks() {
        val m = Motion()
        m.feed(0, 2, 3, 4, 5, 3)
        assertFalse(m.moving)
        val t = m.feed(10_000, 20, 20)
        assertTrue(m.moving)
        m.feed(t, 4, 3, 2, 3, 4, 2, 3)
        assertTrue(m.moving)
    }

    @Test fun staysLockedForThreeSecondsAtRest() {
        val m = Motion()
        var t = m.feed(0, 30, 30)
        t = m.feed(t, 0, 0, 0)
        // Readings at rest at 2 s, 3 s and 4 s: only 2 s at rest so far.
        assertTrue(m.moving)
        m.feed(t, 0)
        assertFalse(m.moving)
    }

    @Test fun aRollDuringAStopStartsTheWaitAgain() {
        val m = Motion()
        var t = m.feed(0, 30, 30)
        t = m.feed(t, 0, 0, 3, 0, 0, 0)
        assertTrue(m.moving)
        m.feed(t, 0)
        assertFalse(m.moving)
    }

    @Test fun holdsWhenTheSignalDropsThenLetsGo() {
        val m = Motion()
        val t = m.feed(0, 50, 50)
        m.onTick(t + 20_000)
        assertTrue(m.moving)
        assertFalse(m.lostSignal)
        m.onTick(t + 29_000 + 1)
        assertTrue(m.lostSignal)
        assertFalse(m.moving)
    }

    @Test fun unlocksIfTheSignalStopsAfterTwoReadingsAtRest() {
        val m = Motion()
        m.feed(0, 50, 50, 0, 0)
        // At rest since the reading at 2 s; nothing after the one at 3 s.
        m.onTick(4_500)
        assertTrue(m.moving)
        m.onTick(5_000)
        assertFalse(m.moving)
        assertFalse(m.lostSignal)
    }

    @Test fun oneReadingAtRestThenSilenceIsNotEnough() {
        val m = Motion()
        m.feed(0, 50, 50, 0)
        // A single 0 at 2 s could be a glitch while rolling: hold until the signal has been gone 30 s.
        m.onTick(10_000)
        assertTrue(m.moving)
        m.onTick(32_000)
        assertFalse(m.moving)
        assertTrue(m.lostSignal)
    }

    @Test fun fastReadingsMustBeInARow() {
        val m = Motion()
        m.feed(0, 6, 3, 7, 0, 9)
        assertFalse(m.moving)
    }

    @Test fun exactlyFiveDoesNotLock() {
        val m = Motion()
        m.feed(0, 5, 5, 5)
        assertFalse(m.moving)
    }

    @Test fun absurdReadingsAreIgnored() {
        val m = Motion()
        m.feed(0, 255, 65535, 4000)
        assertFalse(m.moving)
    }

    @Test fun locksAgainAfterASignalLoss() {
        val m = Motion()
        val t = m.feed(0, 50, 50)
        m.onTick(t + 40_000)
        assertFalse(m.moving)
        m.feed(t + 41_000, 50)
        assertFalse(m.moving)
        m.feed(t + 42_000, 50)
        assertTrue(m.moving)
        assertFalse(m.lostSignal)
    }

    @Test fun ignoresNegativeReadings() {
        val m = Motion()
        m.feed(0, -1, -1, -1)
        assertFalse(m.moving)
    }
}
