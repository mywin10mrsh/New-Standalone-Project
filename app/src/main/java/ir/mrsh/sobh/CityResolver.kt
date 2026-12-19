package ir.mrsh.sobh

import android.content.Context
import android.location.Geocoder
import android.os.Handler
import android.os.Looper
import java.util.Locale

/** Resolves saved GPS or manually entered coordinates to a Persian locality name. */
object CityResolver {
    fun lookup(
        context: Context,
        latitude: Double,
        longitude: Double,
        callback: (String?) -> Unit
    ) {
        val appContext = context.applicationContext
        Thread {
            val city = try {
                if (!Geocoder.isPresent()) {
                    null
                } else {
                    val geocoder = Geocoder(appContext, Locale("fa", "IR"))
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(latitude, longitude, 3)
                    val address = addresses?.firstOrNull()
                    address?.let {
                        sequenceOf(
                            it.locality,
                            it.subLocality,
                            it.subAdminArea,
                            it.adminArea
                        ).firstOrNull { value -> !value.isNullOrBlank() }?.trim()
                    }
                }
            } catch (_: Exception) {
                null
            }
            Handler(Looper.getMainLooper()).post { callback(city) }
        }.start()
    }
}
