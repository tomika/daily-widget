package com.tomika.dailywidget

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.tomika.dailywidget.style.Forecast
import com.tomika.dailywidget.style.Place
import com.tomika.dailywidget.style.Sky
import com.tomika.dailywidget.style.WeatherDay
import com.tomika.dailywidget.style.WeatherHour
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Forecasts of Open-Meteo.com (CC BY 4.0), free of charge and without a key for non-commercial use.
 * Only the coordinates of the chosen place or the searched name are sent.
 */
object WeatherService {
    private const val TIMEOUT = 10_000
    private const val MAX_LENGTH = 512 * 1024

    fun download(place: Place, zone: ZoneId): String = get(Uri.parse("https://api.open-meteo.com/v1/forecast").buildUpon()
        .appendQueryParameter("latitude", place.latitude.toString()).appendQueryParameter("longitude", place.longitude.toString())
        .appendQueryParameter("hourly", "temperature_2m,weather_code,is_day")
        .appendQueryParameter("daily", "weather_code,temperature_2m_min,temperature_2m_max,precipitation_probability_max")
        .appendQueryParameter("forecast_days", "7").appendQueryParameter("timezone", zone.id).build())

    fun search(name: String, language: String): List<Pair<Place, String>> {
        val results = JSONObject(get(Uri.parse("https://geocoding-api.open-meteo.com/v1/search").buildUpon()
            .appendQueryParameter("name", name).appendQueryParameter("count", "10")
            .appendQueryParameter("language", language).build())).optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { results.getJSONObject(it) }.map {
            // Two decimals are about a kilometer, which is finer than any forecast.
            fun rounded(key: String) = Math.round(it.getDouble(key) * 100) / 100.0
            Place(it.getString("name"), rounded("latitude"), rounded("longitude")) to
                listOf("admin1", "country").map { key -> it.optString(key) }.filter(String::isNotEmpty).joinToString(", ")
        }.fold(emptyList()) { places, next ->
            // A town and its municipality are listed separately, although they look the same.
            if (places.any { it.first.name == next.first.name && it.second == next.second && near(it.first, next.first) }) places else places + next
        }
    }

    private fun near(one: Place, other: Place) =
        abs(one.latitude - other.latitude) < .2 && abs(one.longitude - other.longitude) < .2

    fun parse(json: String): Forecast {
        val root = JSONObject(json)
        val hourly = root.getJSONObject("hourly")
        val daily = root.getJSONObject("daily")
        fun JSONObject.values(key: String) = getJSONArray(key)
        fun rows(of: JSONObject, vararg required: String) =
            (0 until of.values("time").length()).filter { index -> required.none { of.values(it).isNull(index) } }
        return Forecast(rows(hourly, "temperature_2m", "weather_code").map {
            WeatherHour(LocalDateTime.parse(hourly.values("time").getString(it)), hourly.values("temperature_2m").getDouble(it),
                Sky.of(hourly.values("weather_code").getInt(it)), hourly.values("is_day").optInt(it, 1) == 0)
        }, rows(daily, "weather_code", "temperature_2m_min", "temperature_2m_max").map {
            val rain = daily.values("precipitation_probability_max")
            WeatherDay(LocalDate.parse(daily.values("time").getString(it)), Sky.of(daily.values("weather_code").getInt(it)),
                daily.values("temperature_2m_min").getDouble(it), daily.values("temperature_2m_max").getDouble(it),
                if (rain.isNull(it)) null else rain.getInt(it))
        })
    }

    private fun get(uri: Uri): String {
        val connection = URL(uri.toString()).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT
            connection.readTimeout = TIMEOUT
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use { stream ->
                val bytes = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    bytes.write(buffer, 0, count)
                    if (bytes.size() > MAX_LENGTH) throw IOException("Response too long")
                }
                bytes.toString("UTF-8")
            }
        } finally { connection.disconnect() }
    }
}

/** The last downloaded forecast. */
object WeatherStore {
    private const val PREFS = "weather"
    private const val JSON = "json"
    private const val PLACE = "place"
    private const val TIME = "time"
    private val FRESH = Duration.ofMinutes(55)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** The times of a forecast are local, so it does not outlive a change of the zone either. */
    private fun key(place: Place, zone: ZoneId) = "${place.latitude};${place.longitude};${zone.id}"

    fun save(context: Context, place: Place, zone: ZoneId, json: String, now: Instant = Instant.now()) = prefs(context).edit {
        putString(JSON, json)
        putString(PLACE, key(place, zone))
        putLong(TIME, now.toEpochMilli())
    }

    fun load(context: Context, place: Place, zone: ZoneId): Forecast? {
        val prefs = prefs(context)
        if (prefs.getString(PLACE, null) != key(place, zone)) return null
        return prefs.getString(JSON, null)?.let { runCatching { WeatherService.parse(it) }.getOrNull() }
    }

    fun fresh(context: Context, place: Place, zone: ZoneId, now: Instant = Instant.now()): Boolean {
        val prefs = prefs(context)
        val age = Duration.between(Instant.ofEpochMilli(prefs.getLong(TIME, 0)), now)
        return prefs.getString(PLACE, null) == key(place, zone) && !age.isNegative && age < FRESH
    }
}
