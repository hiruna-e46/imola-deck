package io.github.hiruna_e46.imoladeck

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Sunrise and sunset maths. */
object Sun {
    /** How long before sunrise and after sunset the day look stays on, in minutes. */
    private const val TWILIGHT = 10.0
    private const val DAY = 1440.0

    /**
     * Whether it is dark at [minutes] after local midnight on [dayOfYear] (1 to 366), at a place given
     * in decimal degrees (north and east positive). [offsetMinutes] is the clock's offset from UTC,
     * daylight saving included. Dark runs from 10 minutes after sunset until 10 minutes before sunrise.
     */
    fun isDark(dayOfYear: Int, minutes: Int, offsetMinutes: Double, lat: Double, lon: Double): Boolean {
        val ha = hourAngle(dayOfYear, lat)
        if (ha <= 0.0) return true // polar night: the sun does not rise today
        if (ha >= 180.0) return false // midnight sun: it does not set
        val rise = 720 - 4 * (lon + ha) - eqTime(dayOfYear) + offsetMinutes
        val light = 8 * ha + 2 * TWILIGHT
        if (light >= DAY) return false
        // Time since the day look came on, wrapped into one day. This keeps working where the clock is
        // far from solar time and sunrise or sunset lands on the other side of midnight.
        val sinceLight = ((minutes - (rise - TWILIGHT)) % DAY + DAY) % DAY
        return sinceLight >= light
    }

    /**
     * Sunrise and sunset in minutes after local midnight, or null when the sun stays up or down all
     * day. Uses NOAA's general solar position equations
     * (https://gml.noaa.gov/grad/solcalc/solareqns.PDF), accurate to a few minutes.
     */
    fun times(dayOfYear: Int, offsetMinutes: Double, lat: Double, lon: Double): Pair<Double, Double>? {
        val ha = hourAngle(dayOfYear, lat)
        if (ha <= 0.0 || ha >= 180.0) return null
        val noon = 720 - 4 * lon - eqTime(dayOfYear) + offsetMinutes
        return (noon - 4 * ha) to (noon + 4 * ha)
    }

    private fun yearAngle(dayOfYear: Int) = 2 * PI / 365 * (dayOfYear - 1)

    /** Equation of time in minutes. */
    private fun eqTime(dayOfYear: Int): Double {
        val g = yearAngle(dayOfYear)
        return 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
    }

    /** Half the length of the day as an angle in degrees: 0 when the sun stays down, 180 when it stays up. */
    private fun hourAngle(dayOfYear: Int, latDegrees: Double): Double {
        val g = yearAngle(dayOfYear)
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) +
            0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val lat = Math.toRadians(latDegrees.coerceIn(-89.0, 89.0))
        val cosHa = cos(Math.toRadians(90.833)) / (cos(lat) * cos(decl)) - tan(lat) * tan(decl)
        return Math.toDegrees(acos(cosHa.coerceIn(-1.0, 1.0)))
    }
}
