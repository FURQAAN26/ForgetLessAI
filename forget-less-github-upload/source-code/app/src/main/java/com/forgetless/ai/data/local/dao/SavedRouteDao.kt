package com.forgetless.ai.data.local.dao

import androidx.room.*
import com.forgetless.ai.data.local.entity.SavedRouteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY destinationName ASC, rankOrder ASC, usageCount DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT * FROM saved_routes WHERE destinationName = :destinationName ORDER BY rankOrder ASC, usageCount DESC LIMIT 3")
    suspend fun getTopRoutesForDestination(destinationName: String): List<SavedRouteEntity>

    @Query("SELECT * FROM saved_routes ORDER BY rankOrder ASC, usageCount DESC")
    suspend fun getAllOnce(): List<SavedRouteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: SavedRouteEntity): Long

    @Delete
    suspend fun delete(route: SavedRouteEntity)

    @Query("DELETE FROM saved_routes")
    suspend fun deleteAll()
}
