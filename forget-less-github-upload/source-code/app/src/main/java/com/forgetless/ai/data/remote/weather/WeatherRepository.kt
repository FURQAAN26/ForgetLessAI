package com.forgetless.ai.data.remote.weather

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

sealed class WeatherState {
    object Loading : WeatherState()
    data class Success(val snapshot: WeatherSnapshot, val isStale: Boolean) : WeatherState()
    data class Error(val message: String, val cached: WeatherSnapshot?) : WeatherState()
}

data class WeatherSnapshot(
    val temperatureC: Double,
    val precipitationProbability: Int,
    val isRainLikely: Boolean,
    val forecastSummary: String,
    val fetchedAtEpochMillis: Long
)

/**
 * Uses Open-Meteo (open, no API key needed — see project prompt requirement).
 * Caches the last successful response in memory + exposes its age so the UI can
 * show "Updated 12 minutes ago" or a stale-data warning instead of pretending
 * old data is fresh.
 */
class WeatherRepository {

    private val api: OpenMeteoApi by lazy {
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        val client = OkHttpClient.Builder().addInterceptor(logging).build()
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OpenMeteoApi::class.java)
    }

    private var cached: WeatherSnapshot? = null
    private val staleAfterMillis = 30 * 60 * 1000L // 30 minutes

    suspend fun fetchWeather(latitude: Double, longitude: Double): WeatherState {
        return try {
            val response = api.getForecast(latitude, longitude)
            val current = response.current
            val snapshot = WeatherSnapshot(
                temperatureC = current?.temperature_2m ?: 0.0,
                precipitationProbability = current?.precipitation_probability ?: 0,
                isRainLikely = (current?.precipitation_probability ?: 0) >= 40,
                forecastSummary = describeCode(current?.weather_code),
                fetchedAtEpochMillis = System.currentTimeMillis()
            )
            cached = snapshot
            WeatherState.Success(snapshot, isStale = false)
        } catch (e: IOException) {
            WeatherState.Error("No internet connection — showing last known weather if available", cached)
        } catch (e: Exception) {
            WeatherState.Error("Couldn't fetch weather right now", cached)
        }
    }

    fun cachedOrNull(): WeatherSnapshot? = cached

    fun isCacheStale(): Boolean {
        val c = cached ?: return true
        return System.currentTimeMillis() - c.fetchedAtEpochMillis > staleAfterMillis
    }

    private fun describeCode(code: Int?): String = when (code) {
        0 -> "Clear sky"
        1, 2, 3 -> "Partly cloudy"
        45, 48 -> "Fog"
        51, 53, 55, 56, 57 -> "Drizzle"
        61, 63, 65, 66, 67 -> "Rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Unknown"
    }
}
