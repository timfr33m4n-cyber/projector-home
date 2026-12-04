package com.projectorhome.launcher

import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale

class Place(val name: String, val detail: String, val lat: Double, val lon: Double) {
    fun label(): String = if (detail.isEmpty()) name else "$name, $detail"
}

class WeatherDay(val date: String, val code: Int, val max: Int, val min: Int)

class WeatherReport(val tempNow: Int, val codeNow: Int, val days: List<WeatherDay>)

/** Weather from Open-Meteo: free, no account or key needed. */
object Weather {

    fun search(query: String): List<Place> {
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=15&language=en&format=json&name=" +
            URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(Http.get(url))
        val results = json.optJSONArray("results") ?: return emptyList()
        val places = ArrayList<Place>()
        for (i in 0 until results.length()) {
            val o = results.getJSONObject(i)
            val detail = listOf(o.optString("admin1"), o.optString("country"))
                .filter { it.isNotEmpty() }
                .joinToString(", ")
            places.add(Place(o.getString("name"), detail, o.getDouble("latitude"), o.getDouble("longitude")))
        }
        return places
    }

    fun fetchJson(lat: Double, lon: Double, fahrenheit: Boolean): String {
        val unit = if (fahrenheit) "&temperature_unit=fahrenheit" else ""
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=4%s",
            lat, lon, unit
        )
        return Http.get(url)
    }

    fun parse(jsonText: String): WeatherReport? = try {
        val j = JSONObject(jsonText)
        val current = j.getJSONObject("current")
        val daily = j.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val maxes = daily.getJSONArray("temperature_2m_max")
        val mins = daily.getJSONArray("temperature_2m_min")
        val days = ArrayList<WeatherDay>()
        for (i in 0 until times.length()) {
            days.add(
                WeatherDay(
                    times.getString(i),
                    codes.getInt(i),
                    Math.round(maxes.getDouble(i)).toInt(),
                    Math.round(mins.getDouble(i)).toInt()
                )
            )
        }
        WeatherReport(
            Math.round(current.getDouble("temperature_2m")).toInt(),
            current.getInt("weather_code"),
            days
        )
    } catch (e: Exception) {
        null
    }

    fun icon(code: Int): String = when (code) {
        0 -> "☀️"
        1 -> "🌤"
        2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫"
        in 51..57 -> "🌦"
        in 61..67 -> "🌧"
        in 71..77 -> "🌨"
        in 80..82 -> "🌦"
        85, 86 -> "🌨"
        in 95..99 -> "⛈"
        else -> "🌡"
    }

    fun describe(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..65 -> "Rain"
        66, 67 -> "Freezing rain"
        in 71..75 -> "Snow"
        77 -> "Snow grains"
        in 80..82 -> "Showers"
        85, 86 -> "Snow showers"
        in 95..99 -> "Thunderstorms"
        else -> ""
    }

    fun dayName(isoDate: String): String = try {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
        if (date == null) isoDate else SimpleDateFormat("EEE", Locale.getDefault()).format(date)
    } catch (e: Exception) {
        isoDate
    }
}
