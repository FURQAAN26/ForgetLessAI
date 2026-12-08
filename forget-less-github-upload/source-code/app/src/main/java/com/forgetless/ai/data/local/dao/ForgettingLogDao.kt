package com.forgetless.ai.data.local.dao

import androidx.room.*
import com.forgetless.ai.data.local.entity.ForgettingLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ForgettingLogDao {
    @Query("SELECT * FROM forgetting_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ForgettingLogEntity>>

    @Query("SELECT * FROM forgetting_logs WHERE itemName = :itemName ORDER BY timestamp DESC LIMIT 50")
    suspend fun getLogsForItem(itemName: String): List<ForgettingLogEntity>

    @Query("SELECT * FROM forgetting_logs ORDER BY timestamp DESC LIMIT 200")
    suspend fun getRecentOnce(): List<ForgettingLogEntity>

    @Insert
    suspend fun insert(log: ForgettingLogEntity): Long

    @Query("DELETE FROM forgetting_logs")
    suspend fun deleteAll()
}
