package org.fossify.calendar.helpers

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import org.fossify.calendar.R
import org.fossify.calendar.extensions.config
import org.fossify.calendar.jobs.PlannerWeatherWorker
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlin.math.roundToInt

/** No GPS, analytics or account: only the search string and chosen city coordinates go to Open-Meteo. */
object PlannerWeather {
    const val LICENSE_URL = "https://open-meteo.com/en/license"
    const val HOUR_MS = 60L * 60 * 1000
    private const val RETRY_MS = 15L * 60 * 1000
    private const val PERIODIC = "weekplanner-weather-hourly"
    private const val IMMEDIATE = "weekplanner-weather-now"
    private const val PLACE = "place"
    private const val CACHE = "cache"
    private const val ATTEMPT = "attempt"
    private const val FAILED = "failed"
    private val requestLock = Any()

    data class Place(val id: Long, val label: String, val latitude: Double, val longitude: Double) {
        fun valid() = label.isNotBlank() && latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

        fun toJson() = JSONObject().put("id", id).put("label", label)
            .put("latitude", latitude).put("longitude", longitude)

        companion object {
            fun fromJson(json: JSONObject) = Place(
                json.getLong("id"), json.getString("label"), json.getDouble("latitude"), json.getDouble("longitude")
            ).takeIf { it.valid() }
        }
    }

    data class Snapshot(val placeId: Long, val celsius: Double, val weatherCode: Int, val fetchedAt: Long) {
        fun isFresh(now: Long) = now >= fetchedAt && now - fetchedAt < HOUR_MS
        fun temperature(fahrenheit: Boolean) = (if (fahrenheit) celsius * 9.0 / 5.0 + 32 else celsius).roundToInt()
    }

    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("weekplanner_weather", Context.MODE_PRIVATE)

    fun selectedPlace(context: Context): Place? = runCatching {
        val json = preferences(context).getString(PLACE, null) ?: return null
        Place.fromJson(JSONObject(json))
    }.getOrNull()

    fun snapshot(context: Context): Snapshot? = runCatching {
        val place = selectedPlace(context) ?: return null
        val raw = preferences(context).getString(CACHE, null) ?: return null
        val json = JSONObject(raw)
        Snapshot(json.getLong("placeId"), json.getDouble("celsius"), json.getInt("weatherCode"), json.getLong("fetchedAt"))
            .takeIf { it.placeId == place.id && it.celsius.isFinite() && it.celsius in -150.0..100.0 }
    }.getOrNull()

    fun selectPlace(context: Context, place: Place) {
        require(place.valid())
        val prefs = preferences(context)
        val changed = selectedPlace(context) != place
        if (changed) {
            prefs.edit().putString(PLACE, place.toJson().toString()).remove(CACHE).remove(ATTEMPT).remove(FAILED).apply()
        }
        ensureScheduled(context, replaceImmediate = changed)
    }

    fun clearPlace(context: Context) {
        preferences(context).edit().remove(PLACE).remove(CACHE).remove(ATTEMPT).remove(FAILED).apply()
        ensureScheduled(context)
    }

