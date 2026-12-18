package io.github.hiruna_e46.imoladeck

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrivePolicyTest {
    private val min = 60_000L

    // --- The launcher stayed alive through the screen-off -----------------------------------

    @Test fun longScreenOffThenStraightBackIsANewDrive() {
        assertTrue(DrivePolicy.wake(screenOffAt = 10 * min, screenOnAt = 40 * min, now = 40 * min + 500))
    }

    @Test fun shortScreenOffIsNot() {
        assertFalse(DrivePolicy.wake(screenOffAt = 10 * min, screenOnAt = 11 * min, now = 11 * min + 500))
    }

    @Test fun wokeBehindAnotherAppAndHomePressedLaterIsNot() {
        // Screen on at 40 min with another app in front; Home pressed half an hour into the drive.
        assertFalse(DrivePolicy.wake(screenOffAt = 10 * min, screenOnAt = 40 * min, now = 70 * min))
    }

    @Test fun shownBeforeTheScreenOnBroadcastStillCounts() {
        assertTrue(DrivePolicy.wake(screenOffAt = 10 * min, screenOnAt = -1, now = 40 * min))
    }

    @Test fun noScreenOffSeenIsNot() {
        assertFalse(DrivePolicy.wake(screenOffAt = -1, screenOnAt = 40 * min, now = 40 * min))
    }

    // --- The launcher's process has just started --------------------------------------------

    @Test fun startingWithTheUnitAfterARebootIsANewDrive() {
        assertTrue(
            DrivePolicy.coldStart(
                newBoot = true,
                now = 45_000,
                uptimeNow = 45_000,
                lastScreenOffAt = -1,
                lastAliveAt = 9_999_999,
                lastAliveUptime = 9_999_999,
            ),
        )
    }

    @Test fun firstOpenedLongAfterBootIsNot() {
        // Just installed, or made the Home app an hour after the unit booted.
        assertFalse(
            DrivePolicy.coldStart(
                newBoot = true,
                now = 60 * min,
                uptimeNow = 60 * min,
                lastScreenOffAt = -1,
                lastAliveAt = -1,
                lastAliveUptime = -1,
            ),
        )
    }

    @Test fun closedForMemoryWhileAwakeIsNot() {
        // Last heartbeat at 20 min; Android closed the launcher during CarPlay; Home pressed at 50 min.
        // The unit never slept, so both clocks moved on by the same 30 minutes.
        assertFalse(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 50 * min,
                uptimeNow = 50 * min,
                lastScreenOffAt = -1,
                lastAliveAt =
                    20 * min,
                lastAliveUptime = 20 * min,
            ),
        )
    }

    @Test fun sleptWithTheScreenOffSeenIsANewDrive() {
        assertTrue(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 500 * min,
                uptimeNow = 22 * min,
                lastScreenOffAt = 20 * min,
                lastAliveAt =
                    20 * min,
                lastAliveUptime = 20 * min,
            ),
        )
    }

    @Test fun sleptWithoutSeeingTheScreenOffIsANewDrive() {
        // The launcher was already gone when the ignition went off; 8 hours of deep sleep followed.
        assertTrue(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 500 * min,
                uptimeNow = 21 * min,
                lastScreenOffAt = -1,
                lastAliveAt =
                    20 * min,
                lastAliveUptime = 20 * min,
            ),
        )
    }

    @Test fun aQuickRestartIsNot() {
        assertFalse(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 21 * min,
                uptimeNow = 21 * min,
                lastScreenOffAt = 20 * min,
                lastAliveAt =
                    20 * min,
                lastAliveUptime = 20 * min,
            ),
        )
    }

    @Test fun clocksFromBeforeARebootAreIgnored() {
        // Stored times are later than "now": they belong to an earlier boot.
        assertFalse(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 5 * min,
                uptimeNow = 5 * min,
                lastScreenOffAt = 900 * min,
                lastAliveAt =
                    900 * min,
                lastAliveUptime = 100 * min,
            ),
        )
    }

    @Test fun closedAfterWakingBehindAnotherAppIsNot() {
        // Slept 8 hours and woke at 500 min behind CarPlay; the heartbeat was stamped at the wake.
        // Android closed the launcher soon after, and Home is pressed half an hour into the drive.
        assertFalse(
            DrivePolicy.coldStart(
                newBoot = false,
                now = 530 * min,
                uptimeNow = 50 * min,
                lastScreenOffAt = -1,
                lastAliveAt =
                    500 * min,
                lastAliveUptime = 20 * min,
            ),
        )
    }

    @Test fun startedAsleepAfterARebootCountsOnWaking() {
        // The unit booted with the screen off; the launcher started at 20 s and the screen came on at 50 s.
        assertTrue(
            DrivePolicy.coldStart(
                newBoot = true,
                now = 20_000,
                uptimeNow = 20_000,
                lastScreenOffAt = -1,
                lastAliveAt = -1,
                lastAliveUptime = -1,
            ),
        )
        assertTrue(DrivePolicy.wake(screenOffAt = 20_000, screenOnAt = 50_000, now = 50_300, pending = true))
        // Without the note from the start it would be a 30 s screen-off: not a drive.
        assertFalse(DrivePolicy.wake(screenOffAt = 20_000, screenOnAt = 50_000, now = 50_300))
    }

    @Test fun pendingStillNeedsTheLauncherOnScreenSoon() {
        // Woke behind another app; Home is pressed 20 minutes later.
        assertFalse(DrivePolicy.wake(screenOffAt = 20_000, screenOnAt = 50_000, now = 50_000 + 20 * min, pending = true))
        // And never without a screen-off to wake from.
        assertFalse(DrivePolicy.wake(screenOffAt = -1, screenOnAt = 50_000, now = 50_300, pending = true))
    }

    @Test fun limits() {
        assertTrue(DrivePolicy.wake(screenOffAt = 0, screenOnAt = DrivePolicy.WAKE_GAP_MS, now = DrivePolicy.WAKE_GAP_MS))
        assertFalse(DrivePolicy.wake(screenOffAt = 0, screenOnAt = DrivePolicy.WAKE_GAP_MS - 1, now = DrivePolicy.WAKE_GAP_MS))
        assertTrue(DrivePolicy.wake(screenOffAt = 0, screenOnAt = 10 * min, now = 10 * min + DrivePolicy.WAKE_LATE_MS))
        assertFalse(DrivePolicy.wake(screenOffAt = 0, screenOnAt = 10 * min, now = 10 * min + DrivePolicy.WAKE_LATE_MS + 1))
        assertTrue(DrivePolicy.coldStart(true, DrivePolicy.BOOT_LATE_MS, DrivePolicy.BOOT_LATE_MS, -1, -1, -1))
        assertFalse(DrivePolicy.coldStart(true, DrivePolicy.BOOT_LATE_MS + 1, DrivePolicy.BOOT_LATE_MS + 1, -1, -1, -1))
        // Slept exactly the limit, and one millisecond less, with the launcher already gone.
        assertTrue(DrivePolicy.coldStart(false, 20 * min + DrivePolicy.SLEPT_MS, 20 * min, -1, 20 * min, 20 * min))
        assertFalse(DrivePolicy.coldStart(false, 20 * min + DrivePolicy.SLEPT_MS - 1, 20 * min, -1, 20 * min, 20 * min))
    }
}
