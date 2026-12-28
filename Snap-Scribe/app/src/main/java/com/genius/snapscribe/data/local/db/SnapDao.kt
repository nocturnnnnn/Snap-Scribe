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

    @Query("SELECT * FROM snaps WHERE amountRupiah = :amount")
    fun byAmount(amount: Long): Flow<List<SnapEntity>>

    @Query("SELECT id FROM snaps WHERE digest = :digest")
    suspend fun duplicate(digest: String): String?

    @Query("SELECT * FROM snaps WHERE digest IS NULL AND fullTextJson = :lines AND imageUri != ''")
    suspend fun legacyCandidates(lines: String): List<SnapEntity>

    @Query("UPDATE OR IGNORE snaps SET digest = :hash WHERE id = :id AND digest IS NULL")
    suspend fun recordDigest(id: String, hash: String)

    @Query("SELECT * FROM snaps")
    suspend fun snapshot(): List<SnapEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun merge(rows: List<SnapEntity>): List<Long>

    @Query("UPDATE snaps SET favorite = :favorite WHERE id IN (:ids)")
    suspend fun favorite(ids: List<String>, favorite: Boolean)

    @androidx.room.Update
    suspend fun update(row: SnapEntity): Int

    @Query("SELECT * FROM snaps WHERE id = :id")
    suspend fun find(id: String): SnapEntity?

    @androidx.room.Transaction
    suspend fun correct(row: SnapEntity) {
        val current = checkNotNull(find(row.id))
        check(update(row.copy(mediaStoreId = current.mediaStoreId, favorite = current.favorite)) == 1)
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: SnapEntity): Long

    @Query("UPDATE snaps SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: String, category: String)

    @Query("DELETE FROM snaps WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM snaps")
    suspend fun deleteAll()

    @Query("SELECT EXISTS(SELECT 1 FROM snaps WHERE mediaStoreId = :mediaStoreId)")
    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean
}
