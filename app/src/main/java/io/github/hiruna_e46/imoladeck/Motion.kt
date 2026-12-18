package io.github.hiruna_e46.imoladeck

/**
 * Turns the CAN box's speed readings into one steady answer: is the car moving?
 *
 * A plain "speed above 3 km/h" test flips every time the car stops at lights and whenever the
 * signal goes quiet for a few seconds, and each flip closes whatever is open in Settings. The rules:
 *
 * - Moving after [LOCK_READINGS] readings in a row above [LOCK_KMH].
 * - Parked again after [REST_MS] at [REST_KMH] or less, seen in at least [REST_READINGS] readings.
 * - If the readings stop while moving, it stays moving for [SIGNAL_HOLD_MS], then counts as parked
 *   (a unit that stops sending speed must not leave Settings locked for good).
 *
 * Times are milliseconds from any steady clock.
 */
class Motion {
    var moving = false
        private set

    /** True when "moving" last ended because the readings stopped, not because the car did. */
    var lostSignal = false
        private set

    private var fast = 0
    private var rests = 0
    private var restSince = -1L
    private var lastAt = -1L

    /** A speed reading in km/h. Returns [moving]. */
    fun onSpeed(kmh: Int, now: Long): Boolean {
        // Negative or absurd values are the CAN box saying "no reading": treat them as silence.
        if (kmh < 0 || kmh > MAX_KMH) return moving
        lastAt = now
        when {
            kmh > LOCK_KMH -> {
                rests = 0
                restSince = -1L
                if (++fast >= LOCK_READINGS) {
                    moving = true
                    lostSignal = false
                }
            }

            kmh <= REST_KMH -> {
                fast = 0
                rests++
                if (restSince < 0) restSince = now
                if (moving && rested(now)) moving = false
            }

            // Crawling: not fast enough to lock, not slow enough to unlock. Keep the current answer.
            else -> {
                fast = 0
                rests = 0
                restSince = -1L
            }
        }
        return moving
    }

    /** At rest for long enough, and not on the word of a single reading. */
    private fun rested(now: Long) = restSince >= 0 && rests >= REST_READINGS && now - restSince >= REST_MS

    /** Call about once a second, readings or not. Returns [moving]. */
    fun onTick(now: Long): Boolean {
        if (!moving) return false
        if (rested(now)) {
            moving = false
        } else if (lastAt >= 0 && now - lastAt >= SIGNAL_HOLD_MS) {
            moving = false
            lostSignal = true
            fast = 0
            rests = 0
            restSince = -1L
        }
        return moving
    }

    companion object {
        const val LOCK_KMH = 5
        const val LOCK_READINGS = 2
        const val REST_KMH = 1
        const val REST_READINGS = 2

        /** Above any real road speed: some CAN boxes send 255 or 65535 for "no value". */
        const val MAX_KMH = 400
        const val REST_MS = 3_000L
        const val SIGNAL_HOLD_MS = 30_000L
    }
}
