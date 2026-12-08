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
    val intermediates: List<WaypointBody>? = null,
    val travelMode: String = "DRIVE",
    val routingPreference: String = "TRAFFIC_AWARE_OPTIMAL",
    val computeAlternativeRoutes: Boolean = true
)

data class RoutePolyline(val encodedPolyline: String?)
data class RouteResult(
    val distanceMeters: Int?,
    val duration: String?,       // live traffic duration e.g. "1234s"
    val staticDuration: String?, // normal no-traffic duration e.g. "900s"
    val polyline: RoutePolyline?
)
data class ComputeRoutesResponse(val routes: List<RouteResult>?)

interface RouteApi {
    @Headers("Content-Type: application/json")
    @POST("directions/v2:computeRoutes")
    suspend fun computeRoutes(
        @retrofit2.http.Header("X-Goog-Api-Key") apiKey: String,
        @retrofit2.http.Header("X-Goog-FieldMask")
        fieldMask: String = "routes.duration,routes.staticDuration,routes.distanceMeters,routes.polyline.encodedPolyline",
        @retrofit2.http.Header("X-Android-Package") androidPackage: String? = null,
        @retrofit2.http.Header("X-Android-Cert") androidCert: String? = null,
        @Body request: ComputeRoutesRequest
    ): Response<ComputeRoutesResponse>
}
