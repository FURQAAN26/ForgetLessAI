package com.forgetless.ai.data.remote.weather

import retrofit2.http.GET
import retrofit2.http.Query

data class OpenMeteoResponse(
    val current: CurrentWeather?,
    val daily: DailyForecast?
)

data class CurrentWeather(
    val temperature_2m: Double?,
    val precipitation_probability: Int?,
    val weather_code: Int?
)

data class DailyForecast(
    val time: List<String>?,
    val temperature_2m_max: List<Double>?,
    val temperature_2m_min: List<Double>?,
    val precipitation_probability_max: List<Int>?,
    val weather_code: List<Int>?
)

interface OpenMeteoApi {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,precipitation_probability,weather_code",
        @Query("daily") daily: String = "temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code",
        @Query("timezone") timezone: String = "auto"
    ): OpenMeteoResponse
}
