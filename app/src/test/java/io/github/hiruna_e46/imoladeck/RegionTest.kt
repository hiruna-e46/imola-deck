package io.github.hiruna_e46.imoladeck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegionTest {
    @Test fun leftHandTrafficCountriesAreRightHandDrive() {
        for (c in listOf("GB", "JP", "AU", "ZA", "IN", "IE", "NZ", "TH", "KE")) assertEquals(c, true, Region.rightHandDrive(c))
    }

    @Test fun theRestAreLeftHandDrive() {
        for (c in listOf("US", "DE", "FR", "IT", "CN", "BR", "CA", "SE", "KR")) assertEquals(c, false, Region.rightHandDrive(c))
    }

    @Test fun caseAndSpacesDoNotMatter() {
        assertEquals(true, Region.rightHandDrive(" gb "))
    }

    @Test fun noRegionGivesNoAnswer() {
        assertNull(Region.rightHandDrive(""))
        assertNull(Region.rightHandDrive("001"))
        assertNull(Region.rightHandDrive("GBR"))
    }
}
