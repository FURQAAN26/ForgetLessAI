package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A place like Home, College, Library, Gym — used for geofence-triggered reminders. */
@Entity(tableName = "saved_destinations")
data class SavedDestinationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 150f,
    val geofenceEnabled: Boolean = true
)
