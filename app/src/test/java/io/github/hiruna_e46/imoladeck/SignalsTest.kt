package io.github.hiruna_e46.imoladeck

import org.junit.Assert.assertEquals
import org.junit.Test

class SignalsTest {
    @Test fun seenThisTimeIsWorkingWhateverCameBefore() {
        assertEquals(SignalState.WORKING, Signals.sentByUnit(seenNow = true, seenBefore = false, settled = false, starts = 1))
        assertEquals(SignalState.WORKING, Signals.sentByUnit(seenNow = true, seenBefore = true, settled = true, starts = 9))
        assertEquals(SignalState.WORKING, Signals.needsDriver(seenNow = true, readable = true))
    }

    @Test fun aNewInstallIsNeverToldTheSignalIsMissing() {
        // The first starts prove nothing: the car may be parked with the ignition off.
        for (starts in 1 until Signals.STARTS_NEEDED) {
            assertEquals(SignalState.NOT_SEEN_YET, Signals.sentByUnit(seenNow = false, seenBefore = false, settled = true, starts = starts))
        }
    }

    @Test fun theFirstMinuteOfAStartProvesNothing() {
        assertEquals(SignalState.NOT_SEEN_YET, Signals.sentByUnit(seenNow = false, seenBefore = false, settled = false, starts = 50))
    }

    @Test fun neverSeenOverSeveralStartsIsNotOnThisUnit() {
        assertEquals(
            SignalState.NOT_ON_UNIT,
            Signals.sentByUnit(seenNow = false, seenBefore = false, settled = true, starts = Signals.STARTS_NEEDED),
        )
    }

    @Test fun seenOnAnEarlierDriveIsNeverCalledMissing() {
        assertEquals(SignalState.NOT_SEEN_YET, Signals.sentByUnit(seenNow = false, seenBefore = true, settled = true, starts = 50))
    }

    @Test fun headlightsAreOnlyMissingWhenTheScreenLevelCannotBeRead() {
        assertEquals(SignalState.NOT_SEEN_YET, Signals.needsDriver(seenNow = false, readable = true))
        assertEquals(SignalState.NOT_ON_UNIT, Signals.needsDriver(seenNow = false, readable = false))
    }
}
