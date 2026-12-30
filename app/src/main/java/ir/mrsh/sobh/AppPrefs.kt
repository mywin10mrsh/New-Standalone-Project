package ir.mrsh.sobh

import android.content.Context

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
    private const val ALARM_ADVANCE_MINUTES = "alarm_advance_minutes"
    const val DEFAULT_ALARM_ADVANCE_MINUTES = 60
    val ALARM_ADVANCE_OPTIONS = intArrayOf(30, 60)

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

    fun alarmAdvanceMinutes(context: Context): Int {
        val value = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(ALARM_ADVANCE_MINUTES, DEFAULT_ALARM_ADVANCE_MINUTES)
        return if (value in ALARM_ADVANCE_OPTIONS) value else DEFAULT_ALARM_ADVANCE_MINUTES
    }

    fun setAlarmAdvanceMinutes(context: Context, minutes: Int) {
        if (minutes !in ALARM_ADVANCE_OPTIONS) return
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt(ALARM_ADVANCE_MINUTES, minutes)
            .apply()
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
