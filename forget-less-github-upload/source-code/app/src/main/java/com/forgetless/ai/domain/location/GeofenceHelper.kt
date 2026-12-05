package com.forgetless.ai.domain.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import com.forgetless.ai.worker.GeofenceBroadcastReceiver
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

/**
 * Uses Android's geofence system (efficient, OS-batched) instead of continuous GPS polling,
 * per the "avoid continuous GPS tracking" requirement. Only registers fences for destinations
 * the user explicitly saved and enabled.
 */
class GeofenceHelper(private val context: Context) {

    private val geofencingClient: GeofencingClient = LocationServices.getGeofencingClient(context)

    /** Background location is a separate permission from "while using the app" on Android 10+.
     *  Below API 29, the foreground location permission already covers geofencing. */
    fun hasBackgroundLocationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun pendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    @SuppressLint("MissingPermission") // checked via hasBackgroundLocationPermission() below
    fun registerGeofences(destinations: List<SavedDestinationEntity>) {
        if (!hasBackgroundLocationPermission()) return
        val enabled = destinations.filter { it.geofenceEnabled }
        if (enabled.isEmpty()) return

        val geofences = enabled.map { dest ->
            Geofence.Builder()
                .setRequestId(dest.id.toString())
                .setCircularRegion(dest.latitude, dest.longitude, dest.radiusMeters)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()
        }

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofences(geofences)
            .build()

        geofencingClient.addGeofences(request, pendingIntent())
    }

    fun removeAllGeofences() {
        geofencingClient.removeGeofences(pendingIntent())
    }
}
