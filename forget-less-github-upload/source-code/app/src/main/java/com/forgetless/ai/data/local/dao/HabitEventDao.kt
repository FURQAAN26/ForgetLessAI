package com.forgetless.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.forgetless.ai.data.local.entity.HabitEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitEventDao {

    @Insert
    suspend fun insert(event: HabitEventEntity): Long

    @Query("SELECT * FROM habit_events WHERE habitId = :habitId ORDER BY timestampEpochMillis DESC")
    fun observeEventsForHabit(habitId: Long): Flow<List<HabitEventEntity>>

    @Query("SELECT * FROM habit_events ORDER BY timestampEpochMillis DESC")
    fun observeAllEvents(): Flow<List<HabitEventEntity>>

    @Query("SELECT * FROM habit_events WHERE habitId = :habitId ORDER BY timestampEpochMillis DESC LIMIT :limit")
    suspend fun recentEventsForHabit(habitId: Long, limit: Int = 20): List<HabitEventEntity>

    @Query("SELECT COUNT(*) FROM habit_events WHERE habitId = :habitId AND timestampEpochMillis >= :sinceEpochMillis AND (type = 'REMEMBERED' OR type = 'FORGOTTEN')")
    suspend fun countResponsesSince(habitId: Long, sinceEpochMillis: Long): Int

    @Query("SELECT * FROM habit_events WHERE timestampEpochMillis >= :sinceEpochMillis")
    suspend fun eventsSince(sinceEpochMillis: Long): List<HabitEventEntity>

    @Query("SELECT * FROM habit_events ORDER BY timestampEpochMillis ASC")
    suspend fun getAllOnce(): List<HabitEventEntity>

    @Query("DELETE FROM habit_events")
    suspend fun deleteAll()
}
