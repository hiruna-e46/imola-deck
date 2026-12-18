package io.github.hiruna_e46.imoladeck

/**
 * Decides when the unit coming on counts as the start of a drive, which is when the launcher goes
 * back to Home and (if switched on) CarPlay opens. It must never fire in the middle of a drive, for example when
 * Android closed the launcher to free memory and Home is pressed later, or when the unit woke up
 * behind another app.
 *
 * "elapsed" times are milliseconds since boot including sleep (SystemClock.elapsedRealtime);
 * "uptime" leaves out deep sleep (SystemClock.uptimeMillis).
 */
object DrivePolicy {
    /** How long the screen must be off before waking counts as a new drive. */
    const val WAKE_GAP_MS = 3 * 60_000L

    /** The launcher must be on screen within this long of the screen coming on. */
    const val WAKE_LATE_MS = 10_000L

    /** After a reboot, the launcher must start within this long of the boot. */
    const val BOOT_LATE_MS = 5 * 60_000L

    /** Deep sleep of at least this long while the launcher wasn't running counts as the unit having slept. */
    const val SLEPT_MS = 2 * 60_000L

    /**
     * The launcher is on screen after the screen came back on.
     * [screenOffAt] is when it went off; [screenOnAt] when it came on (-1 if that wasn't seen).
     * [pending] is true when the launcher started with the screen already off and [coldStart] said
     * a new drive was due: then the length of the screen-off it saw itself doesn't matter, but the
     * launcher must still be on screen soon after the screen comes on.
     */
    fun wake(screenOffAt: Long, screenOnAt: Long, now: Long, pending: Boolean = false): Boolean {
        if (screenOffAt < 0) return false
        val on = if (screenOnAt >= screenOffAt) screenOnAt else now
        if (now - on > WAKE_LATE_MS) return false
        return pending || on - screenOffAt >= WAKE_GAP_MS
    }

    /**
     * The launcher's process has just started.
     *
     * @param newBoot the unit has rebooted since the last drive was counted
     * @param now elapsed time now, which is also the time since boot
     * @param uptimeNow uptime now
     * @param lastScreenOffAt elapsed time of the last screen-off this launcher saw and never saw end, or -1
     * @param lastAliveAt elapsed time of the last heartbeat of the previous process, or -1
     * @param lastAliveUptime uptime at that heartbeat, or -1
     */
    fun coldStart(newBoot: Boolean, now: Long, uptimeNow: Long, lastScreenOffAt: Long, lastAliveAt: Long, lastAliveUptime: Long): Boolean {
        // A reboot: only if the launcher is starting with the unit, not being opened long afterwards.
        if (newBoot) return now <= BOOT_LATE_MS
        // The screen went off while the launcher was alive and it never saw it come back.
        if (lastScreenOffAt in 0..now && now - lastScreenOffAt >= WAKE_GAP_MS) return true
        // The launcher was already gone when the unit went to sleep: the two clocks drift apart by the time slept.
        if (lastAliveAt in 0..now && lastAliveUptime in 0..uptimeNow) {
            val slept = (now - lastAliveAt) - (uptimeNow - lastAliveUptime)
            if (slept >= SLEPT_MS) return true
        }
        return false
    }
}
