package com.genius.snapscribe.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SnapDao {

    @Query("SELECT * FROM snaps ORDER BY capturedAtEpochMs DESC")
    fun observeAll(): Flow<List<SnapEntity>>

    @Query("SELECT * FROM snaps WHERE category = :category ORDER BY capturedAtEpochMs DESC")
    fun observeByCategory(category: String): Flow<List<SnapEntity>>

    @Query("SELECT * FROM snaps WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<SnapEntity?>

    @Query(
        """
        SELECT snaps.* FROM snaps
        JOIN snaps_fts ON snaps.rowid = snaps_fts.rowid
        WHERE snaps_fts MATCH :ftsQuery
        ORDER BY snaps.capturedAtEpochMs DESC
        """,
    )
    fun searchFts(ftsQuery: String): Flow<List<SnapEntity>>

    @Query(
        """
        SELECT snaps.* FROM snaps
        JOIN snaps_fts ON snaps.rowid = snaps_fts.rowid
        WHERE snaps_fts MATCH :ftsQuery AND snaps.category = :category
        ORDER BY snaps.capturedAtEpochMs DESC
        """,
    )
    fun searchFtsByCategory(ftsQuery: String, category: String): Flow<List<SnapEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SnapEntity)

    @Query("UPDATE snaps SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: String, category: String)

    @Query("DELETE FROM snaps WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM snaps")
    suspend fun deleteAll()

    @Query("SELECT EXISTS(SELECT 1 FROM snaps WHERE mediaStoreId = :mediaStoreId)")
    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean
}
