package com.forgetless.ai.domain.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed class LocationResult {
    data class Success(val latitude: Double, val longitude: Double, val updatedAtEpochMillis: Long) : LocationResult()
    object PermissionDenied : LocationResult()
    object LocationUnavailable : LocationResult()
    object Timeout : LocationResult()
}

/**
 * Battery-conscious: this fetches ONE current location on demand (e.g. when the user
 * opens the Location screen or a departure check happens) rather than continuously
 * tracking GPS in the background. Geofencing (GeofenceHelper) is used for "am I near
 * a saved destination" instead of polling location repeatedly.
 */
class LocationTracker(private val context: Context) {

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // guarded by hasLocationPermission() check below
    suspend fun getCurrentLocation(): LocationResult {
        if (!hasLocationPermission()) return LocationResult.PermissionDenied

        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setDurationMillis(15_000)
            .build()

        return suspendCancellableCoroutine { cont ->
            client.getCurrentLocation(request, null)
                .addOnSuccessListener { location ->
                    if (location == null) {
                        cont.resume(LocationResult.LocationUnavailable)
                    } else {
                        cont.resume(
                            LocationResult.Success(location.latitude, location.longitude, System.currentTimeMillis())
                        )
                    }
                }
                .addOnFailureListener {
                    cont.resume(LocationResult.LocationUnavailable)
                }
            cont.invokeOnCancellation { /* no-op: Play Services task cleans itself up */ }
        }
    }
}
