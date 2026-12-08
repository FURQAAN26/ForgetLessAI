package com.forgetless.ai.data.local.dao

import androidx.room.*
import com.forgetless.ai.data.local.entity.TimetableDayOverrideEntity
import com.forgetless.ai.data.local.entity.TimetableSlotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TimetableDao {
    @Query("SELECT * FROM timetable_slots ORDER BY dayOfWeek ASC, startTime ASC")
    fun observeAllSlots(): Flow<List<TimetableSlotEntity>>

    @Query("SELECT * FROM timetable_slots WHERE dayOfWeek = :dayOfWeek ORDER BY startTime ASC")
    suspend fun getSlotsForDay(dayOfWeek: Int): List<TimetableSlotEntity>

    @Query("SELECT * FROM timetable_slots ORDER BY dayOfWeek ASC, startTime ASC")
    suspend fun getAllSlotsOnce(): List<TimetableSlotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlot(slot: TimetableSlotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlots(slots: List<TimetableSlotEntity>)

    @Delete
    suspend fun deleteSlot(slot: TimetableSlotEntity)

    @Query("DELETE FROM timetable_slots")
    suspend fun deleteAllSlots()

    @Query("SELECT * FROM timetable_day_overrides WHERE dateIso = :dateIso")
    fun observeDayOverride(dateIso: String): Flow<TimetableDayOverrideEntity?>

    @Query("SELECT * FROM timetable_day_overrides WHERE dateIso = :dateIso")
    suspend fun getDayOverrideOnce(dateIso: String): TimetableDayOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayOverride(override: TimetableDayOverrideEntity)

    @Query("DELETE FROM timetable_day_overrides")
    suspend fun deleteAllOverrides()
}
