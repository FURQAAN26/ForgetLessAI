package com.forgetless.ai.data.remote.route

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

data class LatLngBody(val latitude: Double, val longitude: Double)
data class WaypointBody(val location: LocationBody)
data class LocationBody(val latLng: LatLngBody)

data class ComputeRoutesRequest(
    val origin: WaypointBody,
    val destination: WaypointBody,
    val travelMode: String = "DRIVE" // DRIVE, WALK, BICYCLE, TWO_WHEELER, TRANSIT
)

data class RoutePolyline(val encodedPolyline: String?)
data class RouteResult(
    val distanceMeters: Int?,
    val duration: String?, // e.g. "1234s"
    val polyline: RoutePolyline?
)
data class ComputeRoutesResponse(val routes: List<RouteResult>?)

interface RouteApi {
    // Field mask header is required by the Routes API — it only returns fields you ask for,
    // which keeps responses small and billing minimal.
    @Headers("Content-Type: application/json")
    @POST("directions/v2:computeRoutes")
    suspend fun computeRoutes(
        @retrofit2.http.Header("X-Goog-Api-Key") apiKey: String,
        @retrofit2.http.Header("X-Goog-FieldMask") fieldMask: String = "routes.duration,routes.distanceMeters,routes.polyline.encodedPolyline",
        @Body request: ComputeRoutesRequest
    ): Response<ComputeRoutesResponse>
}
