package io.github.hiruna_e46.imoladeck

/** Where one of the unit's signals stands, as Settings › Unit › This unit words it. */
enum class SignalState { WORKING, NOT_SEEN_YET, NOT_ON_UNIT }

/**
 * Works out where each signal stands from what this unit has actually shown. Nothing is taken from
 * the make of the unit or the car.
 *
 * - WORKING: seen since the unit came on, which here means since this drive began.
 * - NOT_SEEN_YET: not seen this time, and nothing says the unit lacks it.
 * - NOT_ON_UNIT: a conclusion, so it needs grounds.
 *     - A signal the unit sends by itself (speed, which comes about once a second on the unit this
 *       was built on; the setting that says whether the phone is connected, which is either there
 *       or not) is called missing only when it has never been seen since Imola Deck was installed,
 *       over at least [STARTS_NEEDED] drives, and is still missing [SETTLE_MS] into this one. One
 *       quiet minute on a new install proves nothing: the car may be parked with the ignition off.
 *     - A signal that needs the driver (the headlights) is never called missing for not having been
 *       seen; only when what it is read from cannot be read at all.
 */
object Signals {
    const val SETTLE_MS = 60_000L
    const val STARTS_NEEDED = 3

    /** A signal the unit sends by itself. [starts] counts the drives begun on this install, this one included. */
    fun sentByUnit(seenNow: Boolean, seenBefore: Boolean, settled: Boolean, starts: Int): SignalState = when {
        seenNow -> SignalState.WORKING
        !seenBefore && settled && starts >= STARTS_NEEDED -> SignalState.NOT_ON_UNIT
        else -> SignalState.NOT_SEEN_YET
    }

    /** A signal that only shows when the driver does something (switches the lights on). */
    fun needsDriver(seenNow: Boolean, readable: Boolean): SignalState = when {
        seenNow -> SignalState.WORKING
        readable -> SignalState.NOT_SEEN_YET
        else -> SignalState.NOT_ON_UNIT
    }
}
