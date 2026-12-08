package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "forgetting_logs")
data class ForgettingLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemName: String,
    val category: String,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val weatherCondition: String,
    val wasSnoozedCount: Int = 0,
    val wasMissed: Boolean = false,
    val timestamp: Long
)
