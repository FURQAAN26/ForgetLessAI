package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ImportanceLevel { LOW, MEDIUM, HIGH, CRITICAL }

/**
 * One habit/item the user wants to be reminded about (e.g. "College ID card").
 * This is the single source of truth stored in Room, so it survives app restarts,
 * phone reboots, and screen navigation — nothing about a habit lives only in memory.
 */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val importance: ImportanceLevel = ImportanceLevel.MEDIUM,
    val destination: String,               // e.g. "College", "Gym"
    val usualDayOfWeek: Int? = null,        // 1 (Sun) .. 7 (Sat), null = every day
    val usualTimeMinutes: Int? = null,      // minutes since midnight, e.g. 8:30am = 510
    val reminderTimeMinutes: Int? = null,   // first reminder, minutes since midnight
    val reminderTime2Minutes: Int? = null,  // optional second reminder, minutes since midnight
    val scheduledDaysMask: Int = 127,        // bit 0 = Monday ... bit 6 = Sunday; 127 = every day
    val notes: String? = null,
    val timesRemembered: Int = 0,
    val timesForgotten: Int = 0,
    val createdAtEpochMillis: Long,
    val lastUsedAtEpochMillis: Long? = null,
    val isActive: Boolean = true,
    val isOneOff: Boolean = false,
    val dueAtEpochMillis: Long? = null,
    val recurrenceType: String = "WEEKDAYS", // NONE, DAILY, WEEKDAYS, MONTHLY
    val customSoundUri: String? = null,
    val isCompleted: Boolean = false,
    val syncUuid: String = "",
    val updatedAtEpochMillis: Long = 0L,
    val externalEventId: String? = null
)
