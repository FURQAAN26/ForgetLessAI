package com.forgetless.ai.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "focus_sessions",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("habitId")]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long? = null,
    val taskTitle: String,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val startedAtEpochMillis: Long,
    val completedAtEpochMillis: Long,
    val wasCompleted: Boolean = true,
    val xpEarned: Int = 0
)
