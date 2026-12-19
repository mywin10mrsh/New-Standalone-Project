package ir.mrsh.sobh

import android.content.Context

object AppPrefs {
    const val FILE = "sobh_alarm_settings"
    const val LATITUDE = "latitude"
    const val LONGITUDE = "longitude"
    const val SOUND_URI = "sound_uri"

    fun storeLocation(context: Context, latitude: Double, longitude: Double) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(LATITUDE, latitude.toString())
            .putString(LONGITUDE, longitude.toString())
            .apply()
    }

    fun location(context: Context): Pair<Double, Double>? {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val lat = prefs.getString(LATITUDE, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(LONGITUDE, null)?.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }
}
