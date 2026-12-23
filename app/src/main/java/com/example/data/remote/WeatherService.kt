package com.example.data.remote

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.example.data.models.DailyForecast
import com.example.data.models.DestinationWeather
import com.example.utils.TravelFinanceCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class GeocodedLocation(
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val name: String = displayName,
    val state: String = "",
    val country: String = ""
) {
    val subtitle: String
        get() = listOf(state, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

/**
 * Place lookup (Android Geocoder first, up to 5 results, falling back to Open-Meteo count=10)
 * and live weather forecast client powered by Open-Meteo (free HTTPS API, no API key required).
 * Never returns fabricated/mock values — surfaces honest errors when offline or unavailable.
 */
open class WeatherService(
    private val appContext: Context? = null
) {

    open suspend fun searchPlaces(
        query: String,
        biasLatitude: Double? = null,
        biasLongitude: Double? = null
    ): Result<List<GeocodedLocation>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = query.trim()
            require(cleaned.isNotBlank()) { "Enter a destination or place name to search." }

            // 1. Try Android platform Geocoder first (up to 5 results, off the main thread)
            val platformResults = lookupWithAndroidGeocoder(cleaned)

            // 2. Fall back to Open-Meteo Geocoding with count=10 when Geocoder is unavailable or empty
            val rawResults = if (platformResults.isNotEmpty()) {
                platformResults
            } else {
                lookupWithOpenMeteo(cleaned)
            }

            if (rawResults.isEmpty()) {
                throw IllegalStateException("No matching places found for \"$cleaned\". Try adding state or country.")
            }

            val deduped = rawResults.distinctBy { loc ->
                val keyName = loc.name.trim().lowercase(Locale.US)
                val keyState = loc.state.trim().lowercase(Locale.US)
                val keyCountry = loc.country.trim().lowercase(Locale.US)
                val latKey = (loc.latitude * 100).roundToInt()
                val lonKey = (loc.longitude * 100).roundToInt()
                "$keyName|$keyState|$keyCountry|$latKey|$lonKey"
            }

            if (biasLatitude != null && biasLongitude != null &&
                biasLatitude in -90.0..90.0 && biasLongitude in -180.0..180.0
            ) {
                deduped.sortedBy { loc ->
                    TravelFinanceCalculator.haversineDistanceKm(
                        biasLatitude, biasLongitude, loc.latitude, loc.longitude
                    )
                }
            } else {
                deduped
            }
        }
    }

    private suspend fun lookupWithAndroidGeocoder(query: String): List<GeocodedLocation> {
        val ctx = appContext ?: return emptyList()
        if (!runCatching { Geocoder.isPresent() }.getOrDefault(false)) return emptyList()

        val geocoder = runCatching { Geocoder(ctx, Locale.US) }.getOrNull() ?: return emptyList()
        val addresses: List<Address> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(6_000L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocationName(
                            query,
                            5,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(results: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(results.toList())
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(emptyList())
                                }
                            }
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                }
            }.orEmpty()
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, 5).orEmpty()
            }.getOrDefault(emptyList())
        }

        return addresses.mapNotNull { addr ->
            if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
            val lat = addr.latitude
            val lon = addr.longitude
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null

            val rawFeature = addr.featureName?.trim().orEmpty()
            val primaryName = listOfNotNull(
                rawFeature.takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() || ch == '-' || ch == ' ' } },
                addr.locality?.trim()?.takeIf { it.isNotBlank() },
                addr.subAdminArea?.trim()?.takeIf { it.isNotBlank() },
                addr.adminArea?.trim()?.takeIf { it.isNotBlank() },
                addr.countryName?.trim()?.takeIf { it.isNotBlank() }
            ).firstOrNull() ?: return@mapNotNull null

            val state = addr.adminArea?.trim().orEmpty()
            val country = addr.countryName?.trim().orEmpty()
            val label = listOf(primaryName, state, country)
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.US) }
                .joinToString(", ")

            GeocodedLocation(
                displayName = label.ifBlank { primaryName },
                latitude = lat,
                longitude = lon,
                name = primaryName,
                state = state,
                country = country
            )
        }
    }

    private fun lookupWithOpenMeteo(query: String): List<GeocodedLocation> {
        val candidates = listOfNotNull(
            query,
            query.substringBefore(',').trim().takeIf { it != query && it.isNotBlank() }
        )
        for (candidate in candidates) {
            val encoded = URLEncoder.encode(candidate, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=10&language=en&format=json"
            val json = JSONObject(fetchUrl(url))
            val results = json.optJSONArray("results") ?: continue
            val mapped = mutableListOf<GeocodedLocation>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val lat = item.optDouble("latitude", Double.NaN)
                val lon = item.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                val name = item.optString("name", candidate).trim().ifBlank { candidate }
                val state = item.optString("admin1", "").trim()
                val country = item.optString("country", "").trim()
                val label = listOf(name, state, country)
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase(Locale.US) }
                    .joinToString(", ")
                mapped.add(
                    GeocodedLocation(
                        displayName = label.ifBlank { name },
                        latitude = lat,
                        longitude = lon,
                        name = name,
                        state = state,
                        country = country
                    )
                )
            }
            if (mapped.isNotEmpty()) return mapped
        }
        return emptyList()
    }

    open suspend fun fetchDestinationWeather(
        destinationName: String,
        latitude: Double? = null,
        longitude: Double? = null
    ): Result<DestinationWeather> = withContext(Dispatchers.IO) {
        runCatching {
            require(latitude != null && longitude != null && latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                "Choose a destination location with coordinates to load live weather."
            }
            val resolved = GeocodedLocation(
                displayName = destinationName.ifBlank { "Destination" },
                latitude = latitude,
                longitude = longitude,
                name = destinationName.ifBlank { "Destination" }
            )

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
