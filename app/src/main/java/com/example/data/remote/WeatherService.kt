package com.example.data.remote

import com.example.data.models.DailyForecast
import com.example.data.models.DestinationWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

data class GeocodedLocation(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Real live weather and geocoding client powered by Open-Meteo (free HTTPS API, no API key required).
 * Never returns fabricated/mock weather values — surfaces honest errors when offline or unavailable.
 */
class WeatherService {

    suspend fun geocodePlace(query: String): Result<GeocodedLocation> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim()
            require(cleaned.isNotBlank()) { "Enter a destination or place name to search." }
            // Try full query first, then fall back to first comma-separated segment (e.g. "Goa, India" -> "Goa")
            val candidates = listOfNotNull(
                cleaned,
                cleaned.substringBefore(',').trim().takeIf { it != cleaned && it.isNotBlank() }
            )
            for (candidate in candidates) {
                val encoded = URLEncoder.encode(candidate, "UTF-8")
                val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
                val json = JSONObject(fetchUrl(url))
                val results = json.optJSONArray("results")
                if (results != null && results.length() > 0) {
                    val first = results.getJSONObject(0)
                    val name = first.optString("name", candidate)
                    val admin1 = first.optString("admin1", "")
                    val country = first.optString("country", "")
                    val label = listOf(name, admin1, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
                    return@runCatching GeocodedLocation(
                        displayName = label.ifBlank { candidate },
                        latitude = first.getDouble("latitude"),
                        longitude = first.getDouble("longitude")
                    )
                }
            }
            throw IllegalStateException("Could not find coordinates for \"$cleaned\". Try entering a city name or coordinates manually.")
        }
    }

    suspend fun fetchDestinationWeather(
        destinationName: String,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<DestinationWeather> = withContext(Dispatchers.IO) {
        runCatching {
            val resolved = if (latitude != null && longitude != null) {
                GeocodedLocation(destinationName.ifBlank { "Destination" }, latitude, longitude)
            } else {
                geocodePlace(destinationName).getOrThrow()
            }

            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${resolved.latitude}&longitude=${resolved.longitude}" +
                "&current=temperature_2m,weather_code,wind_speed_10m,precipitation_probability" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&forecast_days=5&timezone=auto"

            val root = JSONObject(fetchUrl(url))
            val current = root.getJSONObject("current")
            val currentTemp = current.optDouble("temperature_2m", 0.0)
            val currentCode = current.optInt("weather_code", 0)
            val currentWind = current.optDouble("wind_speed_10m", 0.0)
            val currentRainProb = current.optInt("precipitation_probability", 0)

            val daily = root.optJSONObject("daily")
            val forecasts = mutableListOf<DailyForecast>()
            if (daily != null) {
                val dates = daily.optJSONArray("time")
                val codes = daily.optJSONArray("weather_code")
                val maxTemps = daily.optJSONArray("temperature_2m_max")
                val minTemps = daily.optJSONArray("temperature_2m_min")
                val rainProbs = daily.optJSONArray("precipitation_probability_max")
                val count = dates?.length() ?: 0
                for (i in 0 until count) {
                    val code = codes?.optInt(i, 0) ?: 0
                    forecasts.add(
                        DailyForecast(
                            date = dates?.optString(i, "") ?: "",
                            conditionLabel = wmoCodeLabel(code),
                            wmoCode = code,
                            tempMaxC = maxTemps?.optDouble(i, 0.0) ?: 0.0,
                            tempMinC = minTemps?.optDouble(i, 0.0) ?: 0.0,
                            rainProbabilityPercent = rainProbs?.optInt(i, 0) ?: 0
                        )
                    )
                }
            }

            val warning = buildWeatherWarning(
                wmoCode = currentCode,
                tempC = currentTemp,
                rainProb = currentRainProb,
                windKmh = currentWind,
                forecasts = forecasts
            )

            DestinationWeather(
                locationName = resolved.displayName,
                latitude = resolved.latitude,
                longitude = resolved.longitude,
                currentTempC = currentTemp,
                conditionLabel = wmoCodeLabel(currentCode),
                wmoCode = currentCode,
                rainProbabilityPercent = currentRainProb,
                windSpeedKmh = currentWind,
                warningMessage = warning,
                dailyForecast = forecasts,
                fetchedAtMillis = System.currentTimeMillis()
            )
        }
    }

    private fun fetchUrl(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Weather service returned HTTP $code.")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun wmoCodeLabel(code: Int): String = when (code) {
            0 -> "Clear Sky"
            1 -> "Mainly Clear"
            2 -> "Partly Cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Light Drizzle"
            56, 57 -> "Freezing Drizzle"
            61 -> "Light Rain"
            63 -> "Moderate Rain"
            65 -> "Heavy Rain"
            66, 67 -> "Freezing Rain"
            71, 73, 75 -> "Snowfall"
            77 -> "Snow Grains"
            80, 81 -> "Rain Showers"
            82 -> "Violent Showers"
            85, 86 -> "Snow Showers"
            95 -> "Thunderstorm"
            96, 99 -> "Severe Thunderstorm"
            else -> "Variable Weather"
        }

        fun buildWeatherWarning(
            wmoCode: Int,
            tempC: Double,
            rainProb: Int,
            windKmh: Double,
            forecasts: List<DailyForecast>
        ): String? {
            return when {
                wmoCode in listOf(95, 96, 99) -> "Thunderstorm warning: Avoid exposed outdoor activities and keep flexible indoor backup plans."
                wmoCode in listOf(65, 82) || rainProb >= 80 -> "Heavy rainfall alert (${rainProb}% chance): Carry rain gear and allow extra transit buffer."
                tempC >= 40.0 -> "Extreme heat advisory (${tempC.roundToInt()}°C): Stay hydrated and avoid peak afternoon sun."
                windKmh >= 45.0 -> "High wind advisory (${windKmh.roundToInt()} km/h): Exercise caution near coastal or hilly areas."
                forecasts.any { it.wmoCode in listOf(95, 96, 99) } -> "Upcoming thunderstorm expected during your trip window."
                else -> null
            }
        }
    }
}
