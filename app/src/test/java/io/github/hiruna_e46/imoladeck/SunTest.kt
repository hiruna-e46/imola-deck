package io.github.hiruna_e46.imoladeck

import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sunrise and sunset for 17 December (day 351) against reference times, allowing 6 minutes either way. */
class SunTest {
    private fun near(actual: Double, h: Int, m: Int) = abs(actual - (h * 60 + m)) <= 6.0

    private fun check(lat: Double, lon: Double, offsetMin: Double, riseH: Int, riseM: Int, setH: Int, setM: Int) {
        val t = Sun.times(351, offsetMin, lat, lon)
        assertNotNull(t)
        assertTrue("sunrise ${t!!.first}", near(t.first, riseH, riseM))
        assertTrue("sunset ${t.second}", near(t.second, setH, setM))
    }

    @Test fun london() = check(51.5074, -0.1278, 0.0, 8, 3, 15, 52)

    @Test fun newYork() = check(40.7128, -74.0060, -300.0, 7, 15, 16, 30)

    @Test fun sydney() = check(-33.8688, 151.2093, 660.0, 5, 38, 20, 3)

    @Test fun singapore() = check(1.3521, 103.8198, 480.0, 6, 59, 19, 2)

    @Test fun darkAtMidnightLightAtNoonInLondon() {
        assertTrue(Sun.isDark(351, 0, 0.0, 51.5074, -0.1278))
        assertFalse(Sun.isDark(351, 12 * 60, 0.0, 51.5074, -0.1278))
    }

    @Test fun polarNightAndMidnightSun() {
        // Longyearbyen, 78°N: no sunrise in December, no sunset in June.
        assertNull(Sun.times(351, 60.0, 78.22, 15.65))
        assertTrue(Sun.isDark(351, 12 * 60, 60.0, 78.22, 15.65))
        assertFalse(Sun.isDark(172, 0, 120.0, 78.22, 15.65))
    }
}