    fun ensureScheduled(context: Context, replaceImmediate: Boolean = false) {
        val app = context.applicationContext
        val manager = WorkManager.getInstance(app)
        if (!app.config.plannerShowWeather || selectedPlace(app) == null) {
            manager.cancelUniqueWork(PERIODIC)
            manager.cancelUniqueWork(IMMEDIATE)
            return
        }
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        manager.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            // Check at half-hour intervals, but the shared cache prevents more than
            // one successful weather request per hour for a location.
            PeriodicWorkRequestBuilder<PlannerWeatherWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints).build()
        )
        if (needsRefresh(app)) {
            manager.enqueueUniqueWork(IMMEDIATE, if (replaceImmediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<PlannerWeatherWorker>().setConstraints(constraints).build())
        }
    }

    private fun needsRefresh(context: Context): Boolean {
        val now = System.currentTimeMillis()
        if (snapshot(context)?.isFresh(now) == true) return false
        val lastAttempt = preferences(context).getLong(ATTEMPT, 0L)
        return now < lastAttempt || now - lastAttempt >= RETRY_MS
    }

    /** Runs on a Worker, never on the main thread. The two jobs share a throttle and a cache. */
    fun refresh(context: Context): Boolean = synchronized(requestLock) {
        if (!context.config.plannerShowWeather) return@synchronized false
        val place = selectedPlace(context) ?: return@synchronized false
        if (!needsRefresh(context)) return@synchronized false
        val prefs = preferences(context)
        prefs.edit().putLong(ATTEMPT, System.currentTimeMillis()).remove(FAILED).apply()
        try {
            val url = Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
                .appendQueryParameter("latitude", place.latitude.toString())
                .appendQueryParameter("longitude", place.longitude.toString())
                .appendQueryParameter("current", "temperature_2m,weather_code")
                .appendQueryParameter("temperature_unit", "celsius")
                .appendQueryParameter("forecast_days", "1").build().toString()
            val current = getJson(url).getJSONObject("current")
            val temp = current.getDouble("temperature_2m")
            require(temp.isFinite() && temp in -150.0..100.0)
            val code = current.getInt("weather_code")
            // Ignore results that finish after the user changes city or switches weather off.
            if (selectedPlace(context) != place || !context.config.plannerShowWeather) return@synchronized false
            val cache = JSONObject().put("placeId", place.id).put("celsius", temp)
                .put("weatherCode", code).put("fetchedAt", System.currentTimeMillis())
            prefs.edit().putString(CACHE, cache.toString()).remove(FAILED).apply()
            true
        } catch (_: Exception) {
            // Leave previous data available and labelled cached; do not break calendar/launcher.
            if (selectedPlace(context) == place && context.config.plannerShowWeather) {
                prefs.edit().putBoolean(FAILED, true).apply()
            }
            false
        }
    }

    /** Explicit, user-initiated search. No automatic geocoding of the device's position. */
    fun search(query: String): List<Place> {
        val value = query.trim()
        if (value.length < 2) return emptyList()
        val url = Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
            .appendQueryParameter("name", value.take(120))
            .appendQueryParameter("count", "10")
            .appendQueryParameter("language", Locale.getDefault().language.ifBlank { "en" })
            .appendQueryParameter("format", "json").build().toString()
        val results = getJson(url).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { index ->
            runCatching {
                val item = results.getJSONObject(index)
                val label = listOf(item.optString("name"), item.optString("admin1"), item.optString("country"))
                    .filter { it.isNotBlank() }.distinct().joinToString(", ")
                Place(item.getLong("id"), label, item.getDouble("latitude"), item.getDouble("longitude"))
                    .takeIf { it.valid() }
            }.getOrNull()
        }.distinctBy { it.id }
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) throw IOException("Weather service HTTP error")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                val result = StringBuilder()
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (result.length + count > 256 * 1024) throw IOException("Weather response too large")
                    result.append(buffer, 0, count)
                }
                result.toString()
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    fun summary(context: Context): String {
        if (selectedPlace(context) == null) return context.getString(R.string.planner_weather_choose_location)
        val snapshot = snapshot(context) ?: return context.getString(
            if (preferences(context).getBoolean(FAILED, false)) R.string.planner_weather_unavailable else R.string.planner_weather_waiting
        )
        val fahrenheit = context.config.plannerWeatherFahrenheit
        val temp = context.getString(
            if (fahrenheit) R.string.planner_weather_temperature_f else R.string.planner_weather_temperature_c,
            snapshot.temperature(fahrenheit)
        )
        val condition = context.getString(conditionResource(snapshot.weatherCode))
        val summary = context.getString(R.string.planner_weather_summary, temp, condition)
        return if (snapshot.isFresh(System.currentTimeMillis())) summary else context.getString(R.string.planner_weather_stale, summary)
    }

    internal fun conditionResource(code: Int): Int = when (code) {
        0 -> R.string.planner_weather_clear
        1, 2 -> R.string.planner_weather_partly_cloudy
        3 -> R.string.planner_weather_cloudy
        45, 48 -> R.string.planner_weather_fog
        51, 53, 55 -> R.string.planner_weather_drizzle
        56, 57 -> R.string.planner_weather_freezing_drizzle
        61, 63, 65 -> R.string.planner_weather_rain
        66, 67 -> R.string.planner_weather_freezing_rain
        71, 73, 75, 77 -> R.string.planner_weather_snow
        80, 81, 82 -> R.string.planner_weather_showers
        85, 86 -> R.string.planner_weather_snow_showers
        95, 96, 99 -> R.string.planner_weather_thunderstorm
        else -> R.string.planner_weather_unknown
    }
}
