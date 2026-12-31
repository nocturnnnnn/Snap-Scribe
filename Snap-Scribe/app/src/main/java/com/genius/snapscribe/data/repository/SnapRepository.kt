package com.genius.snapscribe.data.repository

import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapCategory
import kotlinx.coroutines.flow.Flow

data class SearchHit(
    val snap: Snap,
    val matchedSnippet: String,
    val matchRanges: List<IntRange>,
)

data class CategoryStat(
    val category: SnapCategory,
    val count: Int,
    val totalAmountRupiah: Long,
    val latestSummary: String,
    val topTags: List<String>,
)

interface SnapRepository {
    /** Emits snapshots ordered by capture time, newest first. */
    fun observeSnaps(category: SnapCategory? = null): Flow<List<Snap>>
    fun search(query: String, category: SnapCategory? = null): Flow<List<SearchHit>>
    fun observeSnap(id: String): Flow<Snap?>
    fun observeCategoryStats(): Flow<Map<SnapCategory, CategoryStat>>
    suspend fun updateCategory(id: String, category: SnapCategory)
    suspend fun correct(snap: Snap) = addSnap(snap)
    suspend fun favorite(ids: List<String>, value: Boolean) {}
    suspend fun delete(id: String)
    suspend fun addSnap(snap: Snap)
    suspend fun clearAllLocalData()
}

internal fun List<Snap>.categoryStats(): Map<SnapCategory, CategoryStat> {
    val grouped = groupBy { it.category }
    return SnapCategory.entries.associateWith { cat ->
        val matching = grouped[cat].orEmpty()
        CategoryStat(
            category = cat,
            count = matching.size,
            totalAmountRupiah = matching.filter { it.verified }.sumOf { it.amountRupiah ?: 0L },
            latestSummary = matching.firstOrNull()?.title.orEmpty(),
            topTags = matching.asSequence()
                .map { it.merchantOrTag }
                .filter { it.isNotBlank() }
                .distinct()
                .take(3).toList(),
        )
    }
}
