package com.forgetless.ai.data.remote.route

import com.forgetless.ai.data.local.entity.SavedRouteEntity
import com.forgetless.ai.domain.location.RouteLiveEvaluation
import com.google.android.gms.maps.model.LatLng
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

sealed class RouteState {
    object Idle : RouteState()
    object Loading : RouteState()
    data class Success(
        val points: List<LatLng>,
        val distanceMeters: Int,
        val durationSeconds: Int,
        val staticDurationSeconds: Int = durationSeconds,
        val alternativePolylines: List<List<LatLng>> = emptyList()
    ) : RouteState()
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

    suspend fun getRoute(
        origin: LatLng,
        destination: LatLng,
        waypoint: LatLng? = null,
        travelMode: String = "DRIVE"
    ): RouteState {
        if (apiKey.isBlank()) {
            return RouteState.Error("No Google Maps API key configured yet — see README Step 5.")
        }
        return try {
            val intermediates = waypoint?.let { listOf(WaypointBody(LocationBody(LatLngBody(it.latitude, it.longitude)))) }
            val response = api.computeRoutes(
                apiKey = apiKey,
                request = ComputeRoutesRequest(
                    origin = WaypointBody(LocationBody(LatLngBody(origin.latitude, origin.longitude))),
                    destination = WaypointBody(LocationBody(LatLngBody(destination.latitude, destination.longitude))),
                    intermediates = intermediates,
                    travelMode = travelMode,
                    routingPreference = "TRAFFIC_AWARE_OPTIMAL",
                    computeAlternativeRoutes = intermediates == null
                )
            )
            if (!response.isSuccessful) {
                return RouteState.Error("Route request failed (HTTP ${response.code()}). Check your API key and that Routes API is enabled.")
            }
            val allRoutes = response.body()?.routes.orEmpty()
            val primary = allRoutes.firstOrNull()
                ?: return RouteState.Error("No route found between those points.")
            val encoded = primary.polyline?.encodedPolyline
                ?: return RouteState.Error("Route response had no path data.")
            val liveSec = primary.duration?.removeSuffix("s")?.toIntOrNull() ?: 0
            val staticSec = primary.staticDuration?.removeSuffix("s")?.toIntOrNull() ?: liveSec
            val alts = allRoutes.drop(1).mapNotNull { r -> r.polyline?.encodedPolyline?.let(::decodePolyline) }

            RouteState.Success(
                points = decodePolyline(encoded),
                distanceMeters = primary.distanceMeters ?: 0,
                durationSeconds = liveSec,
                staticDurationSeconds = staticSec,
                alternativePolylines = alts
            )
        } catch (e: Exception) {
            RouteState.Error("Couldn't reach the routing service — check your internet connection.")
        }
    }

    suspend fun evaluateStackedRoutes(
        origin: LatLng,
        destinationLatLng: LatLng,
        routes: List<SavedRouteEntity>
    ): List<RouteLiveEvaluation> {
        if (apiKey.isBlank()) return emptyList()
        return routes.mapNotNull { route ->
            val waypoint = if (route.waypointLat != null && route.waypointLng != null) {
                LatLng(route.waypointLat, route.waypointLng)
            } else null
            val dest = if (route.destLat != 0.0 || route.destLng != 0.0) {
                LatLng(route.destLat, route.destLng)
            } else destinationLatLng
            when (val res = getRoute(origin, dest, waypoint)) {
                is RouteState.Success -> {
                    val liveMins = (res.durationSeconds / 60).coerceAtLeast(1)
                    val normalMins = ((res.staticDurationSeconds / 60).takeIf { it > 0 } ?: route.avgDurationMins)
                    RouteLiveEvaluation(
                        route = route,
                        liveDurationMins = liveMins,
                        normalDurationMins = normalMins,
                        points = res.points
                    )
                }
                else -> null
            }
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
