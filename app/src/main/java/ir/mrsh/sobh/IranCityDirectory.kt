package ir.mrsh.sobh

import android.content.Context
import org.json.JSONObject

data class IranProvinceChoice(val id: Int, val name: String)

/** Reads the bundled 31-province / 1,481-city directory from app assets. */
object IranCityDirectory {
    @Volatile
    private var cachedProvinces: List<IranProvinceChoice>? = null

    @Volatile
    private var cachedCities: Map<Int, List<String>>? = null

    @Synchronized
    private fun load(context: Context) {
        if (cachedProvinces != null && cachedCities != null) return

        val json = context.assets.open("iran-provinces-cities.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(json)

        val provincesJson = root.getJSONArray("provinces")
        val provinces = ArrayList<IranProvinceChoice>(provincesJson.length())
        for (i in 0 until provincesJson.length()) {
            val item = provincesJson.getJSONObject(i)
            provinces += IranProvinceChoice(item.getInt("id"), item.getString("name"))
        }

        val citiesJson = root.getJSONArray("cities")
        val cities = HashMap<Int, List<String>>()
        for (i in 0 until citiesJson.length()) {
            val item = citiesJson.getJSONObject(i)
            val provinceId = item.getInt("provinceId")
            val cityNamesJson = item.getJSONArray("cities")
            val names = ArrayList<String>(cityNamesJson.length())
            for (j in 0 until cityNamesJson.length()) names += cityNamesJson.getString(j)
            cities[provinceId] = names
        }

        cachedProvinces = provinces
        cachedCities = cities
    }

    fun provinces(context: Context): List<IranProvinceChoice> {
        load(context)
        return cachedProvinces.orEmpty()
    }

    fun cities(context: Context, provinceId: Int): List<String> {
        load(context)
        return cachedCities?.get(provinceId).orEmpty()
    }
}
