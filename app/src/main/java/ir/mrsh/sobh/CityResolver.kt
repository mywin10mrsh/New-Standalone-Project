package ir.mrsh.sobh

import android.content.Context
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class CityCoordinates(val latitude: Double, val longitude: Double)

object CityResolver {
    private const val OPEN_METEO_BASE = "https://geocoding-api.open-meteo.com/v1/search"
    private const val BIG_DATA_CLOUD_BASE = "https://api.bigdatacloud.net/data/reverse-geocode-client"

    /** Called only immediately after the user requests and the phone returns a live GPS/network fix. */
    fun lookupLiveLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        callback: (String?) -> Unit
    ) {
        Thread {
            val city = reverseWithNominatim(latitude, longitude)
                ?: reverseWithAndroidGeocoder(context, latitude, longitude)
                ?: reverseWithBigDataCloud(latitude, longitude)
            Handler(Looper.getMainLooper()).post { callback(city) }
        }.start()
    }

    /** Resolves a selected province/city pair into WGS84 coordinates. Internet is required once. */
    fun findCityCoordinates(
        city: String,
        province: String,
        callback: (CityCoordinates?) -> Unit
    ) {
        Thread {
            val result = try {
                searchOpenMeteo(city, province)
            } catch (_: Exception) {
                null
            }
            Handler(Looper.getMainLooper()).post { callback(result) }
        }.start()
    }

    /**
     * OpenStreetMap reverse lookup is used first because some Android builds ship
     * without a usable local geocoder backend.
     */
    private fun reverseWithNominatim(latitude: Double, longitude: Double): String? {
        val url = "https://nominatim.openstreetmap.org/reverse" +
            "?format=jsonv2&addressdetails=1&zoom=10" +
            "&lat=$latitude&lon=$longitude&accept-language=fa,en"
        val json = getJson(url) ?: return null
        val address = json.optJSONObject("address") ?: return null
        return firstNonBlank(
            address.optString("city"),
            address.optString("town"),
            address.optString("village"),
            address.optString("municipality"),
            address.optString("county"),
            address.optString("state")
        )
    }

    private fun reverseWithAndroidGeocoder(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String? {
        return try {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context.applicationContext, Locale("fa", "IR"))
            @Suppress("DEPRECATION")
            val results = geocoder.getFromLocation(latitude, longitude, 3)
            val address = results?.firstOrNull()
            address?.let {
                sequenceOf(it.locality, it.subLocality, it.subAdminArea, it.adminArea)
                    .firstOrNull { name -> !name.isNullOrBlank() }?.trim()
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Uses current, user-requested device coordinates only; never called with saved/manual points. */
    private fun reverseWithBigDataCloud(latitude: Double, longitude: Double): String? {
        val url = "$BIG_DATA_CLOUD_BASE?latitude=$latitude&longitude=$longitude&localityLanguage=fa"
        val json = getJson(url) ?: return null
        return firstNonBlank(
            json.optString("city"),
            json.optString("locality"),
            json.optString("principalSubdivision")
        )
    }

    private fun searchOpenMeteo(city: String, province: String): CityCoordinates? {
        val queries = listOf("$city, $province", city)
        for ((index, query) in queries.withIndex()) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "$OPEN_METEO_BASE?name=$encoded&count=100&language=fa&format=json&countryCode=IR"
            val results = getJson(url)?.optJSONArray("results") ?: continue
            val candidates = (0 until results.length()).mapNotNull { i -> results.optJSONObject(i) }

            val matching = candidates.filter { item ->
                item.optString("country_code").equals("IR", ignoreCase = true) &&
                    normalize(item.optString("name")) == normalize(city) &&
                    normalize(item.optString("admin1")) == normalize(province)
            }
            val selected = matching.firstOrNull() ?: if (index == 0) {
                candidates.firstOrNull { item ->
                    item.optString("country_code").equals("IR", ignoreCase = true) &&
                        normalize(item.optString("name")) == normalize(city)
                }
            } else null

            if (selected != null) {
                val lat = selected.optDouble("latitude", Double.NaN)
                val lon = selected.optDouble("longitude", Double.NaN)
                if (lat.isFinite() && lon.isFinite() && lat in 24.0..40.0 && lon in 43.0..64.0) {
                    return CityCoordinates(lat, lon)
                }
            }
        }
        return null
    }

    private fun normalize(value: String): String =
        value.trim().replace('ي', 'ی').replace('ك', 'ک')
            .replace("\u200c", "").replace(" ", "")

    private fun firstNonBlank(vararg values: String): String? =
        values.firstOrNull { it.isNotBlank() && it != "null" }?.trim()

    private fun getJson(url: String): JSONObject? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Language", "fa,en")
                setRequestProperty("User-Agent", "SobhAlarm/1.4.0 Android application")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}
