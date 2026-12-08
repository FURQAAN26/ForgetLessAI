package com.forgetless.ai.data.local.dao

import androidx.room.*
import com.forgetless.ai.data.local.entity.HabitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    // Flow means the UI updates automatically whenever the table changes —
    // this is what makes habits "actually saved and always visible" (Critical Requirement 1).
    @Query("SELECT * FROM habits WHERE isActive = 1 ORDER BY name ASC")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY name ASC")
    fun observeAllHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getById(id: Long): HabitEntity?

    @Query("SELECT * FROM habits WHERE destination = :destination AND isActive = 1")
    suspend fun getByDestination(destination: String): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE externalEventId = :externalEventId LIMIT 1")
    suspend fun getByExternalEventId(externalEventId: String): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(habit: HabitEntity): Long

    @Delete
    suspend fun delete(habit: HabitEntity)

    @Query("UPDATE habits SET isActive = 0 WHERE id = :id")
    suspend fun softDelete(id: Long)

    @Query("""
        UPDATE habits SET
            timesRemembered = timesRemembered + 1,
            lastUsedAtEpochMillis = :atEpochMillis
        WHERE id = :id
    """)
    suspend fun incrementRemembered(id: Long, atEpochMillis: Long)

    @Query("""
        UPDATE habits SET
            timesForgotten = timesForgotten + 1,
            lastUsedAtEpochMillis = :atEpochMillis
        WHERE id = :id
    """)
    suspend fun incrementForgotten(id: Long, atEpochMillis: Long)

    @Query("SELECT * FROM habits")
    suspend fun getAllOnce(): List<HabitEntity>

    @Query("DELETE FROM habits")
    suspend fun deleteAll()
}
