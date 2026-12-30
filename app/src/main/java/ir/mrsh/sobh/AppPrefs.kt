package ir.mrsh.sobh

import android.content.Context
import java.time.LocalDate

object AppPrefs {
    const val FILE = "sobh_alarm_settings"

    private const val HOME_LATITUDE = "home_latitude"
    private const val HOME_LONGITUDE = "home_longitude"
    private const val HOME_CITY_NAME = "home_city_name"
    private const val HOME_PROVINCE_NAME = "home_province_name"
    private const val TRAVEL_LATITUDE = "travel_latitude"
    private const val TRAVEL_LONGITUDE = "travel_longitude"
    private const val TRAVEL_CITY_NAME = "travel_city_name"
    private const val TRAVEL_PROVINCE_NAME = "travel_province_name"
    private const val TRAVEL_MODE = "travel_mode"
    const val SOUND_URI = "sound_uri"
    private const val ALARMS_ENABLED = "alarms_enabled"
    private const val TEST_ARMED = "test_armed"

    fun saveHomeLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        cityName: String? = null,
        provinceName: String? = null
    ) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(HOME_LATITUDE, latitude.toString())
            .putString(HOME_LONGITUDE, longitude.toString())
            .putBoolean(TRAVEL_MODE, false)
        if (cityName.isNullOrBlank()) editor.remove(HOME_CITY_NAME)
        else editor.putString(HOME_CITY_NAME, cityName)
        if (provinceName.isNullOrBlank()) editor.remove(HOME_PROVINCE_NAME)
        else editor.putString(HOME_PROVINCE_NAME, provinceName)
        editor.apply()
    }

    fun saveTravelLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        cityName: String? = null,
        provinceName: String? = null
    ) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(TRAVEL_LATITUDE, latitude.toString())
            .putString(TRAVEL_LONGITUDE, longitude.toString())
            .putBoolean(TRAVEL_MODE, true)
        if (cityName.isNullOrBlank()) editor.remove(TRAVEL_CITY_NAME)
        else editor.putString(TRAVEL_CITY_NAME, cityName)
        if (provinceName.isNullOrBlank()) editor.remove(TRAVEL_PROVINCE_NAME)
        else editor.putString(TRAVEL_PROVINCE_NAME, provinceName)
        editor.apply()
    }

    fun homeCityName(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(HOME_CITY_NAME, null)

    fun homeProvinceName(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(HOME_PROVINCE_NAME, null)

    fun travelCityName(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(TRAVEL_CITY_NAME, null)

    fun travelProvinceName(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(TRAVEL_PROVINCE_NAME, null)

    fun setHomeCityName(context: Context, cityName: String?) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        if (cityName.isNullOrBlank()) editor.remove(HOME_CITY_NAME)
        else editor.putString(HOME_CITY_NAME, cityName)
        editor.apply()
    }

    fun setTravelCityName(context: Context, cityName: String?) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        if (cityName.isNullOrBlank()) editor.remove(TRAVEL_CITY_NAME)
        else editor.putString(TRAVEL_CITY_NAME, cityName)
        editor.apply()
    }

    fun homeLocation(context: Context): Pair<Double, Double>? {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val lat = prefs.getString(HOME_LATITUDE, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(HOME_LONGITUDE, null)?.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    fun travelLocation(context: Context): Pair<Double, Double>? {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val lat = prefs.getString(TRAVEL_LATITUDE, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(TRAVEL_LONGITUDE, null)?.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    fun isTravelMode(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(TRAVEL_MODE, false)

    /**
     * Dey, Bahman and Esfand: 60 minutes; every other Solar Hijri month: 30 minutes.
     */
    fun alarmAdvanceMinutes(date: LocalDate): Int {
        val jalaliMonth = gregorianToJalali(
            date.year, date.monthValue, date.dayOfMonth
        ).second
        return if (jalaliMonth in 10..12) 60 else 30
    }

    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val monthOffsets = intArrayOf(
            0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334
        )
        val adjustedYear = if (gm > 2) gy + 1 else gy
        var days = 355666L +
            365L * gy +
            (adjustedYear + 3L) / 4L -
            (adjustedYear + 99L) / 100L +
            (adjustedYear + 399L) / 400L +
            gd +
            monthOffsets[gm - 1]

        var jy = -1595L + 33L * (days / 12053L)
        days %= 12053L
        jy += 4L * (days / 1461L)
        days %= 1461L

        if (days > 365L) {
            jy += (days - 1L) / 365L
            days = (days - 1L) % 365L
        }

        val jm: Int
        val jd: Int
        if (days < 186L) {
            jm = 1 + (days / 31L).toInt()
            jd = 1 + (days % 31L).toInt()
        } else {
            jm = 7 + ((days - 186L) / 30L).toInt()
            jd = 1 + ((days - 186L) % 30L).toInt()
        }
        return Triple(jy.toInt(), jm, jd)
    }

    fun areAlarmsEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(ALARMS_ENABLED, false)

    fun setAlarmsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(ALARMS_ENABLED, enabled)
            .apply()
    }

    fun isTestArmed(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getBoolean(TEST_ARMED, false)

    fun setTestArmed(context: Context, armed: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(TEST_ARMED, armed)
            .apply()
    }

    fun useHomeLocation(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putBoolean(TRAVEL_MODE, false)
            .apply()
    }

    fun location(context: Context): Pair<Double, Double>? {
        return if (isTravelMode(context)) {
            travelLocation(context) ?: homeLocation(context)
        } else {
            homeLocation(context)
        }
    }
}
