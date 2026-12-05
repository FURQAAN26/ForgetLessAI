package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class EventType { REMEMBERED, FORGOTTEN, REMINDER_SENT, REMINDER_ACKNOWLEDGED, SNOOZED }

/**
 * Immutable log of what happened to a habit and when. This is what powers
 * Memory Statistics (real charts, never fabricated) and the risk engine's history.
 */
@Entity(
    tableName = "habit_events",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("habitId")]
)
data class HabitEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val type: EventType,
    val timestampEpochMillis: Long,
    val weatherContext: String? = null // e.g. "rain" — recorded only when relevant, not always
)
