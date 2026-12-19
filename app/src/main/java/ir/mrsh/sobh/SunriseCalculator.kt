package ir.mrsh.sobh

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Offline sunrise calculation using the Tehran Institute of Geophysics convention:
 * apparent solar centre at -0.8333 degrees (solar semidiameter + atmospheric refraction).
 * Solar declination and equation of time use the apparent-Sun/Meeus expressions.
 */
object SunriseCalculator {
    private const val SUNRISE_ALTITUDE_DEG = -0.8333
    private const val RAD = PI / 180.0
    private const val DEG = 180.0 / PI

    private data class SolarState(val declinationDeg: Double, val equationOfTimeMinutes: Double)

    fun sunrise(
        date: LocalDate,
        latitudeDeg: Double,
        longitudeDeg: Double,
        zone: ZoneId
    ): ZonedDateTime? {
        if (latitudeDeg !in -90.0..90.0 || longitudeDeg !in -180.0..180.0) return null

        // Iterate because the Sun's apparent coordinates vary slightly between noon and sunrise.
        var localMinutes = 720.0
        repeat(8) {
            val localDateTime = LocalDateTime.of(date, java.time.LocalTime.MIDNIGHT)
                .plusNanos((localMinutes * 60_000_000_000.0).toLong())
            val instant = localDateTime.atZone(zone).toInstant()
            val state = solarState(julianDay(instant))
            val latitude = latitudeDeg * RAD
            val declination = state.declinationDeg * RAD
            val numerator = sin(SUNRISE_ALTITUDE_DEG * RAD) -
                sin(latitude) * sin(declination)
            val denominator = cos(latitude) * cos(declination)
            if (kotlin.math.abs(denominator) < 1e-12) return null
            val cosHourAngle = numerator / denominator
            if (cosHourAngle < -1.0 || cosHourAngle > 1.0) return null

            val hourAngleDeg = acos(cosHourAngle) * DEG
            val offsetMinutes = zone.rules.getOffset(instant).totalSeconds / 60.0
            localMinutes = 720.0 - 4.0 * longitudeDeg -
                state.equationOfTimeMinutes + offsetMinutes - 4.0 * hourAngleDeg
        }

        val roundedMinutes = localMinutes.roundToLong()
        val localSunrise = LocalDateTime.of(date, java.time.LocalTime.MIDNIGHT)
            .plusMinutes(roundedMinutes)
        return localSunrise.atZone(zone)
    }

    private fun julianDay(instant: Instant): Double {
        return 2_440_587.5 +
            instant.epochSecond / 86_400.0 +
            instant.nano / 86_400_000_000_000.0
    }

    private fun solarState(julianDay: Double): SolarState {
        val t = (julianDay - 2_451_545.0) / 36_525.0

        val meanLongitudeDeg = normalizeDegrees(
            280.46646 + t * (36_000.76983 + t * 0.0003032)
        )
        val meanAnomalyDeg = normalizeDegrees(
            357.52911 + t * (35_999.05029 - 0.0001537 * t)
        )
        val meanAnomaly = meanAnomalyDeg * RAD
        val meanLongitude = meanLongitudeDeg * RAD
        val eccentricity = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        val equationOfCentre =
            sin(meanAnomaly) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(2.0 * meanAnomaly) * (0.019993 - 0.000101 * t) +
            sin(3.0 * meanAnomaly) * 0.000289

        val trueLongitude = meanLongitudeDeg + equationOfCentre
        val omega = (125.04 - 1934.136 * t) * RAD
        val apparentLongitude = (trueLongitude - 0.00569 - 0.00478 * sin(omega)) * RAD

        val seconds = 21.448 - t * (46.8150 + t * (0.00059 - t * 0.001813))
        val meanObliquityDeg = 23.0 + (26.0 + seconds / 60.0) / 60.0
        val obliquity = (meanObliquityDeg + 0.00256 * cos(omega)) * RAD

        val declination = asin(sin(obliquity) * sin(apparentLongitude)) * DEG

        val y = tan(obliquity / 2.0) * tan(obliquity / 2.0)
        val equationRadians =
            y * sin(2.0 * meanLongitude) -
            2.0 * eccentricity * sin(meanAnomaly) +
            4.0 * eccentricity * y * sin(meanAnomaly) * cos(2.0 * meanLongitude) -
            0.5 * y * y * sin(4.0 * meanLongitude) -
            1.25 * eccentricity * eccentricity * sin(2.0 * meanAnomaly)

        val equationMinutes = 4.0 * equationRadians * DEG
        return SolarState(declination, equationMinutes)
    }

    private fun normalizeDegrees(value: Double): Double {
        return ((value % 360.0) + 360.0) % 360.0
    }
}
