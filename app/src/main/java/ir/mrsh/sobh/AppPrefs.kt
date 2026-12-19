package ir.mrsh.sobh

import android.content.Context

object AppPrefs {
    const val FILE = "sobh_alarm_settings"

    private const val HOME_LATITUDE = "home_latitude"
    private const val HOME_LONGITUDE = "home_longitude"
    private const val TRAVEL_LATITUDE = "travel_latitude"
    private const val TRAVEL_LONGITUDE = "travel_longitude"
    private const val TRAVEL_MODE = "travel_mode"
    const val SOUND_URI = "sound_uri"
    private const val ALARMS_ENABLED = "alarms_enabled"
    private const val TEST_ARMED = "test_armed"

    fun saveHomeLocation(context: Context, latitude: Double, longitude: Double) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(HOME_LATITUDE, latitude.toString())
            .putString(HOME_LONGITUDE, longitude.toString())
            .putBoolean(TRAVEL_MODE, false)
            .apply()
    }

    fun saveTravelLocation(context: Context, latitude: Double, longitude: Double) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(TRAVEL_LATITUDE, latitude.toString())
            .putString(TRAVEL_LONGITUDE, longitude.toString())
            .putBoolean(TRAVEL_MODE, true)
            .apply()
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
