package com.meapet.mobile.live2d

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.ZoneId

enum class DeskBuddyWeatherCondition {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    RAIN,
    STORM,
    SNOW
}

data class DeskBuddyWeatherInfo(
    val temperatureC: Int,
    val condition: DeskBuddyWeatherCondition,
    val cityName: String,
    val updatedAtMs: Long
)

data class DeskBuddyCoordinates(
    val lat: Double,
    val lon: Double,
    val label: String
)

/**
 * Fetches live current weather from the keyless Open-Meteo API with timezone-based
 * default coordinates when no explicit city is configured.
 */
object DeskBuddyWeatherService {

    private val json = Json { ignoreUnknownKeys = true }

    private val TIMEZONE_FALLBACKS = mapOf(
        "Europe/Paris" to DeskBuddyCoordinates(48.8566, 2.3522, "Paris"),
        "Europe/Brussels" to DeskBuddyCoordinates(50.8503, 4.3517, "Bruxelles"),
        "Europe/Zurich" to DeskBuddyCoordinates(47.3769, 8.5417, "Zurich"),
        "Europe/London" to DeskBuddyCoordinates(51.5072, -0.1276, "London"),
        "Europe/Madrid" to DeskBuddyCoordinates(40.4168, -3.7038, "Madrid"),
        "Europe/Berlin" to DeskBuddyCoordinates(52.5200, 13.4050, "Berlin"),
        "America/Toronto" to DeskBuddyCoordinates(43.6532, -79.3832, "Toronto"),
        "America/Montreal" to DeskBuddyCoordinates(45.5017, -73.5673, "Montréal"),
        "America/New_York" to DeskBuddyCoordinates(40.7128, -74.0060, "New York"),
        "America/Los_Angeles" to DeskBuddyCoordinates(34.0522, -118.2437, "Los Angeles"),
        "Asia/Tokyo" to DeskBuddyCoordinates(35.6762, 139.6503, "Tokyo"),
        "Asia/Shanghai" to DeskBuddyCoordinates(31.2304, 121.4737, "Shanghai")
    )

    fun resolveDefaultCoordinates(zoneId: String = ZoneId.systemDefault().id): DeskBuddyCoordinates {
        return TIMEZONE_FALLBACKS[zoneId]
            ?: TIMEZONE_FALLBACKS.entries.firstOrNull { zoneId.startsWith(it.key.substringBefore('/')) }?.value
            ?: DeskBuddyCoordinates(48.8566, 2.3522, "Paris")
    }

    fun mapWmoCode(code: Int): DeskBuddyWeatherCondition = when (code) {
        0, 1 -> DeskBuddyWeatherCondition.CLEAR
        2 -> DeskBuddyWeatherCondition.PARTLY_CLOUDY
        3 -> DeskBuddyWeatherCondition.CLOUDY
        45, 48 -> DeskBuddyWeatherCondition.FOG
        in 71..77, 85, 86 -> DeskBuddyWeatherCondition.SNOW
        95, 96, 99 -> DeskBuddyWeatherCondition.STORM
        in 51..67, in 80..82 -> DeskBuddyWeatherCondition.RAIN
        else -> DeskBuddyWeatherCondition.PARTLY_CLOUDY
    }

    fun conditionLabel(condition: DeskBuddyWeatherCondition, langCode: String): String {
        val code = langCode.take(2).lowercase()
        return when (condition) {
            DeskBuddyWeatherCondition.CLEAR -> when (code) {
                "en" -> "Clear"
                "es" -> "Despejado"
                "zh" -> "晴朗"
                else -> "Ensoleillé"
            }
            DeskBuddyWeatherCondition.PARTLY_CLOUDY -> when (code) {
                "en" -> "Partly cloudy"
                "es" -> "Parcialmente nublado"
                "zh" -> "多云"
                else -> "Éclaircies"
            }
            DeskBuddyWeatherCondition.CLOUDY -> when (code) {
                "en" -> "Cloudy"
                "es" -> "Nublado"
                "zh" -> "阴天"
                else -> "Nuageux"
            }
            DeskBuddyWeatherCondition.FOG -> when (code) {
                "en" -> "Foggy"
                "es" -> "Niebla"
                "zh" -> "有雾"
                else -> "Brouillard"
            }
            DeskBuddyWeatherCondition.RAIN -> when (code) {
                "en" -> "Rain"
                "es" -> "Lluvia"
                "zh" -> "下雨"
                else -> "Pluie"
            }
            DeskBuddyWeatherCondition.STORM -> when (code) {
                "en" -> "Storm"
                "es" -> "Tormenta"
                "zh" -> "雷暴"
                else -> "Orage"
            }
            DeskBuddyWeatherCondition.SNOW -> when (code) {
                "en" -> "Snow"
                "es" -> "Nieve"
                "zh" -> "降雪"
                else -> "Neige"
            }
        }
    }

    suspend fun fetchCurrentWeather(cityQuery: String): DeskBuddyWeatherInfo? = withContext(Dispatchers.IO) {
        val coords = if (cityQuery.isNotBlank()) {
            geocodeCity(cityQuery.trim()) ?: resolveDefaultCoordinates()
        } else {
            resolveDefaultCoordinates()
        }
        val forecastUrl = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${coords.lat}&longitude=${coords.lon}&current=temperature_2m,weather_code&timezone=auto"
        val raw = httpGet(forecastUrl) ?: return@withContext null
        parseForecast(raw, coords.label, System.currentTimeMillis())
    }

    internal fun parseForecast(
        jsonBody: String,
        cityLabel: String,
        nowMs: Long
    ): DeskBuddyWeatherInfo? {
        return try {
            val root = json.parseToJsonElement(jsonBody).jsonObject
            val current = root["current"]?.jsonObject ?: return null
            val temp = current["temperature_2m"]?.jsonPrimitive?.doubleOrNull ?: return null
            val wmo = current["weather_code"]?.jsonPrimitive?.intOrNull ?: 0
            DeskBuddyWeatherInfo(
                temperatureC = kotlin.math.round(temp).toInt(),
                condition = mapWmoCode(wmo),
                cityName = cityLabel,
                updatedAtMs = nowMs
            )
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseGeocoding(jsonBody: String): DeskBuddyCoordinates? {
        return try {
            val root = json.parseToJsonElement(jsonBody).jsonObject
            val first = root["results"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val lat = first["latitude"]?.jsonPrimitive?.doubleOrNull ?: return null
            val lon = first["longitude"]?.jsonPrimitive?.doubleOrNull ?: return null
            val name = first["name"]?.jsonPrimitive?.content ?: "City"
            DeskBuddyCoordinates(lat = lat, lon = lon, label = name)
        } catch (_: Throwable) {
            null
        }
    }

    private fun geocodeCity(city: String): DeskBuddyCoordinates? {
        val encoded = URLEncoder.encode(city, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&format=json"
        val body = httpGet(url) ?: return null
        return parseGeocoding(body)
    }

    private fun httpGet(urlString: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
