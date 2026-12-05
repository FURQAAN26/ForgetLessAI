package com.forgetless.ai.data.local.dao

import androidx.room.*
import com.forgetless.ai.data.local.entity.SavedDestinationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedDestinationDao {
    @Query("SELECT * FROM saved_destinations ORDER BY name ASC")
    fun observeAll(): Flow<List<SavedDestinationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(destination: SavedDestinationEntity): Long

    @Delete
    suspend fun delete(destination: SavedDestinationEntity)

    @Query("DELETE FROM saved_destinations")
    suspend fun deleteAll()
}
