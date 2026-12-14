package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedSiteDao {

    @Query("SELECT * FROM saved_sites ORDER BY lastVisitedMillis DESC, savedAtMillis DESC")
    fun observeAllSites(): Flow<List<SavedSiteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM saved_sites WHERE url = :url)")
    fun observeIsSaved(url: String): Flow<Boolean>

    @Query("SELECT * FROM saved_sites WHERE url = :url LIMIT 1")
    suspend fun getByUrl(url: String): SavedSiteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(site: SavedSiteEntity)

    @Query("UPDATE saved_sites SET lastVisitedMillis = :timestampMillis, title = :title WHERE url = :url")
    suspend fun updateVisit(url: String, title: String, timestampMillis: Long)

    @Query("DELETE FROM saved_sites WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_sites WHERE url = :url")
    suspend fun deleteByUrl(url: String)
}
