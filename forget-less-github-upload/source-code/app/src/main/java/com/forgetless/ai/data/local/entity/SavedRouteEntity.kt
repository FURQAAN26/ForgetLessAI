package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val destinationName: String,
    val routeLabel: String, // e.g. "Route 1: Main Road"
    val encodedPolyline: String = "",
    val waypointLat: Double? = null,
    val waypointLng: Double? = null,
    val destLat: Double = 0.0,
    val destLng: Double = 0.0,
    val usageCount: Int = 1,
    val avgDurationMins: Int = 20,
    val rankOrder: Int = 1,
    val lastUsedEpochMillis: Long = 0L
)
