package ir.mrsh.sobh

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Institute of Geophysics, University of Tehran sunrise calculation.
 *
 * This ports the Institute's published/programmed Tehran method:
 * - Meeus apparent solar position (including nutation and aberration).
 * - Apparent solar centre at -0.8333 degrees for sunrise.
 * - Solar coordinates and equation of time re-evaluated three times at the
 *   event's own instant.
 * The Tehran method's raw event times are UT minutes of the UTC civil date.
 */
object SunriseCalculator {
    private const val SUNRISE_ALTITUDE_DEG = -0.8333
    private const val RAD = PI / 180.0
    private const val J2000_EPOCH_DAY = 10_957L

    private data class SolarState(
        val declinationRadians: Double,
        val equationOfTimeMinutes: Double
    )

    fun sunrise(
        date: LocalDate,
        latitudeDeg: Double,
        longitudeDeg: Double,
        zone: ZoneId
    ): ZonedDateTime? {
        if (latitudeDeg !in -90.0..90.0 || longitudeDeg !in -180.0..180.0) {
            return null
        }

        // The Tehran calculation is expressed in minutes from UTC midnight.
        // Search adjacent UTC dates, then select the event that belongs to the
        // requested local date (important for time zones on either side of UTC).
        return listOf(date.minusDays(1), date, date.plusDays(1))
            .mapNotNull { utcDate ->
                sunriseOnUtcDate(utcDate, latitudeDeg, longitudeDeg)
            }
            .firstOrNull { it.atZone(zone).toLocalDate() == date }
            ?.atZone(zone)
    }

    private fun sunriseOnUtcDate(
        utcDate: LocalDate,
        latitudeDeg: Double,
        longitudeDeg: Double
    ): java.time.Instant? {
        val d0 = (utcDate.toEpochDay() - J2000_EPOCH_DAY).toDouble() - 0.5
        fun sunAt(minutesFromUtcMidnight: Double) =
            meeusApparentSun(d0 + minutesFromUtcMidnight / 1440.0)

        var noon = 720.0 - 4.0 * longitudeDeg
        repeat(3) {
            noon = 720.0 - 4.0 * longitudeDeg - sunAt(noon).equationOfTimeMinutes
        }

        val latitude = latitudeDeg * RAD
        val sinLatitude = sin(latitude)
        val cosLatitude = cos(latitude)
        var eventMinutes = noon - 360.0

        repeat(3) {
            val sun = sunAt(eventMinutes)
            val denominator = cosLatitude * cos(sun.declinationRadians)
            if (abs(denominator) < 1e-14) return null

            val cosineHourAngle =
                (sin(SUNRISE_ALTITUDE_DEG * RAD) -
                    sinLatitude * sin(sun.declinationRadians)) / denominator

            if (cosineHourAngle < -1.0 || cosineHourAngle > 1.0) return null

            // sign = -1 for sunrise, exactly as the Institute's event equation.
            eventMinutes = 720.0 - 4.0 * longitudeDeg -
                sun.equationOfTimeMinutes -
                (4.0 * acos(cosineHourAngle)) / RAD
        }

        val roundedMinutes = eventMinutes.roundToLong()
        return utcDate.atStartOfDay(ZoneOffset.UTC).toInstant()
            .plusSeconds(roundedMinutes * 60L)
    }

    /** Meeus apparent Sun, matching the Institute method's solar-position routine. */
    private fun meeusApparentSun(daysFromJ2000: Double): SolarState {
        val t = daysFromJ2000 / 36525.0

        val meanLongitudeDeg = wrap360(
            280.46646 + t * (36000.76983 + 0.0003032 * t)
        )
        val meanAnomaly = (357.52911 + t * (35999.05029 - 0.0001537 * t)) * RAD

        val equationOfCentre =
            (1.914602 - t * (0.004817 + 0.000014 * t)) * sin(meanAnomaly) +
            (0.019993 - 0.000101 * t) * sin(2.0 * meanAnomaly) +
            0.000289 * sin(3.0 * meanAnomaly)

        val omega = (125.04 - 1934.136 * t) * RAD
        val meanObliquityArcsec =
            21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))
        val meanObliquityDeg = 23.0 + (26.0 + meanObliquityArcsec / 60.0) / 60.0

        val meanLongitudeNutation = (280.4665 + 36000.7698 * t) * RAD
        val moonMeanLongitude = (218.3165 + 481267.8813 * t) * RAD

        // Nutation in longitude and obliquity (arcseconds -> degrees).
        val deltaPsi =
            (-17.2 * sin(omega) -
                1.32 * sin(2.0 * meanLongitudeNutation) -
                0.23 * sin(2.0 * moonMeanLongitude) +
                0.21 * sin(2.0 * omega)) / 3600.0

        val deltaEpsilon =
            (9.2 * cos(omega) +
                0.57 * cos(2.0 * meanLongitudeNutation) +
                0.1 * cos(2.0 * moonMeanLongitude) -
                0.09 * cos(2.0 * omega)) / 3600.0

        val apparentLongitude = (
            meanLongitudeDeg + equationOfCentre - 0.00569 + deltaPsi
        ) * RAD
        val trueObliquity = (meanObliquityDeg + deltaEpsilon) * RAD

        val rightAscensionDeg = wrap360(
            kotlin.math.atan2(
                cos(trueObliquity) * sin(apparentLongitude),
                cos(apparentLongitude)
            ) / RAD
        )
        val declination = asin(sin(trueObliquity) * sin(apparentLongitude))

        val equationOfTimeAngleDeg =
            meanLongitudeDeg - 0.0057183 - rightAscensionDeg +
                deltaPsi * cos(trueObliquity)
        val equationOfTimeMinutes =
            (wrapSigned180(equationOfTimeAngleDeg) * 4.0)

        return SolarState(declination, equationOfTimeMinutes)
    }

    private fun wrap360(value: Double): Double =
        ((value % 360.0) + 360.0) % 360.0

    private fun wrapSigned180(value: Double): Double =
        wrap360(value + 180.0) - 180.0
}
