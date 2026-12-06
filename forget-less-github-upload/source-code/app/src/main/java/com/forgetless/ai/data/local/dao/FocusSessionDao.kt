package com.forgetless.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.forgetless.ai.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY completedAtEpochMillis DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Insert
    suspend fun insert(session: FocusSessionEntity): Long

    @Query("SELECT COALESCE(SUM(xpEarned), 0) FROM focus_sessions")
    fun observeTotalFocusXp(): Flow<Int>

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()
}
