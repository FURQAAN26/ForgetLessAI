package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "timetable_slots")
data class TimetableSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
    val subjectName: String,
    val type: String, // LECTURE, LAB, SPORTS
    val startTime: String, // HH:mm
    val requiredItems: String, // comma-separated gear
    val isOverriddenCancelled: Boolean = false,
    val customOverrideItems: String? = null
)

@Entity(tableName = "timetable_day_overrides")
data class TimetableDayOverrideEntity(
    @PrimaryKey val dateIso: String, // yyyy-MM-dd
    val isHoliday: Boolean = false,
    val extraItemsCsv: String = "",
    val note: String? = null
)
