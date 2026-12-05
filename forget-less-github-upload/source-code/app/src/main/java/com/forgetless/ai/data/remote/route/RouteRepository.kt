package com.forgetless.ai.data.remote.route

import com.google.android.gms.maps.model.LatLng
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

sealed class RouteState {
    object Idle : RouteState()
    object Loading : RouteState()
    data class Success(val points: List<LatLng>, val distanceMeters: Int, val durationSeconds: Int) : RouteState()
    data class Error(val message: String) : RouteState()
}

class RouteRepository(private val apiKey: String) {

    private val api: RouteApi by lazy {
        val logging = HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
        val client = OkHttpClient.Builder().addInterceptor(logging).build()
        Retrofit.Builder()
            .baseUrl("https://routes.googleapis.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(RouteApi::class.java)
    }

    suspend fun getRoute(origin: LatLng, destination: LatLng, travelMode: String = "DRIVE"): RouteState {
        if (apiKey.isBlank()) {
            return RouteState.Error("No Google Maps API key configured yet — see README Step 5.")
        }
        return try {
            val response = api.computeRoutes(
                apiKey = apiKey,
                request = ComputeRoutesRequest(
                    origin = WaypointBody(LocationBody(LatLngBody(origin.latitude, origin.longitude))),
                    destination = WaypointBody(LocationBody(LatLngBody(destination.latitude, destination.longitude))),
                    travelMode = travelMode
                )
            )
            if (!response.isSuccessful) {
                return RouteState.Error("Route request failed (HTTP ${response.code()}). Check your API key and that Routes API is enabled.")
            }
            val route = response.body()?.routes?.firstOrNull()
                ?: return RouteState.Error("No route found between those points.")
            val encoded = route.polyline?.encodedPolyline
                ?: return RouteState.Error("Route response had no path data.")
            RouteState.Success(
                points = decodePolyline(encoded),
                distanceMeters = route.distanceMeters ?: 0,
                durationSeconds = route.duration?.removeSuffix("s")?.toIntOrNull() ?: 0
            )
        } catch (e: Exception) {
            RouteState.Error("Couldn't reach the routing service — check your internet connection.")
        }
    }

    /** Decodes Google's polyline encoding format (the standard algorithm every Maps API uses). */
    private fun decodePolyline(encoded: String): List<LatLng> {
        val points = mutableListOf<LatLng>()
        var index = 0
        var lat = 0
        var lng = 0

        while (index < encoded.length) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLat = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lat += dLat

            shift = 0
            result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val dLng = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            lng += dLng

            points.add(LatLng(lat / 1E5, lng / 1E5))
        }
        return points
    }
}
